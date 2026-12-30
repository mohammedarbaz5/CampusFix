package com.campusfix;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.campusfix.AuthDtos.*;
import static com.campusfix.AuthService.optional;

@Service
@Transactional
public class AccountService {
    private final UserRepository users;
    private final PasswordService passwords;
    private final SessionService sessions;
    private final AuditLog audit;

    AccountService(UserRepository users, PasswordService passwords, SessionService sessions, AuditLog audit) {
        this.users = users;
        this.passwords = passwords;
        this.sessions = sessions;
        this.audit = audit;
    }

    static void authorize(User actor, Role role) {
        if (role == null || !actor.role.admin() || (role.admin() && actor.role != Role.SUPER_ADMIN))
            throw ApiError.denied();
    }

    private User target(User actor, UUID id) {
        User user = users.lock(id).orElseThrow(ApiError::missing);
        authorize(actor, user.role);
        if (actor.id.equals(id)) throw ApiError.denied();
        return user;
    }

    public UserView toggle(User actor, UUID id) {
        User user = target(actor, id);
        user.active = !user.active;
        sessions.revokeAll(user);
        audit.write(actor, user.active ? "ACCOUNT_ENABLED" : "ACCOUNT_DISABLED", user.email);
        return UserView.of(user);
    }

    public UserView role(User actor, UUID id, Role role) {
        User user = target(actor, id);
        authorize(actor, role);
        user.role = role;
        sessions.revokeAll(user);
        audit.write(actor, "ROLE_CHANGE", user.email, role.name());
        return UserView.of(user);
    }

    public UserView edit(User actor, UUID id, Profile patch) {
        User user = users.lock(id).orElseThrow(ApiError::missing);
        boolean self = actor.id.equals(id);
        if (!self) authorize(actor, user.role);
        if (optional(patch.name()) != null) user.name = patch.name().strip();
        if (patch.phone() != null) user.phone = optional(patch.phone());
        if (patch.program() != null) user.program = optional(patch.program());
        if (patch.academicYear() != null) user.academicYear = optional(patch.academicYear());
        if (patch.section() != null) user.section = optional(patch.section());
        if (patch.semester() != null) user.semester = optional(patch.semester());
        if (actor.role.admin()) {
            if (patch.department() != null) user.department = optional(patch.department());
            if (patch.designation() != null) user.designation = optional(patch.designation());
            if (patch.employeeId() != null) user.employeeId = optional(patch.employeeId());
        }
        audit.write(actor, "PROFILE_UPDATED", user.email);
        return UserView.of(user);
    }

    public UserView provision(User actor, Registration request) {
        authorize(actor, request.role());
        if (request.role() == Role.STUDENT) throw ApiError.denied();
        return create(actor, request);
    }

    UserView create(User actor, Registration request) {
        var user = new User(AuthService.email(request.email()), request.name(), request.role());
        user.passwordHash = passwords.encode(request.password());
        user.department = optional(request.department());
        user.employeeId = optional(request.employeeId());
        user.designation = optional(request.designation());
        user.phone = optional(request.phone());
        users.saveAndFlush(user);
        audit.write(actor, actor == null ? "INVITE_ACCEPTED" : "PROVISION", user.email, user.role.name());
        return UserView.of(user);
    }
}
