package com.medaxis.pharmacy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/pharmacy/medications")
@PreAuthorize("hasAnyRole('ADMINISTRATOR','RECEPTIONIST')")
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
public class PharmacyMedicationController {
    private final JdbcTemplate jdbc;

    public PharmacyMedicationController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record MedicationRequest(
        @NotBlank @Size(max=180) String medicine,
        @NotBlank @Size(max=80) String strengthForm,
        @NotBlank @Size(max=80) String batch,
        @NotNull LocalDate expiry,
        @NotNull @DecimalMin("0.001") BigDecimal available,
        @NotNull @DecimalMin("0.00") BigDecimal unitPrice
    ) {}

    @GetMapping
    public List<Map<String,Object>> list() {
        return jdbc.queryForList("""
            SELECT m.id, m.medicine_code AS "medicineCode", m.name AS medicine,
                   m.strength AS "strengthForm", b.batch_number AS batch,
                   b.expiry_date AS expiry, b.quantity_available AS available,
                   b.selling_rate AS "unitPrice", m.is_active AS active
            FROM pharmacy_medicines m
            JOIN pharmacy_stock_batches b ON b.medicine_id=m.id
            WHERE m.is_active=TRUE
            ORDER BY LOWER(m.name), b.expiry_date, b.batch_number
            """);
    }

    @PostMapping
    @Transactional
    public Map<String,Object> create(@Valid @RequestBody MedicationRequest request) {
        if (!request.expiry().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date must be in the future.");
        }
        UUID medicineId = UUID.randomUUID();
        String code = "MED-" + jdbc.queryForObject("SELECT nextval('pharmacy_medicine_code_seq')", Long.class);
        jdbc.update("""
            INSERT INTO pharmacy_medicines(id,medicine_code,name,strength,is_active)
            VALUES (?,?,?,?,TRUE)
            """, medicineId, code, request.medicine().trim(), request.strengthForm().trim());
        UUID batchId = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO pharmacy_stock_batches(id,medicine_id,batch_number,expiry_date,
                quantity_available,purchase_rate,selling_rate)
            VALUES (?,?,?,?,?,?,?)
            """, batchId, medicineId, request.batch().trim(), request.expiry(),
            request.available(), BigDecimal.ZERO, request.unitPrice());
        jdbc.update("""
            INSERT INTO pharmacy_stock_transactions(batch_id,transaction_type,quantity_change,reference_id,remarks)
            VALUES (?,'OPENING_STOCK',?,?,'Opening stock entered from Medication Master')
            """, batchId, request.available(), medicineId);
        return jdbc.queryForMap("""
            SELECT m.id, m.medicine_code AS "medicineCode", m.name AS medicine,
                   m.strength AS "strengthForm", b.batch_number AS batch,
                   b.expiry_date AS expiry, b.quantity_available AS available,
                   b.selling_rate AS "unitPrice", m.is_active AS active
            FROM pharmacy_medicines m JOIN pharmacy_stock_batches b ON b.medicine_id=m.id
            WHERE m.id=? AND b.id=?
            """, medicineId, batchId);
    }
}
