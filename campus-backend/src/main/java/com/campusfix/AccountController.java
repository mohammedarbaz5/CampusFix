package com.campusfix;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.campusfix.AuthDtos.*;

@RestController
@RequestMapping("/api/v1")
public class AccountController {
    private final UserRepository users;
    private final AccountService accounts;
    private final AuditLog audit;

    AccountController(UserRepository users, AccountService accounts, AuditLog audit) {
        this.users = users;
        this.accounts = accounts;
        this.audit = audit;
    }

    @GetMapping("/admin/users")
    List<UserView> list() {
        return users.findAllByOrderByCreatedAtDesc().stream().map(UserView::of).toList();
    }

    @GetMapping("/admin/users/{id}")
    UserView user(@PathVariable UUID id) {
        return users.findById(id).map(UserView::of).orElseThrow(ApiError::missing);
    }

    @PostMapping("/admin/users")
    UserView create(@AuthenticationPrincipal User actor, @Valid @RequestBody Registration request) {
        return accounts.provision(actor, request);
    }

    @PatchMapping("/auth/me")
    UserView me(@AuthenticationPrincipal User actor, @Valid @RequestBody Profile patch) {
        return accounts.edit(actor, actor.id, patch);
    }

    @PatchMapping("/admin/users/{id}")
    UserView edit(@AuthenticationPrincipal User actor, @PathVariable UUID id, @Valid @RequestBody Profile patch) {
        return accounts.edit(actor, id, patch);
    }

    @PatchMapping("/admin/users/{id}/role")
    UserView role(@AuthenticationPrincipal User actor, @PathVariable UUID id, @Valid @RequestBody RoleChange change) {
        return accounts.role(actor, id, change.role());
    }

    @PostMapping("/admin/users/{id}/toggle")
    UserView toggle(@AuthenticationPrincipal User actor, @PathVariable UUID id) {
        return accounts.toggle(actor, id);
    }

    @GetMapping("/admin/audit")
    List<Map<String, Object>> audit(@RequestParam(defaultValue="50") int limit) {
        return audit.recent(limit);
    }
}
