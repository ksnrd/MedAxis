package com.medaxis.common.health;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {
    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public Map<String, Object> applicationHealth() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("application", "MedAxis API");
        response.put("status", "UP");
        response.put("timestamp", Instant.now());
        return response;
    }

    @GetMapping("/db")
    public ResponseEntity<Map<String, Object>> databaseHealth() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("application", "MedAxis API");
        response.put("database", "PostgreSQL");
        response.put("timestamp", Instant.now());
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            response.put("status", result != null && result == 1 ? "UP" : "DOWN");
            response.put("connectionTest", result);
            return ResponseEntity.ok(response);
        } catch (Exception exception) {
            response.put("status", "DOWN");
            response.put("message", "Database connection failed. Check backend logs and database configuration.");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
        }
    }
}
