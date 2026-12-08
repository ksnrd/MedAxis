package com.medaxis.auth.security;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
public class MedAxisUserDetailsService implements UserDetailsService {
    private final JdbcTemplate jdbc;
    public MedAxisUserDetailsService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        List<UserDetails> users = jdbc.query("""
            SELECT u.id, u.email, u.password_hash, u.is_active,
                   COALESCE(array_agg(r.role) FILTER (WHERE r.role IS NOT NULL), ARRAY[]::varchar[]) AS roles
            FROM app_users u LEFT JOIN app_user_roles r ON r.user_id = u.id
            WHERE LOWER(u.email) = LOWER(?) GROUP BY u.id
            """, (rs, row) -> {
                String[] roles = (String[]) rs.getArray("roles").getArray();
                List<SimpleGrantedAuthority> authorities = java.util.Arrays.stream(roles)
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()))
                    .toList();
                return User.withUsername(rs.getString("email"))
                    .password(rs.getString("password_hash"))
                    .disabled(!rs.getBoolean("is_active"))
                    .authorities(authorities).build();
            }, email);
        return users.stream().findFirst()
            .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password"));
    }

    public UUID findUserId(String email) {
        return jdbc.queryForObject("SELECT id FROM app_users WHERE LOWER(email)=LOWER(?)", UUID.class, email);
    }
}