package com.campusfix;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record Login(@NotBlank @Email @Size(max=254) String email,
                        @NotBlank @Size(max=72) String password) {}

    public record Registration(@NotBlank @Size(max=120) String name,
                               @NotBlank @Email @Size(max=254) String email,
                               @NotBlank @Size(max=72) String password,
                               @Size(max=120) String department,
                               @Size(max=64) String rollNumber,
                               @Size(max=64) String employeeId,
                               @Size(max=120) String designation,
                               @Size(max=32) String phone,
                               Role role) {}

    public record Forgot(@NotBlank @Email @Size(max=254) String email) {}
    public record Reset(@NotBlank @Size(max=128) String token, @NotBlank @Size(max=72) String newPassword) {}
    public record PasswordChange(@NotBlank @Size(max=72) String currentPassword,
                                 @NotBlank @Size(max=72) String newPassword) {}
    public record Profile(@Size(max=120) String name, @Size(max=32) String phone,
                          @Size(max=120) String department, @Size(max=120) String designation,
                          @Size(max=64) String employeeId, @Size(max=120) String program,
                          @Size(max=40) String academicYear, @Size(max=40) String section,
                          @Size(max=40) String semester) {}
    public record RoleChange(@NotNull Role role) {}
    public record InviteAction(@NotBlank @Size(max=128) String token, @Size(max=72) String password) {}

    public record UserView(UUID id, String email, String name, Role role, boolean isActive,
                           String department, String assignedDepartment, String rollNumber,
                           String employeeId, String designation, String program, String academicYear,
                           String section, String semester, String phone, LocalDate joinedAt,
                           String avatarInitials, String avatarColor) {
        static UserView of(User u) {
            var names = u.name.strip().split("\\s+");
            String initials = names[0].substring(0, 1);
            if (names.length > 1) initials += names[names.length-1].substring(0, 1);
            return new UserView(u.id, u.email, u.name, u.role, u.active, u.department, u.department,
                u.rollNumber, u.employeeId, u.designation, u.program, u.academicYear, u.section,
                u.semester, u.phone, u.createdAt.atZone(ZoneOffset.UTC).toLocalDate(),
                initials.toUpperCase(java.util.Locale.ROOT), "bg-indigo-600");
        }
    }
    public record Session(String accessToken, Instant expiresAt, UserView user) {}
    public record Message(String message) {}
}
