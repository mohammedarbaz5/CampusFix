package com.campusfix;

import io.jsonwebtoken.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {
    static final String COOKIE = "campus_refresh";
    record Issued(AuthDtos.Session body, ResponseCookie cookie) {}
    private final JdbcTemplate db;
    private final UserRepository users;
    private final Tokens tokens;
    private final AuditLog audit;
    private final Duration ttl;
    private final boolean secure;

    SessionService(JdbcTemplate db, UserRepository users, Tokens tokens, AuditLog audit,
                   @Value("${campus.refresh-ttl}") Duration ttl, @Value("${campus.secure}") boolean secure) {
        this.db = db;
        this.users = users;
        this.tokens = tokens;
        this.audit = audit;
        this.ttl = ttl;
        this.secure = secure;
    }

    private ResponseCookie cookie(String value, Duration age) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(secure).sameSite("Lax")
            .path("/api/v1/auth").maxAge(age).build();
    }

    ResponseCookie clearCookie() {
        return cookie("", Duration.ZERO);
    }

    Issued start(User user) {
        UUID id = UUID.randomUUID();
        Instant end = Instant.now().plus(ttl);
        db.update("insert into auth_sessions(id,user_id,expires_at) values (?,?,?)", id, user.id, end.atOffset(ZoneOffset.UTC));
        return issue(user, id, end);
    }

    private Issued issue(User user, UUID id, Instant end) {
        String raw = Tokens.random();
        db.update("insert into refresh_tokens(digest,session_id) values (?,?)", Tokens.hash(raw), id);
        return new Issued(tokens.issue(user, id, end), cookie(raw, Duration.between(Instant.now(), end)));
    }

    private record Family(UUID id, UUID user, Instant end) {}

    private Optional<Family> find(String raw) {
        if (raw == null || raw.length() != 43) return Optional.empty();
        return db.query("""
            select s.id,s.user_id,s.expires_at from auth_sessions s
            join refresh_tokens r on s.id=r.session_id
            where r.digest=? and s.revoked=false and s.expires_at > CURRENT_TIMESTAMP
            """, (rs, n) -> new Family(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                rs.getTimestamp(3).toInstant()), Tokens.hash(raw)).stream().findFirst();
    }

    // Return empty on replay so revocation commits before the controller reports 401.
    @Transactional
    public Optional<Issued> rotate(String raw) {
        Family family = find(raw).orElse(null);
        if (family == null) return Optional.empty();
        User user = users.lock(family.user()).orElseThrow(ApiError::unauthorized);
        if (!user.active || find(raw).isEmpty()) return Optional.empty();
        int changed = db.update("update refresh_tokens set used=true where digest=? and used=false", Tokens.hash(raw));
        if (changed != 1) {
            revoke(family);
            audit.write(user, "REFRESH_REPLAY", user.email);
            return Optional.empty();
        }
        audit.write(user, "REFRESH", user.email);
        return Optional.of(issue(user, family.id(), family.end()));
    }

    private void revoke(Family family) {
        db.update("update auth_sessions set revoked=true where id=?", family.id());
    }

    @Transactional
    public void logout(String raw, String authorization) {
        if (authorization != null && authorization.startsWith("Bearer ")) {
            validate(authorization.substring(7)).ifPresent(access -> {
                User user = access.user();
                db.update("update auth_sessions set revoked=true where id=? and user_id=?", access.sessionId(),user.id);
                audit.write(user, "LOGOUT", user.email);
            });
        }
        find(raw).ifPresent(family -> {
            var user = users.findById(family.user()).orElseThrow(ApiError::unauthorized);
            revoke(family);
            audit.write(user, "LOGOUT", user.email);
        });
    }

    void revokeAll(User user) {
        db.update("update auth_sessions set revoked=true where user_id=?", user.id);
        db.update("delete from password_resets where user_id=?", user.id);
    }

    private record Access(User user, UUID sessionId) {}

    Optional<User> authenticate(String jwt) {
        return validate(jwt).map(Access::user);
    }

    private Optional<Access> validate(String jwt) {
        Claims claims;
        UUID uid;
        UUID sid;
        try {
            claims = tokens.verify(jwt);
            if (claims.getSubject() == null || claims.get("sid") == null) return Optional.empty();
            uid = UUID.fromString(claims.getSubject());
            sid = UUID.fromString(claims.get("sid", String.class));
        } catch (JwtException | IllegalArgumentException ignored) {
            return Optional.empty();
        }
        if (db.queryForObject("""
            select count(*) from auth_sessions where id=? and user_id=? and revoked=false
            and expires_at > CURRENT_TIMESTAMP
            """, Integer.class, sid, uid) != 1) return Optional.empty();
        return users.findById(uid).filter(u -> u.active && u.role.name().equals(claims.get("role")))
            .map(user -> new Access(user,sid));
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    @Transactional
    public void cleanup() {
        db.update("delete from auth_sessions where expires_at <= CURRENT_TIMESTAMP or revoked=true");
        db.update("delete from password_resets where expires_at <= CURRENT_TIMESTAMP");
        db.update("delete from campus_evidence where complaint_id is null and created_at < ?",
            OffsetDateTime.now().minusDays(1));
    }
}
