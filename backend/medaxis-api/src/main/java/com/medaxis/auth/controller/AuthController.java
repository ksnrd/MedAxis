package com.medaxis.auth.controller;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import com.medaxis.auth.dto.LoginRequest;
import com.medaxis.auth.dto.ChangePasswordRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.medaxis.auth.security.JwtService;
import com.medaxis.auth.security.MedAxisUserDetailsService;
import jakarta.validation.Valid;

@RestController
@org.springframework.web.bind.annotation.CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwt;
    private final MedAxisUserDetailsService users;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public AuthController(AuthenticationManager authenticationManager, JwtService jwt,
                          MedAxisUserDetailsService users, JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.authenticationManager = authenticationManager; this.jwt = jwt;
        this.users = users; this.jdbc = jdbc; this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().trim(), request.password()));
            var principal = (org.springframework.security.core.userdetails.UserDetails) authentication.getPrincipal();
            UUID id = users.findUserId(principal.getUsername());
            String fullName = jdbc.queryForObject("SELECT full_name FROM app_users WHERE id=?", String.class, id);
            var roles = principal.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .map(role -> role.substring(5)).toList();
            Map<String,Object> body = new LinkedHashMap<>();
            body.put("accessToken", jwt.generateToken(principal));
            body.put("tokenType", "Bearer");
            body.put("expiresIn", 3600);
            body.put("user", Map.of("id", id, "email", principal.getUsername(),
                "fullName", fullName, "roles", roles));
            return ResponseEntity.ok(body);
        } catch (AuthenticationException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", "Invalid email or password"));
        }
    }


    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(Authentication authentication,
                                             @Valid @RequestBody ChangePasswordRequest request) {
        if (authentication == null || !authentication.isAuthenticated())
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", "Authentication required"));
        String email = authentication.getName();
        String currentHash = jdbc.queryForObject(
            "SELECT password_hash FROM app_users WHERE LOWER(email)=LOWER(?)", String.class, email);
        if (!passwordEncoder.matches(request.currentPassword(), currentHash))
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", "Current password is incorrect."));
        jdbc.update("UPDATE app_users SET password_hash=?, updated_at=CURRENT_TIMESTAMP WHERE LOWER(email)=LOWER(?)",
            passwordEncoder.encode(request.newPassword()), email);
        return ResponseEntity.ok(Map.of("message", "Password changed successfully."));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated())
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Authentication required"));
        var principal = (org.springframework.security.core.userdetails.UserDetails) authentication.getPrincipal();
        UUID id = users.findUserId(principal.getUsername());
        String fullName = jdbc.queryForObject("SELECT full_name FROM app_users WHERE id=?", String.class, id);
        var roles = principal.getAuthorities().stream().map(GrantedAuthority::getAuthority)
            .map(role -> role.substring(5)).toList();
        return ResponseEntity.ok(Map.of("id", id, "email", principal.getUsername(), "fullName", fullName, "roles", roles));
    }
}