package com.medaxis.op.controller;

import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/admin/masters")
@PreAuthorize("hasRole('ADMINISTRATOR')")
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
public class DepartmentEmployeeMasterController {
    private final JdbcTemplate jdbc;

    public DepartmentEmployeeMasterController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record DepartmentRequest(
        @NotBlank @Size(max = 20) String code,
        @NotBlank @Size(max = 120) String name
    ) {}

    public record EmployeeRequest(
        @NotBlank @Size(max = 20) String employeeCode,
        @NotBlank @Size(max = 150) String fullName,
        UUID departmentId,
        @Size(max = 120) String specialization
    ) {}

    @GetMapping("/departments")
    public List<Map<String, Object>> departments() {
        return jdbc.queryForList("""
            SELECT id, code, name, active
            FROM departments
            ORDER BY active DESC, LOWER(name)
            """);
    }

    @PostMapping("/departments")
    @Transactional
    public Map<String, Object> createDepartment(@Valid @RequestBody DepartmentRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        try {
            UUID id = UUID.randomUUID();
            jdbc.update("INSERT INTO departments(id, code, name, active) VALUES (?,?,?,TRUE)",
                id, code, name);
            return Map.of("id", id, "code", code, "name", name, "active", true);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "A department with this code or name already exists.");
        }
    }

    @PatchMapping("/departments/{id}/status")
    @Transactional
    public Map<String, Object> updateDepartmentStatus(@PathVariable UUID id,
                                                       @RequestBody Map<String, Boolean> body) {
        Boolean active = body.get("active");
        if (active == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "active is required.");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM departments WHERE id=?", Integer.class, id);
        if (exists == null || exists == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Department not found.");
        if (!active) {
            Integer linked = jdbc.queryForObject(
                "SELECT COUNT(*) FROM doctors WHERE department_id=? AND active=TRUE", Integer.class, id);
            if (linked != null && linked > 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Move or deactivate active doctors in this department before deactivating it.");
        }
        jdbc.update("UPDATE departments SET active=? WHERE id=?", active, id);
        return Map.of("id", id, "active", active);
    }

    @GetMapping("/employees")
    public List<Map<String, Object>> employees() {
        return jdbc.queryForList("""
            SELECT doc.id, doc.doctor_code AS "employeeCode", doc.name AS "fullName",
                   doc.department_id AS "departmentId", d.name AS department,
                   doc.specialization, doc.active
            FROM doctors doc JOIN departments d ON d.id=doc.department_id
            ORDER BY doc.active DESC, LOWER(doc.name)
            """);
    }

    @PostMapping("/employees")
    @Transactional
    public Map<String, Object> createEmployee(@Valid @RequestBody EmployeeRequest request) {
        if (request.departmentId() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a department.");
        Integer departmentExists = jdbc.queryForObject(
            "SELECT COUNT(*) FROM departments WHERE id=? AND active=TRUE", Integer.class, request.departmentId());
        if (departmentExists == null || departmentExists == 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select an active department.");
        String code = request.employeeCode().trim().toUpperCase(Locale.ROOT);
        String name = request.fullName().trim();
        String specialization = StringUtils.hasText(request.specialization())
            ? request.specialization().trim() : null;
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO doctors(id, doctor_code, name, department_id, specialization, active)
                VALUES (?,?,?,?,?,TRUE)
                """, id, code, name, request.departmentId(), specialization);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "An employee/doctor with this code already exists.");
        }
        return jdbc.queryForMap("""
            SELECT doc.id, doc.doctor_code AS "employeeCode", doc.name AS "fullName",
                   doc.department_id AS "departmentId", d.name AS department,
                   doc.specialization, doc.active
            FROM doctors doc JOIN departments d ON d.id=doc.department_id
            WHERE doc.id=?
            """, id);
    }

    @PatchMapping("/employees/{id}/status")
    @Transactional
    public Map<String, Object> updateEmployeeStatus(@PathVariable UUID id,
                                                     @RequestBody Map<String, Boolean> body) {
        Boolean active = body.get("active");
        if (active == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "active is required.");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM doctors WHERE id=?", Integer.class, id);
        if (exists == null || exists == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee not found.");
        if (!active) {
            Integer linked = jdbc.queryForObject("SELECT COUNT(*) FROM app_users WHERE doctor_id=? AND is_active=TRUE",
                Integer.class, id);
            if (linked != null && linked > 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This doctor is linked to an active staff login. Deactivate or unlink that staff account first.");
        }
        jdbc.update("UPDATE doctors SET active=? WHERE id=?", active, id);
        return Map.of("id", id, "active", active);
    }
}
