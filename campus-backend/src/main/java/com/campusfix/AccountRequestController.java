package com.campusfix;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static com.campusfix.AuthService.optional;

@RestController
@RequestMapping("/api/v1")
@Transactional
public class AccountRequestController {
    record Submission(@NotBlank @Pattern(regexp="STAFF|ADMIN") String requestedType,
                      @NotBlank @Size(max=120) String name, @NotBlank @Email @Size(max=254) String email,
                      @Size(max=64) String employeeId, @Size(max=40) String department,
                      @NotBlank @Size(max=120) String designation, @NotBlank @Size(max=1500) String reason) {
        @JsonAnySetter
        public void unexpected(String key, Object ignored) {
            throw new IllegalArgumentException("Unexpected request field");
        }
    }
    record Receipt(String requestedType, String status) {}
    record Decision(Role role, @Size(max=40) String department, @Size(max=500) String rejectionReason) {}

    private static final String VIEW = """
        select r.*, i.delivery_status,
          case when i.status='PENDING' and i.expires_at <= CURRENT_TIMESTAMP then 'EXPIRED'
               else i.status end as activation_status
        from account_requests r left join invitations i on i.id=r.invitation_id
        """;
    private final JdbcTemplate db;
    private final InvitationController invitations;
    private final AuditLog audit;

    AccountRequestController(JdbcTemplate db, InvitationController invitations, AuditLog audit) {
        this.db = db;
        this.invitations = invitations;
        this.audit = audit;
    }

    private void validateDepartment(String code) {
        if (code == null || !Boolean.TRUE.equals(db.queryForObject("""
            select exists(select 1 from campus_departments where kind='OPERATIONAL' and code=?)
            """, Boolean.class, code))) throw ApiError.bad("Select an operational department.");
    }

    @PostMapping("/account-requests")
    @ResponseStatus(HttpStatus.CREATED)
    Receipt submit(@Valid @RequestBody Submission data) {
        String email = AuthService.email(data.email());
        String department = optional(data.department());
        String employeeId = optional(data.employeeId());
        if ("STAFF".equals(data.requestedType()) && (employeeId == null || department == null))
            throw ApiError.bad("Enter your employee ID and select a department.");
        if (department != null) validateDepartment(department);
        int inserted = db.update("""
            insert into account_requests(id,name,email,employee_id,department,designation,reason,requested_type)
            select ?,?,?,?,?,?,?,?
            where not exists (select 1 from campus_users where email=?)
              and not exists (select 1 from invitations where email=? and status='PENDING' and expires_at>CURRENT_TIMESTAMP)
            on conflict (email,pending_slot) do nothing
            """, UUID.randomUUID(),data.name().strip(),email,employeeId,department,
            data.designation().strip(),data.reason().strip(),data.requestedType(),email,email);
        // Keep the reason private for existing accounts, open invitations and pending requests.
        if (inserted != 1) throw new ResponseStatusException(HttpStatus.CONFLICT,
            "A new request could not be submitted for this email. Contact your campus administrator for help.");
        return new Receipt(data.requestedType(), "PENDING");
    }

    @GetMapping("/admin/account-requests")
    List<Map<String,Object>> list() {
        return db.queryForList(VIEW + " order by (r.status='PENDING') desc, r.created_at desc");
    }

    @GetMapping("/admin/account-requests/count")
    Map<String,Long> count() {
        return Map.of("pending", db.queryForObject("select count(*) from account_requests where status='PENDING'", Long.class));
    }

    @GetMapping("/admin/account-requests/{id}")
    Map<String,Object> details(@PathVariable UUID id) {
        return db.queryForList(VIEW + " where r.id=?",id).stream().findFirst().orElseThrow(ApiError::missing);
    }

    @PostMapping("/admin/account-requests/{id}/{action:approve|reject|cancel}")
    Map<String,Object> review(@AuthenticationPrincipal User actor, @PathVariable UUID id,
                              @PathVariable String action, @Valid @RequestBody Decision decision) {
        if (actor.role != Role.SUPER_ADMIN) throw ApiError.denied();
        var row = db.queryForList("select * from account_requests where id=? for update",id)
            .stream().findFirst().orElseThrow(ApiError::missing);
        if (!"PENDING".equals(row.get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"This request has already been reviewed.");
        String email = (String) row.get("email");
        String role = null, department = null, reason = null;
        UUID invitation = null;
        String status;
        switch (action) {
            case "approve" -> {
                status = "APPROVED";
                if (decision.role() == null || !(decision.role().staff() || decision.role() == Role.ADMIN))
                    throw ApiError.bad("Select a staff or administrator role.");
                if (("STAFF".equals(row.get("requested_type")) && !decision.role().staff())
                        || ("ADMIN".equals(row.get("requested_type")) && decision.role() != Role.ADMIN))
                    throw ApiError.bad("Choose a role that matches the requested account type.");
                role = decision.role().name();
                department = decision.department();
                validateDepartment(department);
                invitation = invitations.activate(actor, new InvitationController.Invite(
                    (String)row.get("name"), email, decision.role(), department,
                    (String)row.get("employee_id"), (String)row.get("designation"), null));
            }
            case "reject" -> {
                status = "REJECTED";
                reason = optional(decision.rejectionReason());
                if (reason == null) throw ApiError.bad("Enter a rejection reason.");
            }
            case "cancel" -> status = "CANCELLED";
            default -> throw ApiError.bad("Invalid decision.");
        }
        db.update("""
            update account_requests set status=?,pending_slot=null,assigned_role=?,assigned_department=?,invitation_id=?,
              reviewed_by=?,rejection_reason=?,updated_at=CURRENT_TIMESTAMP,reviewed_at=CURRENT_TIMESTAMP where id=?
            """,status,role,department,invitation,actor.id,reason,id);
        audit.write(actor,"ACCOUNT_REQUEST_" + status,email,id.toString());
        return details(id);
    }
}
