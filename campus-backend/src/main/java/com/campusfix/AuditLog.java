package com.campusfix;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class AuditLog {
    private final JdbcTemplate db;

    AuditLog(JdbcTemplate db) { this.db = db; }

    void write(User actor, String action, String target) {
        write(actor, action, target, null);
    }

    void write(User actor, String action, String target, String details) {
        db.update("""
            insert into auth_audit(id,actor_id,actor_name,actor_role,action,target_email,details)
            values(?,?,?,?,?,?,?)
            """, UUID.randomUUID(), actor == null ? null : actor.id, actor == null ? null : actor.name,
            actor == null ? null : actor.role.name(), action, target, details);
    }

    // Failed authentication attempts must survive a rolled-back login transaction.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void failure(String action, String email) {
        write(null, action, email);
    }

    List<Map<String, Object>> recent(int limit) {
        return db.queryForList("""
            select id,actor_name as performed_by_name,actor_role as performed_by_role,
                   action,target_email,details,created_at from auth_audit order by created_at desc limit ?
            """, Math.clamp(limit, 1, 500));
    }
}
