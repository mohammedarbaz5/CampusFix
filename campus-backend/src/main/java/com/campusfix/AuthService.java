package com.campusfix;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static com.campusfix.AuthDtos.*;

@Service
public class AuthService implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordService passwords;
    private final SessionService sessions;
    private final AuditLog audit;
    private final DepartmentCatalog departments;

    @Value("${campus.bootstrap-email}") private String bootstrapEmail;
    @Value("${campus.bootstrap-password}") private String bootstrapPassword;

    AuthService(UserRepository users, PasswordService passwords, SessionService sessions, AuditLog audit,
                DepartmentCatalog departments) {
        this.departments = departments;
        this.users = users;
        this.passwords = passwords;
        this.sessions = sessions;
        this.audit = audit;
    }

    static String email(String email) { return email.strip().toLowerCase(Locale.ROOT); }
    static String optional(String s) { return s == null || s.isBlank() ? null : s.strip(); }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (bootstrapEmail.isBlank() && bootstrapPassword.isBlank()) return;
        if (!bootstrapEmail.contains("@") || bootstrapPassword.isBlank())
            throw new IllegalStateException("Both bootstrap administrator settings are required.");
        String target = email(bootstrapEmail);
        if (users.findByEmail(target).isPresent()) return;
        var admin = new User(target, "Campus administrator", Role.SUPER_ADMIN);
        admin.passwordHash = passwords.encode(bootstrapPassword);
        users.saveAndFlush(admin);
        audit.write(null, "BOOTSTRAP_ADMIN", target);
    }

    @Transactional
    public SessionService.Issued login(Login request) {
        String email = email(request.email());
        User user = users.lockEmail(email).orElse(null);
        if (!passwords.matches(user, request.password()) || !user.active) {
            audit.failure("LOGIN_FAILED", email);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }
        audit.write(user, "LOGIN", email);
        return sessions.start(user);
    }

    @Transactional
    public SessionService.Issued register(Registration request) {
        if (request.role() != null && request.role() != Role.STUDENT) throw ApiError.denied();
        var user = new User(email(request.email()), request.name(), Role.STUDENT);
        user.department = optional(request.department());
        if (user.department != null) user.department = departments.academicName(user.department);
        user.rollNumber = optional(request.rollNumber());
        if (user.rollNumber == null) throw ApiError.bad("Student roll number required.");
        user.passwordHash = passwords.encode(request.password());
        users.saveAndFlush(user);
        audit.write(user, "REGISTER", user.email, user.role.name());
        return sessions.start(user);
    }

    @Transactional
    public SessionService.Issued google(OidcUser oidc) {
        if (!Boolean.TRUE.equals(oidc.getEmailVerified()) || oidc.getEmail() == null) throw ApiError.denied();
        String address = email(oidc.getEmail());
        var user = users.findByGoogleSubject(oidc.getSubject()).orElseGet(() -> {
            // A verified Google address alone must never take over a password account.
            if (users.findByEmail(address).isPresent()) throw ApiError.denied();
            String name = optional(oidc.getFullName());
            User student = new User(address, name == null ? address.split("@")[0] : name, Role.STUDENT);
            student.googleSubject = oidc.getSubject();
            return users.saveAndFlush(student);
        });
        if (!user.active || !user.email.equals(address)) throw ApiError.denied();
        audit.write(user, "GOOGLE_LOGIN", user.email);
        return sessions.start(user);
    }
}
