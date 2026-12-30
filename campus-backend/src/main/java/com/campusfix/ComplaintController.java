package com.campusfix;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/complaints")
public class ComplaintController {
    private final JdbcTemplate db;
    private final UserRepository users;
    private final ObjectMapper mapper;
    private final PortalEvents events;
    private final ComplaintSimilarity similarity;
    private final org.springframework.transaction.support.TransactionTemplate transactions;

    ComplaintController(JdbcTemplate db, UserRepository users, ObjectMapper mapper, PortalEvents events, ComplaintSimilarity similarity,
                        org.springframework.transaction.PlatformTransactionManager manager) {
        transactions=new org.springframework.transaction.support.TransactionTemplate(manager);
        this.db = db;
        this.users = users;
        this.mapper = mapper;
        this.events = events;
        this.similarity = similarity;
    }

    public record Report(@NotBlank @Size(max=200) String title, @NotBlank @Size(max=10000) String description,
                         @NotBlank @Size(max=120) String category, @Size(max=120) String department,
                         @Pattern(regexp="LOW|MEDIUM|HIGH|CRITICAL") String priority, ObjectNode location,
                         ObjectNode aiAnalysis, @Size(max=10) List<@NotNull UUID> evidence, UUID submissionKey, @Size(max=500) String difference) {}
    public record Change(@Size(max=32) String status, @Size(max=5000) String note, UUID assignedTo,
                         @Size(max=120) String department, @Pattern(regexp="LOW|MEDIUM|HIGH|CRITICAL") String priority) {}
    public record Comment(@NotBlank @Size(max=4000) String text) {}

    private ObjectNode parse(String body) {
        try { return (ObjectNode)mapper.readTree(body); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Invalid complaint record", e); }
    }

    static boolean visible(User user, UUID reporter, UUID assignee, String department) {
        if (user.role.admin()) return true;
        if (user.role == Role.STUDENT) return user.id.equals(reporter);
        return user.id.equals(assignee) || (user.department != null && user.department.equals(department));
    }

    private ObjectNode find(String id, User user, boolean lock) {
        return db.query("select * from campus_complaints where id=?" + (lock ? " for update" : ""), (rs,n) -> {
            if (!visible(user,rs.getObject("reporter",UUID.class),rs.getObject("assignee",UUID.class),
                         rs.getString("department"))) throw ApiError.missing();
            return parse(rs.getString("body"));
        }, id).stream().findFirst().orElseThrow(ApiError::missing);
    }

    private ObjectNode view(ObjectNode row, User user) {
        if (user.role == Role.STUDENT) row.remove("internal_notes");
        return row;
    }

    @GetMapping
    List<ObjectNode> list(@AuthenticationPrincipal User user) {
        String where = user.role.admin() ? "" : user.role.staff() ? " where assignee=? or department=?" : " where reporter=?";
        Object[] params = user.role.admin() ? new Object[0] : user.role.staff() ?
            new Object[]{user.id,user.department} : new Object[]{user.id};
        return db.query("select body from campus_complaints" + where + " order by created_at desc",
            (rs,n) -> view(parse(rs.getString(1)), user), params);
    }

    @GetMapping("/{id}")
    ObjectNode get(@PathVariable String id, @AuthenticationPrincipal User user) {
        return view(find(id,user,false),user);
    }

    public record DuplicateCheck(@NotBlank @Size(max=120) String category,
                                 @NotBlank @Size(max=10000) String description, ObjectNode location) {}

    @PostMapping("/check-duplicate")
    Map<String,Boolean> duplicate(@Valid @RequestBody DuplicateCheck check,@AuthenticationPrincipal User user) {
        var report=new Report("",check.description(),check.category(),null,null,check.location(),null,null,null,null);
        return Map.of("possibleDuplicate",!similarity.check(report,user.id,new ComplaintSimilarity.Batch(Map.of(),"BASIC"),false).matches().isEmpty());
    }

    @PostMapping("/check-duplicates")
    ComplaintSimilarity.Result preview(@Valid @RequestBody Report report,@AuthenticationPrincipal User user) {
        return similarity.check(report,user.id,similarity.prepare(report,user.id),true);
    }

    @PostMapping
    public ObjectNode create(@Valid @RequestBody Report report, @AuthenticationPrincipal User user) {
        var location=ComplaintLocation.validate(report.location());
        var batch=similarity.prepare(report,user.id);
        return transactions.execute(tx->persist(report,user,location,batch));
    }

    private ObjectNode persist(Report report, User user, ComplaintLocation location, ComplaintSimilarity.Batch batch) {
        if(report.submissionKey()!=null) {
            db.query("select pg_advisory_xact_lock(hashtextextended(?,1))",rs->{},user.id.toString()+report.submissionKey());
            var prior=db.query("select body from campus_complaints where reporter=? and submission_key=?",
                (rs,n)->parse(rs.getString(1)),user.id,report.submissionKey());
            if(!prior.isEmpty()) {
                similarity.repeated(prior.getFirst().path("id").asText());
                return view(prior.getFirst(),user);
            }
        }
        String scope=String.join("|",location.buildingId(),location.floorId(),location.room(),report.category().strip().toUpperCase(Locale.ROOT));
        db.query("select pg_advisory_xact_lock(hashtextextended(?,2))",rs->{},scope);
        var result=similarity.check(report,user.id,batch,false);
        String id = "CF-" + Year.now() + "-" + UUID.randomUUID().toString().substring(0,12).toUpperCase(Locale.ROOT);
        String now = Instant.now().toString();
        var row = mapper.createObjectNode().put("id",id).put("title",report.title()).put("description",report.description())
            .put("category",report.category()).put("priority",report.priority()==null ? "MEDIUM" : report.priority())
            .put("department",report.department()).put("status","SUBMITTED").put("reported_by",user.id.toString())
            .put("reported_by_name",user.name).put("reported_by_email",user.email).put("created_at",now).put("updated_at",now);
        row.set("location",mapper.valueToTree(location));
        row.set("ai_analysis",report.aiAnalysis());
        row.putArray("comments");
        row.putArray("internal_notes");
        row.putArray("timeline").addObject().put("status","SUBMITTED").put("at",now).put("by",user.name)
            .put("note","Issue reported by student resident.");
        var evidence = row.putArray("evidence");
        if (report.evidence() != null) for (UUID key : report.evidence()) {
            var name = db.query("""
                select filename from campus_evidence where id=? and owner_id=? and complaint_id is null for update
                """,(rs,n)->rs.getString(1),key,user.id).stream().findFirst().orElseThrow(ApiError::denied);
            evidence.addObject().put("key",key.toString()).put("name",name).put("url","/evidence/"+key);
        }
        db.update("insert into campus_complaints(id,reporter,department,body,submission_key,duplicate_mode) values(?,?,?,?,?,?)",
            id,user.id,report.department(),row.toString(),report.submissionKey(),result.mode());
        similarity.record(id,result,report.difference());
        if (report.evidence()!=null) for (UUID key : report.evidence())
            db.update("update campus_evidence set complaint_id=? where id=?",id,key);
        events.publish(user,row,true);
        return view(row,user);
    }

    private boolean allowed(Role role, String current, String next) {
        if (role.admin()) return switch (current) {
            case "SUBMITTED","REOPENED","ASSIGNED" -> Set.of("UNDER_REVIEW","ASSIGNED","REJECTED").contains(next);
            case "UNDER_REVIEW" -> Set.of("ASSIGNED","REJECTED").contains(next);
            case "IN_PROGRESS","RESOLVED" -> next.equals("ASSIGNED");
            default -> false;
        };
        if (role.staff()) return switch (current) {
            case "ASSIGNED","REOPENED" -> Set.of("IN_PROGRESS","UNDER_REVIEW").contains(next);
            case "IN_PROGRESS" -> Set.of("IN_PROGRESS","RESOLVED","UNDER_REVIEW").contains(next);
            default -> false;
        };
        return (current.equals("SUBMITTED") && next.equals("REJECTED")) ||
            (current.equals("RESOLVED") && Set.of("VERIFIED","REOPENED").contains(next));
    }

    @PatchMapping("/{id}")
    @Transactional
    public ObjectNode change(@PathVariable String id, @Valid @RequestBody Change change, @AuthenticationPrincipal User user) {
        var row = find(id,user,true);
        if(row.hasNonNull("confirmed_duplicate_of"))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Work is tracked on the original complaint.");
        String current = row.path("status").asText();
        String status = change.status();
        if (status != null && !allowed(user.role,current,status)) throw ApiError.denied();
        if (!user.role.admin() && (status == null || change.priority()!=null ||
            change.department()!=null || change.assignedTo()!=null)) throw ApiError.denied();
        if (user.role.staff() && row.hasNonNull("assigned_to") &&
            !user.id.toString().equals(row.path("assigned_to").asText())) throw ApiError.denied();
        if (status == null) status = current;
        if ("ASSIGNED".equals(change.status())) {
            String dept = AuthService.optional(change.department());
            if (dept == null) throw ApiError.bad("Choose a department.");
            row.put("department",dept).putNull("assigned_to").putNull("assigned_to_name");
            if (change.assignedTo()!=null) {
                User staff = users.findById(change.assignedTo())
                    .filter(u -> u.active && u.role.staff() && dept.equals(u.department)).orElseThrow(ApiError::denied);
                row.put("assigned_to",staff.id.toString()).put("assigned_to_name",staff.name);
            }
        } else if (user.role.staff() && !row.hasNonNull("assigned_to") && status.equals("IN_PROGRESS")) {
            row.put("assigned_to",user.id.toString()).put("assigned_to_name",user.name);
        }
        if (change.priority()!=null) row.put("priority",change.priority());
        String now = Instant.now().toString();
        row.put("status",status);
        if (status.equals("RESOLVED")) row.put("resolved_at",now);
        if (status.equals("VERIFIED")) row.put("verified_at",now);
        if (status.equals("REJECTED")) row.put("rejection_reason",change.note());
        row.withArray("timeline").addObject().put("status",status).put("at",now).put("by",user.name)
            .put("note",change.note()==null ? "" : change.note());
        save(id,user,row,true);
        if(!status.equals(current)) events.followers(row);
        return view(row,user);
    }

    @PostMapping("/{id}/{kind:comments|notes}")
    @Transactional
    public ObjectNode comment(@PathVariable String id, @PathVariable String kind, @Valid @RequestBody Comment comment,
                              @AuthenticationPrincipal User user) {
        boolean note = kind.equals("notes");
        if (note && user.role == Role.STUDENT) throw ApiError.denied();
        var row = find(id,user,true);
        var entry = row.withArray(note ? "internal_notes" : "comments").addObject()
            .put("id",UUID.randomUUID().toString()).put("at",Instant.now().toString())
            .put("by",user.name).put("role",user.role.name()).put("text",comment.text());
        save(id,user,row,!note);
        return entry;
    }

    private void save(String id, User actor, ObjectNode row, boolean notify) {
        row.put("updated_at",Instant.now().toString());
        UUID assigned = row.hasNonNull("assigned_to") ? UUID.fromString(row.get("assigned_to").asText()) : null;
        db.update("update campus_complaints set body=?,assignee=?,department=? where id=?",
            row.toString(),assigned,row.path("department").asText(null),id);
        if (notify) events.publish(actor,row,false);
    }
}
