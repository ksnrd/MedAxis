package com.medaxis.pharmacy;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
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
public class PharmacyPartnerController {
    private final JdbcTemplate jdbc;

    public PharmacyPartnerController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ManufacturerRequest(
        @NotBlank @Size(max = 160) String name,
        @Size(max = 120) String contactPerson,
        @Size(max = 30) String phone,
        @Email @Size(max = 160) String email
    ) {}

    public record SupplierRequest(
        @NotBlank @Size(max = 40) String supplierCode,
        @NotBlank @Size(max = 180) String name,
        @Size(max = 120) String contactPerson,
        @Size(max = 30) String phone,
        @Size(max = 30) String alternatePhone,
        @Email @Size(max = 160) String email,
        @Pattern(regexp = "^$|^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][A-Za-z0-9]Z[A-Za-z0-9]$", message = "Enter a valid 15-character GSTIN")
        String gstin,
        @Pattern(regexp = "^$|^[A-Za-z]{5}[0-9]{4}[A-Za-z]$", message = "Enter a valid PAN")
        String panNumber,
        @Size(max = 200) String addressLine1,
        @Size(max = 200) String addressLine2,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 12) String postalCode,
        @Size(max = 80) String country,
        @Min(0) Integer creditDays,
        @Size(max = 1000) String notes
    ) {}

    @PostMapping("/manufacturers")
    @Transactional
    public Map<String, Object> createManufacturer(@Valid @RequestBody ManufacturerRequest request) {
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO pharmacy_manufacturers(id, name, contact_person, phone, email)
                VALUES (?, ?, ?, ?, ?)
                """, id, request.name().trim(), clean(request.contactPerson()),
                clean(request.phone()), clean(request.email()));
        } catch (DuplicateKeyException ex) {
            throw conflict("A manufacturer with this name already exists.");
        }
        return manufacturer(id);
    }

    @PutMapping("/manufacturers/{id}")
    @Transactional
    public Map<String, Object> updateManufacturer(@PathVariable UUID id,
            @Valid @RequestBody ManufacturerRequest request) {
        try {
            int count = jdbc.update("""
                UPDATE pharmacy_manufacturers
                SET name = ?, contact_person = ?, phone = ?, email = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, request.name().trim(), clean(request.contactPerson()),
                clean(request.phone()), clean(request.email()), id);
            if (count == 0) throw notFound("Manufacturer not found.");
        } catch (DuplicateKeyException ex) {
            throw conflict("A manufacturer with this name already exists.");
        }
        return manufacturer(id);
    }

    @PatchMapping("/manufacturers/{id}/status")
    @Transactional
    public Map<String, Object> setManufacturerStatus(@PathVariable UUID id,
            @RequestParam boolean active) {
        int count = jdbc.update("""
            UPDATE pharmacy_manufacturers SET is_active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """, active, id);
        if (count == 0) throw notFound("Manufacturer not found.");
        return manufacturer(id);
    }

    @GetMapping("/suppliers")
    public List<Map<String, Object>> listSuppliers(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        String term = search == null ? "" : search.trim().toLowerCase();
        return jdbc.queryForList("""
            SELECT id, supplier_code AS "supplierCode", name, contact_person AS "contactPerson",
                   phone, alternate_phone AS "alternatePhone", email, gstin,
                   pan_number AS "panNumber", address_line1 AS "addressLine1",
                   address_line2 AS "addressLine2", city, state, postal_code AS "postalCode",
                   country, credit_days AS "creditDays", notes, is_active AS active,
                   created_at AS "createdAt", updated_at AS "updatedAt"
            FROM pharmacy_suppliers
            WHERE (? = TRUE OR is_active = TRUE)
              AND (? = '' OR LOWER(name) LIKE ? OR LOWER(supplier_code) LIKE ?
                   OR COALESCE(phone, '') LIKE ? OR COALESCE(gstin, '') LIKE ?)
            ORDER BY LOWER(name)
            """, includeInactive, term, "%" + term + "%", "%" + term + "%",
                 "%" + term + "%", "%" + term + "%");
    }

    @PostMapping("/suppliers")
    @Transactional
    public Map<String, Object> createSupplier(@Valid @RequestBody SupplierRequest request) {
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO pharmacy_suppliers(
                    id, supplier_code, name, contact_person, phone, alternate_phone, email,
                    gstin, pan_number, address_line1, address_line2, city, state,
                    postal_code, country, credit_days, notes
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, request.supplierCode().trim(), request.name().trim(),
                clean(request.contactPerson()), clean(request.phone()), clean(request.alternatePhone()),
                clean(request.email()), upper(request.gstin()), upper(request.panNumber()),
                clean(request.addressLine1()), clean(request.addressLine2()), clean(request.city()),
                clean(request.state()), clean(request.postalCode()),
                request.country() == null || request.country().isBlank() ? "India" : request.country().trim(),
                request.creditDays() == null ? 0 : request.creditDays(), clean(request.notes()));
        } catch (DuplicateKeyException ex) {
            throw conflict("Supplier code or GSTIN already exists.");
        }
        return supplier(id);
    }

    @PutMapping("/suppliers/{id}")
    @Transactional
    public Map<String, Object> updateSupplier(@PathVariable UUID id,
            @Valid @RequestBody SupplierRequest request) {
        try {
            int count = jdbc.update("""
                UPDATE pharmacy_suppliers SET
                    supplier_code = ?, name = ?, contact_person = ?, phone = ?, alternate_phone = ?,
                    email = ?, gstin = ?, pan_number = ?, address_line1 = ?, address_line2 = ?,
                    city = ?, state = ?, postal_code = ?, country = ?, credit_days = ?, notes = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, request.supplierCode().trim(), request.name().trim(),
                clean(request.contactPerson()), clean(request.phone()), clean(request.alternatePhone()),
                clean(request.email()), upper(request.gstin()), upper(request.panNumber()),
                clean(request.addressLine1()), clean(request.addressLine2()), clean(request.city()),
                clean(request.state()), clean(request.postalCode()),
                request.country() == null || request.country().isBlank() ? "India" : request.country().trim(),
                request.creditDays() == null ? 0 : request.creditDays(), clean(request.notes()), id);
            if (count == 0) throw notFound("Supplier not found.");
        } catch (DuplicateKeyException ex) {
            throw conflict("Supplier code or GSTIN already exists.");
        }
        return supplier(id);
    }

    @PatchMapping("/suppliers/{id}/status")
    @Transactional
    public Map<String, Object> setSupplierStatus(@PathVariable UUID id,
            @RequestParam boolean active) {
        int count = jdbc.update("""
            UPDATE pharmacy_suppliers SET is_active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """, active, id);
        if (count == 0) throw notFound("Supplier not found.");
        return supplier(id);
    }

    private Map<String, Object> manufacturer(UUID id) {
        return jdbc.queryForMap("""
            SELECT id, name, contact_person AS "contactPerson", phone, email,
                   is_active AS active, created_at AS "createdAt", updated_at AS "updatedAt"
            FROM pharmacy_manufacturers WHERE id = ?
            """, id);
    }

    private Map<String, Object> supplier(UUID id) {
        return jdbc.queryForMap("""
            SELECT id, supplier_code AS "supplierCode", name, contact_person AS "contactPerson",
                   phone, alternate_phone AS "alternatePhone", email, gstin,
                   pan_number AS "panNumber", address_line1 AS "addressLine1",
                   address_line2 AS "addressLine2", city, state, postal_code AS "postalCode",
                   country, credit_days AS "creditDays", notes, is_active AS active,
                   created_at AS "createdAt", updated_at AS "updatedAt"
            FROM pharmacy_suppliers WHERE id = ?
            """, id);
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String upper(String value) {
        String cleaned = clean(value);
        return cleaned == null ? null : cleaned.toUpperCase();
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
