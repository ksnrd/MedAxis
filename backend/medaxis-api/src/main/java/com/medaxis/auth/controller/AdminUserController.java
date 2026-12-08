package com.medaxis.auth.controller;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DuplicateKeyException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/users")
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class AdminUserController {
    private static final Set<String> ALLOWED_ROLES =
        Set.of("Administrator", "Doctor", "Receptionist", "Nurse");

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public AdminUserController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    public record CreateUserRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(max = 160) String fullName,
        @NotBlank @Size(min = 12, max = 72) String password,
        @NotEmpty List<String> roles,
        UUID doctorId
    ) {}

    public record UpdateUserRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(max = 160) String fullName,
        @NotEmpty List<String> roles,
        boolean active,
        UUID doctorId
    ) {}

    public record ResetPasswordRequest(@NotBlank @Size(min = 12, max = 72) String password) {}

    @GetMapping
    public List<Map<String, Object>> listUsers() {
        return jdbc.query("""
            SELECT u.id, u.email, u.full_name, u.is_active, u.created_at, u.updated_at,
                   u.doctor_id, doc.name AS doctor_name,\n                   COALESCE(array_agg(r.role) FILTER (WHERE r.role IS NOT NULL), ARRAY[]::varchar[]) AS roles
            FROM app_users u LEFT JOIN app_user_roles r ON r.user_id = u.id
            LEFT JOIN doctors doc ON doc.id=u.doctor_id
            GROUP BY u.id, doc.name ORDER BY LOWER(u.full_name), LOWER(u.email)
            """, (rs, rowNum) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("email", rs.getString("email"));
                item.put("fullName", rs.getString("full_name"));
                item.put("active", rs.getBoolean("is_active"));
                item.put("createdAt", rs.getTimestamp("created_at").toInstant());
                item.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                item.put("roles", Arrays.asList((String[]) rs.getArray("roles").getArray()));\n                item.put("doctorId", rs.getObject("doctor_id", UUID.class));\n                item.put("doctorName", rs.getString("doctor_name"));
                return item;
            });
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> createUser(@Valid @RequestBody CreateUserRequest request) {
        List<String> roles = validateRoles(request.roles());
        validateDoctorLink(roles, request.doctorId());
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO app_users(id, email, password_hash, full_name, is_active, doctor_id)
                VALUES (?, ?, ?, ?, TRUE, ?)
                """, id, request.email().trim().toLowerCase(),
                passwordEncoder.encode(request.password()), request.fullName().trim(), request.doctorId());
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A staff account with this email already exists.");
        }
        replaceRoles(id, roles);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
            "id", id, "email", request.email().trim().toLowerCase(),
            "fullName", request.fullName().trim(), "active", true, "roles", roles));
    }

    @PutMapping("/{id}")
    @Transactional
    public Map<String, Object> updateUser(@PathVariable UUID id,
                                           @Valid @RequestBody UpdateUserRequest request) {
        List<String> roles = validateRoles(request.roles());
        validateDoctorLink(roles, request.doctorId());
        requireUser(id);
        boolean removesAdmin = isActiveAdministrator(id)
            && (!request.active() || !roles.contains("Administrator"));
        if (removesAdmin) ensureAnotherActiveAdministratorExists(id);
        try {
            jdbc.update("""
                UPDATE app_users SET email=?, full_name=?, is_active=?, doctor_id=?, updated_at=CURRENT_TIMESTAMP
                WHERE id=?
                """, request.email().trim().toLowerCase(), request.fullName().trim(), request.active(), request.doctorId(), id);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A staff account with this email already exists.");
        }
        replaceRoles(id, roles);
        return Map.of("id", id, "email", request.email().trim().toLowerCase(),
            "fullName", request.fullName().trim(), "active", request.active(), "roles", roles);
    }

    @PatchMapping("/{id}/status")
    @Transactional
    public Map<String, Object> updateStatus(@PathVariable UUID id, @RequestBody Map<String, Boolean> body) {
        Boolean active = body.get("active");
        if (active == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "active is required.");
        requireUser(id);
        if (!active && isActiveAdministrator(id)) ensureAnotherActiveAdministratorExists(id);
        jdbc.update("UPDATE app_users SET is_active=?, updated_at=CURRENT_TIMESTAMP WHERE id=?", active, id);
        return Map.of("id", id, "active", active);
    }

    @PutMapping("/{id}/password")
    @Transactional
    public ResponseEntity<?> resetPassword(@PathVariable UUID id,
                                            @Valid @RequestBody ResetPasswordRequest request) {
        requireUser(id);
        jdbc.update("UPDATE app_users SET password_hash=?, updated_at=CURRENT_TIMESTAMP WHERE id=?",
            passwordEncoder.encode(request.password()), id);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }

    private void validateDoctorLink(List<String> roles, UUID doctorId) {
        if (roles.contains("Doctor") && doctorId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Select the doctor record linked to this Doctor staff account.");
        }
        if (doctorId != null) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM doctors WHERE id=? AND active=TRUE", Integer.class, doctorId);
            if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "The selected doctor record is not active.");
        }
    }

    private List<String> validateRoles(List<String> roles) {
        if (roles == null || roles.isEmpty() || roles.stream().anyMatch(r -> !ALLOWED_ROLES.contains(r))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "At least one valid role is required: Administrator, Doctor, Receptionist or Nurse.");
        }
        return roles.stream().distinct().toList();
    }

    private void replaceRoles(UUID id, List<String> roles) {
        jdbc.update("DELETE FROM app_user_roles WHERE user_id=?", id);
        roles.forEach(role -> jdbc.update("INSERT INTO app_user_roles(user_id, role) VALUES (?, ?)", id, role));
    }

    private void requireUser(UUID id) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM app_users WHERE id=?", Integer.class, id);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff user not found.");
    }

    private boolean isActiveAdministrator(UUID id) {
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*) FROM app_users u JOIN app_user_roles r ON r.user_id=u.id
            WHERE u.id=? AND u.is_active=TRUE AND r.role='Administrator'
            """, Integer.class, id);
        return count != null && count > 0;
    }

    private void ensureAnotherActiveAdministratorExists(UUID excludedId) {
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*) FROM app_users u JOIN app_user_roles r ON r.user_id=u.id
            WHERE u.is_active=TRUE AND r.role='Administrator' AND u.id<>?
            """, Integer.class, excludedId);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "The last active Administrator cannot be deactivated or have the Administrator role removed.");
        }
    }
}
