package com.campusfix;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.async.DeferredResult;

@RestController
@RequestMapping("/api/v1")
public class PortalEvents {
    record Change(Set<UUID> recipients, String complaintId, boolean created) {}
    private final Map<DeferredResult<Map<String,Object>>, UUID> listeners = new ConcurrentHashMap<>();
    private final ApplicationEventPublisher events;
    private final JdbcTemplate db;

    PortalEvents(ApplicationEventPublisher events, JdbcTemplate db) {
        this.events = events;
        this.db = db;
    }

    void publish(User actor, ObjectNode row, boolean created) {
        String id = row.path("id").asText();
        String title = (created ? "New complaint " : "Complaint updated ") + id;
        String location = ComplaintLocation.display(row.path("location"));
        String message = (location.isBlank() ? "" : location+" · ") + row.path("status").asText()+" · "+row.path("title").asText();
        UUID reporter = UUID.fromString(row.path("reported_by").asText());
        UUID assigned = row.hasNonNull("assigned_to") ? UUID.fromString(row.path("assigned_to").asText()) : null;
        var recipients = new HashSet<>(db.query("""
            select id from campus_users where active and
            (role in ('ADMIN','SUPER_ADMIN') or (role='STUDENT' and id=?) or
            (role in ('STAFF','MAINTENANCE_STAFF','DEPARTMENT_STAFF') and (id=? or department=?)))
            """, (rs,n) -> rs.getObject(1,UUID.class), reporter,assigned,row.path("department").asText(null)));
        for (UUID uid : recipients) {
            if (!actor.id.equals(uid))
                db.update("insert into campus_notifications(id,recipient_id,complaint_id,title,message) values(?,?,?,?,left(?,255))",
                    UUID.randomUUID(),uid,id,title,message);
        }
        events.publishEvent(new Change(recipients,id,created));
    }

    void followers(ObjectNode row) {
        String id=row.path("id").asText();
        var recipients=db.query("""
            select distinct student_id from (
              select student_id from effective_support where complaint_id=?
              union select c.reporter from duplicate_reviews r join campus_complaints c on c.id=r.child_id where r.canonical_id=?
            ) f where student_id<>?
            """,(rs,n)->rs.getObject(1,UUID.class),id,id,UUID.fromString(row.path("reported_by").asText()));
        notify(recipients,id,"Following · "+id,"Current status · "+row.path("status").asText());
    }

    void notify(Collection<UUID> recipients,String id,String title,String message) {
        var unique=new HashSet<>(recipients);
        for(UUID user:unique) db.update("insert into campus_notifications(id,recipient_id,complaint_id,title,message) values(?,?,?,?,?)",
            UUID.randomUUID(),user,id,title,message);
        if(!unique.isEmpty()) events.publishEvent(new Change(unique,id,false));
    }

    void hotspot(String complaintId, MaintenanceRisk risk, String message) {
        var recipients = new HashSet<>(db.query("""
            select id from campus_users where active and role in ('ADMIN','SUPER_ADMIN')
            """,(rs,n)->rs.getObject(1,UUID.class)));
        for (UUID uid : recipients)
            db.update("""
                insert into campus_notifications(id,recipient_id,complaint_id,title,message)
                values(?,?,?,?,left(?,255))
                """,UUID.randomUUID(),uid,complaintId,"Predict-Lite · "+risk+" maintenance hotspot",message);
        events.publishEvent(new Change(recipients,complaintId,false));
    }

    // Wake up only authorized dashboards. Each subsequent read rechecks the current permissions.
    @TransactionalEventListener
    public void changed(Change event) {
        listeners.forEach((pending,uid) -> {
            if (event.recipients().contains(uid))
                pending.setResult(Map.of("id",event.complaintId(),"created",event.created()));
        });
    }

    @GetMapping("/events")
    DeferredResult<Map<String,Object>> next(@AuthenticationPrincipal User user) {
        var result = new DeferredResult<Map<String,Object>>(20000L, Map.of());
        listeners.put(result,user.id);
        result.onCompletion(() -> listeners.remove(result));
        return result;
    }

    @GetMapping("/notifications")
    List<Map<String,Object>> list(@AuthenticationPrincipal User user,
                                  @RequestParam(defaultValue="false") boolean unreadOnly,
                                  @RequestParam(defaultValue="100") int limit) {
        return db.queryForList("""
            select *, 'COMPLAINT' as type from campus_notifications
            where recipient_id=? and (not ? or is_read=false) order by created_at desc limit ?
            """,user.id,unreadOnly,Math.clamp(limit,1,500));
    }

    @GetMapping("/notifications/unread")
    Integer unread(@AuthenticationPrincipal User user) {
        return db.queryForObject("select count(*) from campus_notifications where recipient_id=? and is_read=false",
            Integer.class,user.id);
    }

    @PostMapping("/notifications/{id}/read")
    void read(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        db.update("update campus_notifications set is_read=true where recipient_id=? and id=?",user.id,id);
    }

    @PostMapping("/notifications/read")
    void readAll(@AuthenticationPrincipal User user) {
        db.update("update campus_notifications set is_read=true where recipient_id=?",user.id);
    }
}
