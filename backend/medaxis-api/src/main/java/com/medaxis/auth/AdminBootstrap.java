package com.medaxis.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.StringUtils;

@Configuration
public class AdminBootstrap {
    @Bean
    CommandLineRunner bootstrapAdministrator(
            JdbcTemplate jdbc,
            PasswordEncoder encoder,
            @Value("${MEDAXIS_ADMIN_EMAIL:}") String email,
            @Value("${MEDAXIS_ADMIN_PASSWORD:}") String password,
            @Value("${MEDAXIS_ADMIN_FULL_NAME:MedAxis Administrator}") String fullName) {
        return args -> {
            if (!StringUtils.hasText(email) && !StringUtils.hasText(password)) return;
            if (!StringUtils.hasText(email) || !StringUtils.hasText(password))
                throw new IllegalStateException("Set both MEDAXIS_ADMIN_EMAIL and MEDAXIS_ADMIN_PASSWORD to bootstrap the first administrator.");
            if (password.length() < 12)
                throw new IllegalStateException("MEDAXIS_ADMIN_PASSWORD must be at least 12 characters.");
            jdbc.update("""
                INSERT INTO app_users(email, password_hash, full_name, is_active)
                VALUES (?, ?, ?, TRUE)
                ON CONFLICT DO NOTHING
                """, email.trim().toLowerCase(), encoder.encode(password), fullName);
            jdbc.update("""
                INSERT INTO app_user_roles(user_id, role)
                SELECT id, 'Administrator' FROM app_users WHERE LOWER(email)=LOWER(?)
                ON CONFLICT DO NOTHING
                """, email.trim());
        };
    }
}