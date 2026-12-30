package com.campusfix;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.campusfix.AuthDtos.*;

@RestController
@RequestMapping("/api/v1")
@Transactional
public class InvitationController {
    public record Invite(@NotBlank @Size(max=120) String name, @Email @NotBlank @Size(max=254) String email,
                         @NotNull Role role, @Size(max=120) String department, @Size(max=64) String employeeId,
                         @Size(max=120) String designation, @Size(max=32) String phone) {}
    private final JdbcTemplate db;
    private final AuditLog audit;
    private final AccountService accounts;
    private final UserRepository users;
    private final org.springframework.context.ApplicationEventPublisher events;

    InvitationController(JdbcTemplate db, AuditLog audit, AccountService accounts, UserRepository users,
                         org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.db = db;
        this.audit = audit;
        this.accounts = accounts;
        this.users = users;
    }

    @PostMapping("/admin/invitations")
    Map<String,Object> invite(@AuthenticationPrincipal User actor, @Valid @RequestBody Invite request) {
        String token = Tokens.random();
        UUID id = issue(actor, request, token);
        return Map.of("token",token, "id",id, "name",request.name(), "email",request.email());
    }

    record Activation(UUID id, String email, String token) {
        @Override public String toString() { return "Activation " + id; }
    }

    UUID activate(User actor, Invite request) {
        if (actor.role != Role.SUPER_ADMIN) throw ApiError.denied();
        String token = Tokens.random();
        UUID id = issue(actor, request, token);
        queue(id, request.email(), token);
        return id;
    }

    private void queue(UUID id, String email, String token) {
        db.update("update invitations set delivery_status='PENDING' where id=?",id);
        events.publishEvent(new Activation(id,email,token));
    }

    private UUID issue(User actor, Invite request, String token) {
        AccountService.authorize(actor, request.role());
        if (request.role() == Role.STUDENT) throw ApiError.denied();
        String email = AuthService.email(request.email());
        if (users.findByEmail(email).isPresent()) throw ApiError.bad("Account already exists.");
        if (request.employeeId() != null && Boolean.TRUE.equals(db.queryForObject(
                "select exists(select 1 from campus_users where employee_id=?)", Boolean.class, request.employeeId())))
            throw ApiError.bad("Employee ID is already in use.");
        UUID id = UUID.randomUUID();
        db.update("""
            insert into invitations(id,digest,email,name,role,department,employee_id,designation,phone,status,created_at,expires_at)
            values (?,?,?,?,?,?,?,?,?,'PENDING',CURRENT_TIMESTAMP,?)
            """, id, Tokens.hash(token), email, request.name(), request.role().name(), request.department(),
            request.employeeId(), request.designation(), request.phone(), OffsetDateTime.now().plusDays(3));
        audit.write(actor, "INVITE_CREATED", email, request.role().name());
        return id;
    }

    @GetMapping("/admin/invitations")
    List<Map<String,Object>> list() {
        return db.queryForList("""
            select id,email,name,role,department,expires_at,
              case when status='PENDING' and expires_at <= CURRENT_TIMESTAMP then 'EXPIRED' else status end as status
              from invitations where delivery_status is null order by created_at desc
            """);
    }

    @PostMapping("/admin/invitations/{id}/{operation:renew|revoke}")
    Map<String,String> update(@AuthenticationPrincipal User actor, @PathVariable UUID id,
                              @PathVariable String operation) {
        var row = db.queryForList("select email,role,delivery_status from invitations where id=? and status='PENDING' for update", id)
            .stream().findFirst().orElseThrow(ApiError::missing);
        AccountService.authorize(actor, Role.valueOf((String)row.get("role")));
        boolean activation = row.get("delivery_status") != null;
        if (activation && actor.role != Role.SUPER_ADMIN) throw ApiError.denied();
        audit.write(actor, "INVITE_" + operation.toUpperCase(Locale.ROOT), (String)row.get("email"));
        if (operation.equals("revoke")) {
            db.update("update invitations set status='REVOKED' where id=?", id);
            return Map.of("status","REVOKED");
        }
        String token = Tokens.random();
        db.update("update invitations set digest=?, expires_at=? where id=?",
            Tokens.hash(token), OffsetDateTime.now().plusDays(3), id);
        if (activation) {
            queue(id,(String)row.get("email"),token);
            return Map.of("delivery","PENDING");
        }
        return Map.of("token", token);
    }

    @PostMapping("/invitations/{operation:lookup|accept|reject}")
    Object redeem(@PathVariable String operation, @Valid @RequestBody InviteAction request) {
        var invitation = db.query("""
            select * from invitations where digest=? and status='PENDING' and expires_at > CURRENT_TIMESTAMP for update
            """, (rs,n) -> new Invite(rs.getString("name"),rs.getString("email"),Role.valueOf(rs.getString("role")),
                rs.getString("department"),rs.getString("employee_id"),rs.getString("designation"),rs.getString("phone")),
            Tokens.hash(request.token())).stream().findFirst()
            .orElseThrow(() -> ApiError.bad("Invalid or expired invitation."));
        if (operation.equals("lookup")) return invitation;
        boolean accept = operation.equals("accept");
        db.update("update invitations set status=? where digest=?", accept ? "ACCEPTED" : "REJECTED",
            Tokens.hash(request.token()));
        if (!accept) {
            audit.write(null, "INVITE_REJECTED", invitation.email());
            return new Message("Invitation declined.");
        }
        return accounts.create(null, new Registration(invitation.name(), invitation.email(), request.password(),
            invitation.department(), null, invitation.employeeId(), invitation.designation(), invitation.phone(),
            invitation.role()));
    }
}
