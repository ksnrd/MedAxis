package com.medaxis.pharmacy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/pharmacy")
@CrossOrigin(origins = {
    "https://ksnrd.github.io",
    "http://localhost:5500",
    "http://127.0.0.1:5500"
})
public class PharmacyMasterController {
    private final JdbcTemplate jdbc;

    public PharmacyMasterController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record CategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description
    ) {}

    public record MedicineRequest(
        @NotBlank @Size(max = 40) String medicineCode,
        @NotBlank @Size(max = 180) String name,
        @Size(max = 180) String genericName,
        @Size(max = 180) String brandName,
        @Size(max = 80) String strength,
        @Size(max = 60) String dosageForm,
        UUID categoryId,
        UUID manufacturerId,
        UUID unitId,
        @Size(max = 80) String barcode,
        @Size(max = 20) String hsnCode,
        @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal gstRate,
        @NotNull @DecimalMin("0.000") BigDecimal reorderLevel
    ) {}

    @GetMapping("/units")
    public List<Map<String, Object>> listUnits() {
        return jdbc.queryForList("""
            SELECT id, name, abbreviation
            FROM pharmacy_units
            WHERE is_active = TRUE
            ORDER BY LOWER(name)
            """);
    }

    @GetMapping("/manufacturers")
    public List<Map<String, Object>> listManufacturers(
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return jdbc.queryForList("""
            SELECT id, name, contact_person AS "contactPerson", phone, email,
                   is_active AS active, created_at AS "createdAt", updated_at AS "updatedAt"
            FROM pharmacy_manufacturers
            WHERE (? = TRUE OR is_active = TRUE)
            ORDER BY LOWER(name)
            """, includeInactive);
    }

    @GetMapping("/categories")
    public List<Map<String, Object>> listCategories(
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return jdbc.queryForList("""
            SELECT id, name, description, is_active AS "active",
                   created_at AS "createdAt", updated_at AS "updatedAt"
            FROM pharmacy_categories
            WHERE (? = TRUE OR is_active = TRUE)
            ORDER BY LOWER(name)
            """, includeInactive);
    }

    @PostMapping("/categories")
    @Transactional
    public Map<String, Object> createCategory(@Valid @RequestBody CategoryRequest request) {
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO pharmacy_categories(id, name, description)
                VALUES (?, ?, ?)
                """, id, request.name().trim(), clean(request.description()));
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "A pharmacy category with this name already exists.");
        }
        return category(id);
    }

    @PutMapping("/categories/{id}")
    @Transactional
    public Map<String, Object> updateCategory(@PathVariable UUID id,
                                               @Valid @RequestBody CategoryRequest request) {
        try {
            int updated = jdbc.update("""
                UPDATE pharmacy_categories
                SET name = ?, description = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, request.name().trim(), clean(request.description()), id);
            if (updated == 0) throw notFound("Pharmacy category not found.");
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "A pharmacy category with this name already exists.");
        }
        return category(id);
    }

    @PatchMapping("/categories/{id}/status")
    @Transactional
    public Map<String, Object> setCategoryStatus(@PathVariable UUID id,
                                                  @RequestParam boolean active) {
        int updated = jdbc.update("""
            UPDATE pharmacy_categories SET is_active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """, active, id);
        if (updated == 0) throw notFound("Pharmacy category not found.");
        return category(id);
    }

    @GetMapping("/medicines")
    public List<Map<String, Object>> listMedicines(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        String term = search == null ? "" : search.trim().toLowerCase();
        return jdbc.queryForList("""
            SELECT m.id, m.medicine_code AS "medicineCode", m.name,
                   m.generic_name AS "genericName", m.brand_name AS "brandName",
                   m.strength, m.dosage_form AS "dosageForm",
                   m.category_id AS "categoryId", c.name AS "categoryName",
                   m.manufacturer_id AS "manufacturerId", mf.name AS "manufacturerName",
                   m.unit_id AS "unitId", u.name AS "unitName", u.abbreviation AS "unitAbbreviation",
                   m.barcode, m.hsn_code AS "hsnCode", m.gst_rate AS "gstRate",
                   m.reorder_level AS "reorderLevel", m.is_active AS "active",
                   m.created_at AS "createdAt", m.updated_at AS "updatedAt"
            FROM pharmacy_medicines m
            LEFT JOIN pharmacy_categories c ON c.id = m.category_id
            LEFT JOIN pharmacy_manufacturers mf ON mf.id = m.manufacturer_id
            LEFT JOIN pharmacy_units u ON u.id = m.unit_id
            WHERE (? = TRUE OR m.is_active = TRUE)
              AND (? = '' OR LOWER(m.name) LIKE ?
                   OR LOWER(COALESCE(m.generic_name, '')) LIKE ?
                   OR LOWER(m.medicine_code) LIKE ?
                   OR COALESCE(m.barcode, '') LIKE ?)
            ORDER BY LOWER(m.name)
            """, includeInactive, term, "%" + term + "%", "%" + term + "%",
                 "%" + term + "%", "%" + term + "%");
    }

    @PostMapping("/medicines")
    @Transactional
    public Map<String, Object> createMedicine(@Valid @RequestBody MedicineRequest request) {
        validateReferences(request);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO pharmacy_medicines(
                    id, medicine_code, name, generic_name, brand_name, strength, dosage_form,
                    category_id, manufacturer_id, unit_id, barcode, hsn_code, gst_rate, reorder_level
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, request.medicineCode().trim(), request.name().trim(),
                clean(request.genericName()), clean(request.brandName()), clean(request.strength()),
                clean(request.dosageForm()), request.categoryId(), request.manufacturerId(),
                request.unitId(), clean(request.barcode()), clean(request.hsnCode()),
                request.gstRate(), request.reorderLevel());
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Medicine code or barcode already exists.");
        }
        return medicine(id);
    }

    @PutMapping("/medicines/{id}")
    @Transactional
    public Map<String, Object> updateMedicine(@PathVariable UUID id,
                                               @Valid @RequestBody MedicineRequest request) {
        validateReferences(request);
        try {
            int updated = jdbc.update("""
                UPDATE pharmacy_medicines SET
                    medicine_code = ?, name = ?, generic_name = ?, brand_name = ?,
                    strength = ?, dosage_form = ?, category_id = ?, manufacturer_id = ?,
                    unit_id = ?, barcode = ?, hsn_code = ?, gst_rate = ?, reorder_level = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """,
                request.medicineCode().trim(), request.name().trim(),
                clean(request.genericName()), clean(request.brandName()), clean(request.strength()),
                clean(request.dosageForm()), request.categoryId(), request.manufacturerId(),
                request.unitId(), clean(request.barcode()), clean(request.hsnCode()),
                request.gstRate(), request.reorderLevel(), id);
            if (updated == 0) throw notFound("Medicine not found.");
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Medicine code or barcode already exists.");
        }
        return medicine(id);
    }

    @PatchMapping("/medicines/{id}/status")
    @Transactional
    public Map<String, Object> setMedicineStatus(@PathVariable UUID id,
                                                  @RequestParam boolean active) {
        int updated = jdbc.update("""
            UPDATE pharmacy_medicines SET is_active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """, active, id);
        if (updated == 0) throw notFound("Medicine not found.");
        return medicine(id);
    }

    private void validateReferences(MedicineRequest request) {
        if (request.categoryId() != null) requireActive("pharmacy_categories", request.categoryId(), "Medicine category");
        if (request.manufacturerId() != null) requireActive("pharmacy_manufacturers", request.manufacturerId(), "Manufacturer");
        if (request.unitId() != null) requireActive("pharmacy_units", request.unitId(), "Medicine unit");
    }

    private void requireActive(String table, UUID id, String label) {
        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM " + table + " WHERE id = ? AND is_active = TRUE",
            Integer.class, id);
        if (count == null || count == 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " is not active or does not exist.");
    }

    private Map<String, Object> category(UUID id) {
        return jdbc.queryForMap("""
            SELECT id, name, description, is_active AS "active",
                   created_at AS "createdAt", updated_at AS "updatedAt"
            FROM pharmacy_categories WHERE id = ?
            """, id);
    }

    private Map<String, Object> medicine(UUID id) {
        return jdbc.queryForMap("""
            SELECT m.id, m.medicine_code AS "medicineCode", m.name,
                   m.generic_name AS "genericName", m.brand_name AS "brandName",
                   m.strength, m.dosage_form AS "dosageForm",
                   m.category_id AS "categoryId", c.name AS "categoryName",
                   m.manufacturer_id AS "manufacturerId", mf.name AS "manufacturerName",
                   m.unit_id AS "unitId", u.name AS "unitName", u.abbreviation AS "unitAbbreviation",
                   m.barcode, m.hsn_code AS "hsnCode", m.gst_rate AS "gstRate",
                   m.reorder_level AS "reorderLevel", m.is_active AS "active",
                   m.created_at AS "createdAt", m.updated_at AS "updatedAt"
            FROM pharmacy_medicines m
            LEFT JOIN pharmacy_categories c ON c.id = m.category_id
            LEFT JOIN pharmacy_manufacturers mf ON mf.id = m.manufacturer_id
            LEFT JOIN pharmacy_units u ON u.id = m.unit_id
            WHERE m.id = ?
            """, id);
    }

    private String clean(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
