package com.campusfix;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class DuplicateController {
    private final JdbcTemplate db;
    private final ComplaintSimilarity engine;
    private final PortalEvents notifications;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    DuplicateController(JdbcTemplate db,ComplaintSimilarity engine,PortalEvents notifications,AuditLog audit,ApplicationEventPublisher events) {
        this.db=db;this.engine=engine;this.notifications=notifications;this.audit=audit;this.events=events;
    }
    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,"This complaint or decision changed. Refresh before continuing.");
    }
    private ObjectNode lock(String id) {
        return db.query("select body from campus_complaints where id=? for update",
            (rs,n)->(ObjectNode)engine.parse(rs.getString(1)),id).stream().findFirst().orElseThrow(ApiError::missing);
    }
    private boolean supports(String id,UUID student) {
        return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from effective_support where complaint_id=? and student_id=?)",Boolean.class,id,student));
    }
    @PostMapping("/complaints/{id}/support")
    @Transactional
    public void support(@PathVariable String id,@AuthenticationPrincipal User user) {
        if(!engine.eligible(user.id,id) && !supports(id,user.id)) throw ApiError.denied();
        var row=lock(id);
        UUID owner=UUID.fromString(row.path("reported_by").asText());
        if(owner.equals(user.id)) throw ApiError.bad("You already follow your own complaint.");
        if(row.hasNonNull("confirmed_duplicate_of") || !ComplaintSimilarity.active(row.path("status").asText())) throw conflict();
        if(supports(id,user.id)) return;
        if(db.update("insert into complaint_support(complaint_id,student_id) values(?,?) on conflict do nothing",id,user.id)>0) {
            notifications.notify(List.of(owner),id,"Complaint supported","Another student supports "+id);
            events.publishEvent(new ComplaintSimilarity.Signal("SUPPORTED",id));
        }
    }
    @DeleteMapping("/complaints/{id}/support")
    @Transactional
    public void withdraw(@PathVariable String id,@AuthenticationPrincipal User user) {
        lock(id);
        db.update("""
            delete from complaint_support where student_id=? and
            (complaint_id=? or complaint_id in (select child_id from duplicate_reviews where canonical_id=?))
            """,user.id,id,id);
    }
    record Following(ComplaintSimilarity.Summary complaint,boolean linked) {}
    @GetMapping("/complaints/supported")
    List<Following> supported(@AuthenticationPrincipal User user) {
        return db.query("""
            with following as (
              select complaint_id as id,false as linked from effective_support where student_id=?
              union all select r.canonical_id,true from duplicate_reviews r join campus_complaints c on c.id=r.child_id where c.reporter=?
            )
            select c.id,c.reporter,c.body,c.created_at,f.linked,f.supported,
                (select count(*) from effective_support s where s.complaint_id=c.id) as supporters
            from (select id,bool_or(linked) linked,bool_or(not linked) supported from following group by id) f
            join campus_complaints c on c.id=f.id order by c.created_at desc
            """,(rs,n)->new Following(ComplaintSimilarity.summary(rs.getString("id"),rs.getObject("reporter",UUID.class),
                engine.parse(rs.getString("body")),rs.getTimestamp("created_at").toInstant(),rs.getLong("supporters"),
                rs.getBoolean("supported"),user.id),rs.getBoolean("linked")),user.id,user.id);
    }

    private JsonNode comparison(String body) {
        var result=(ObjectNode)engine.parse(body);
        result.retain("id","title","description","category","location","status","department","assigned_to_name",
                      "evidence","created_at","updated_at","confirmed_duplicate_of");
        return result;
    }
    record Review(UUID id,String state,JsonNode original,JsonNode incoming,int score,JsonNode reasons,String mode,
                  String explanation,String canonical,String reason) {}
    @GetMapping("/admin/duplicates")
    List<Review> queue(@RequestParam(defaultValue="PENDING") String state,@RequestParam(defaultValue="0") int page) {
        if(!Set.of("PENDING","CONFIRMED","SEPARATE","CORRECTED").contains(state) || page<0 || page>100000)
            throw ApiError.bad("Check the review filters.");
        return db.query("""
            select r.*,a.body as a,b.body as b from duplicate_reviews r
            join campus_complaints a on a.id=r.original_id join campus_complaints b on b.id=r.incoming_id
            where r.state=? order by r.detected_at desc,r.id limit 10 offset ?
            """,(rs,n)->new Review(rs.getObject("id",UUID.class),rs.getString("state"),comparison(rs.getString("a")),
                comparison(rs.getString("b")),rs.getInt("score"),engine.parse(rs.getString("reasons")),rs.getString("analysis_mode"),
                rs.getString("explanation"),rs.getString("canonical_id"),rs.getString("reason")),state,page*10);
    }
    record Decision(@NotBlank @Size(max=500) String reason,@Size(max=48) String canonical,
                    @NotBlank String originalVersion,@NotBlank String incomingVersion,boolean acknowledgeWork) {}
    @PostMapping("/admin/duplicates/{id}/{action:confirm|reject|correct}")
    @Transactional
    public void decide(@PathVariable UUID id,@PathVariable String action,@Valid @RequestBody Decision decision,
                       @AuthenticationPrincipal User actor) {
        var pair=db.queryForList("select * from duplicate_reviews where id=? for update",id).stream().findFirst().orElseThrow(ApiError::missing);
        boolean correcting=action.equals("correct"), confirming=action.equals("confirm");
        if(!(correcting?"CONFIRMED":"PENDING").equals(pair.get("state"))) throw conflict();
        String a=(String)pair.get("original_id"),b=(String)pair.get("incoming_id");
        var rows=new TreeMap<String,ObjectNode>();
        for(String key:new TreeSet<>(List.of(a,b))) rows.put(key,lock(key));
        if(!rows.get(a).path("updated_at").asText().equals(decision.originalVersion()) ||
           !rows.get(b).path("updated_at").asText().equals(decision.incomingVersion())) throw conflict();
        String parent=correcting?(String)pair.get("canonical_id"):decision.canonical();
        String child=a.equals(parent)?b:a;
        String state=confirming?"CONFIRMED":correcting?"CORRECTED":"SEPARATE";
        if(confirming) {
            if(parent==null || !rows.containsKey(parent)) throw ApiError.bad("Select an original from the pair.");
            for(var row:rows.values()) {
                String status=row.path("status").asText();
                if(!ComplaintSimilarity.active(status) || row.hasNonNull("confirmed_duplicate_of")) throw conflict();
                if((row.hasNonNull("assigned_to") || Set.of("ASSIGNED","IN_PROGRESS").contains(status)) && !decision.acknowledgeWork())
                    throw ApiError.bad("Review existing work before pausing activity on the duplicate.");
            }
            if(Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from duplicate_reviews where canonical_id=?)",Boolean.class,child)))
                throw ApiError.bad("A complaint with linked reports must stay an original.");
        }
        db.update("""
            update duplicate_reviews set state=?,canonical_id=?,child_id=?,reviewer=?,reviewed_at=now(),reason=? where id=?
            """,state,confirming?parent:null,confirming?child:null,actor.id,decision.reason().strip(),id);
        if(confirming || correcting) {
            var row=rows.get(child);
            if(confirming) row.put("confirmed_duplicate_of",parent);
            else row.remove("confirmed_duplicate_of");
            String now=java.time.Instant.now().toString();
            row.put("updated_at",now);
            row.withArray("timeline").addObject().put("status",row.path("status").asText()).put("at",now)
                .put("by","Administration").put("note",confirming?"Work tracked under "+parent:"Independent tracking restored");
            db.update("update campus_complaints set body=? where id=?",row.toString(),child);
            var followers=db.query("""
                select reporter from campus_complaints where id=?
                union select student_id from complaint_support where complaint_id=?
                """,(rs,n)->rs.getObject(1,UUID.class),child,child);
            notifications.notify(followers,child,"Duplicate "+state.toLowerCase(Locale.ROOT),
                confirming?"Work will be tracked under "+parent:"Independent tracking restored for "+child);
            var assignee=row.path("assigned_to").asText(null);
            if(assignee!=null) notifications.notify(List.of(UUID.fromString(assignee)),child,"Maintenance tracking changed",
                confirming?"Work paused on "+child:"Independent tracking restored for "+child);
            var admins=db.query("select id from campus_users where active and role in ('ADMIN','SUPER_ADMIN')",
                (rs,n)->rs.getObject(1,UUID.class));
            events.publishEvent(new PortalEvents.Change(new HashSet<>(admins),child,false));
        }
        audit.write(actor,"DUPLICATE_"+state,null,id+" "+a+" "+b+(confirming?" original="+parent:""));
        events.publishEvent(new ComplaintSimilarity.Signal("DUPLICATE_"+state,b));
    }

    @GetMapping("/admin/duplicates/metrics")
    Map<String,Object> metrics() {
        var data=db.queryForMap("""
            select (select count(*) from campus_complaints) as total,
              count(*) filter(where state='CONFIRMED') as confirmed,
              count(distinct incoming_id) filter(where state='PENDING') as potential,
              (select count(distinct complaint_id) from effective_support) as supported,
              (select count(*) from effective_support) as supports,
              (select count(*) from auth_audit where action in ('DUPLICATE_CONFIRMED','DUPLICATE_CORRECTED','DUPLICATE_SEPARATE')) as decisions
            from duplicate_reviews
            """);
        data.put("popular",db.queryForList("""
            select c.id,c.body::jsonb->>'title' as title,count(*) as supporters from effective_support s
            join campus_complaints c on c.id=s.complaint_id
            where c.body::jsonb->>'status' in ('SUBMITTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS','REOPENED')
            group by c.id order by supporters desc,c.id limit 5
            """));
        return data;
    }
}
