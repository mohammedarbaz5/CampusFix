package com.campusfix;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.campusfix.AuthDtos.*;

@Service
public class PasswordService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final SessionService sessions;
    private final JdbcTemplate db;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final Duration resetTtl;
    private final String dummyHash;

    PasswordService(UserRepository users, PasswordEncoder encoder, SessionService sessions, JdbcTemplate db,
                    AuditLog audit, ApplicationEventPublisher events, @Value("${campus.reset-ttl}") Duration ttl) {
        this.users = users;
        this.encoder = encoder;
        this.sessions = sessions;
        this.db = db;
        this.audit = audit;
        this.events = events;
        resetTtl = ttl;
        dummyHash = encoder.encode(Tokens.random());
    }

    @Value("${campus.local-password-policy:false}") private boolean local;

    boolean localPolicy() { return local; }

    String encode(String password) {
        if (password == null || password.isBlank() ||
                (local ? password.codePointCount(0, password.length()) != 6 : password.codePointCount(0, password.length()) < 10) ||
                password.getBytes(StandardCharsets.UTF_8).length > 72 || password.indexOf(0) >= 0)
            throw ApiError.bad(local ? "Password must contain exactly 6 characters." : "Use a password of at least 10 characters and at most 72 UTF-8 bytes.");
        return encoder.encode(password);
    }

    boolean matches(User user, String password) {
        boolean exists = user != null && user.passwordHash != null;
        return password.getBytes(StandardCharsets.UTF_8).length <= 72
            && encoder.matches(password, exists ? user.passwordHash : dummyHash) && exists;
    }

    record Recovery(String email, String token) {}

    @Transactional
    public void request(String email) {
        String target = AuthService.email(email);
        audit.write(null, "RESET_REQUEST", target);
        users.lockEmail(target).filter(u -> u.active).ifPresent(user -> {
            String token = Tokens.random();
            db.update("delete from password_resets where user_id=?", user.id);
            db.update("insert into password_resets(digest,user_id,expires_at) values(?,?,?)",
                Tokens.hash(token), user.id, OffsetDateTime.now().plus(resetTtl));
            events.publishEvent(new Recovery(user.email, token));
        });
    }

    @Transactional
    public void reset(Reset reset) {
        String hash = Tokens.hash(reset.token());
        var invalid = ApiError.bad("Invalid or expired password reset link.");
        UUID id = db.query("select user_id from password_resets where digest=? and expires_at > CURRENT_TIMESTAMP",
            (rs, n) -> rs.getObject(1, UUID.class), hash).stream().findFirst().orElseThrow(() -> invalid);
        User user = users.lock(id).filter(u -> u.active).orElseThrow(() -> invalid);
        if (db.update("delete from password_resets where digest=? and expires_at > CURRENT_TIMESTAMP", hash) != 1)
            throw invalid;
        user.passwordHash = encode(reset.newPassword());
        sessions.revokeAll(user);
        audit.write(user, "PASSWORD_RESET", user.email);
    }

    @Transactional
    public void change(User actor, PasswordChange change) {
        User user = users.lock(actor.id).orElseThrow(ApiError::unauthorized);
        if (!matches(user, change.currentPassword())) {
            audit.failure("PASSWORD_CHANGE_FAILED", user.email);
            throw ApiError.bad("Current password is incorrect.");
        }
        user.passwordHash = encode(change.newPassword());
        sessions.revokeAll(user);
        audit.write(user, "PASSWORD_CHANGED", user.email);
    }
}
