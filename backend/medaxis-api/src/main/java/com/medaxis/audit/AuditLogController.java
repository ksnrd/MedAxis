package com.medaxis.audit;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private static final Set<String> EVENT_TYPES = Set.of("LOGIN", "LOGOUT", "PAGE_VIEW", "ACTION");
    private final JdbcTemplate jdbcTemplate;

    public AuditLogController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody Map<String, Object> request) {
        String eventType = value(request, "eventType");
        if (!EVENT_TYPES.contains(eventType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported audit event type");
        }

        String sql = """
            INSERT INTO audit_logs
              (user_id, user_email, session_id, event_type, module, action, details,
               ip_address, user_agent)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING id, created_at
            """;

        return jdbcTemplate.queryForMap(sql,
            value(request, "userId"),
            value(request, "userEmail"),
            value(request, "sessionId"),
            eventType,
            value(request, "module"),
            value(request, "action"),
            value(request, "details"),
            value(request, "ipAddress"),
            value(request, "userAgent"));
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) String eventType) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        if (eventType != null && !eventType.isBlank()) {
            if (!EVENT_TYPES.contains(eventType)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported audit event type");
            }
            return jdbcTemplate.queryForList("""
                SELECT id, user_id, user_email, session_id, event_type, module, action,
                       details, ip_address, user_agent, created_at
                FROM audit_logs
                WHERE event_type = ?
                ORDER BY created_at DESC
                LIMIT ?
                """, eventType, safeLimit);
        }
        return jdbcTemplate.queryForList("""
            SELECT id, user_id, user_email, session_id, event_type, module, action,
                   details, ip_address, user_agent, created_at
            FROM audit_logs
            ORDER BY created_at DESC
            LIMIT ?
            """, safeLimit);
    }

    private String value(Map<String, Object> request, String key) {
        Object value = request.get(key);
        if (value == null) return null;
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}
