package com.campusfix;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.campusfix.AuthDtos.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;
    private final SessionService sessions;
    private final PasswordService passwords;

    @Value("${campus.google-id}") private String googleId;
    @Value("${campus.google-secret}") private String googleSecret;

    @GetMapping("/password-policy")
    Map<String,Boolean> policy() {
        return Map.of("exactSix", passwords.localPolicy());
    }

    @GetMapping("/providers")
    Map<String,Boolean> providers() {
        return Map.of("google", !googleId.isBlank() && !googleSecret.isBlank());
    }

    private final DepartmentCatalog departments;

    @GetMapping("/academic-departments")
    java.util.List<DepartmentCatalog.Choice> academicDepartments() {
        return departments.academic();
    }

    AuthController(AuthService auth, SessionService sessions, PasswordService passwords,
                   DepartmentCatalog departments) {
        this.departments = departments;
        this.auth = auth;
        this.sessions = sessions;
        this.passwords = passwords;
    }

    private ResponseEntity<Session> response(SessionService.Issued issued) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, issued.cookie().toString())
            .cacheControl(CacheControl.noStore()).body(issued.body());
    }

    @PostMapping("/login")
    ResponseEntity<Session> login(@Valid @RequestBody Login request) {
        return response(auth.login(request));
    }

    @PostMapping("/register")
    ResponseEntity<Session> register(@Valid @RequestBody Registration request) {
        return response(auth.register(request));
    }


    @PostMapping("/refresh")
    ResponseEntity<Session> refresh(@CookieValue(name=SessionService.COOKIE, required=false) String cookie) {
        return response(sessions.rotate(cookie).orElseThrow(ApiError::unauthorized));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name=SessionService.COOKIE, required=false) String cookie,
                                @RequestHeader(name="Authorization",required=false) String authorization) {
        sessions.logout(cookie,authorization);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, sessions.clearCookie().toString()).build();
    }

    @GetMapping("/me")
    UserView me(@AuthenticationPrincipal User user) {
        return UserView.of(user);
    }

    @PostMapping("/forgot-password")
    Message forgot(@Valid @RequestBody Forgot request) {
        passwords.request(request.email());
        return new Message("If the account is eligible, a reset link will be emailed.");
    }

    @PostMapping("/reset-password")
    Message reset(@Valid @RequestBody Reset request) {
        passwords.reset(request);
        return new Message("Password updated. Please sign in again.");
    }

    @PostMapping("/change-password")
    ResponseEntity<Void> change(@AuthenticationPrincipal User user, @Valid @RequestBody PasswordChange request) {
        passwords.change(user, request);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, sessions.clearCookie().toString()).build();
    }
}
