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
    public record DispenseItemRequest(
        @NotNull UUID medicineId,
        @NotNull @DecimalMin("0.001") BigDecimal quantity
    ) {}

    public record DispenseRequest(
        @NotNull UUID patientId,
        @NotNull @jakarta.validation.constraints.NotEmpty List<@Valid DispenseItemRequest> items
    ) {}

    private record StockBatch(UUID id, String batchNumber, BigDecimal available, BigDecimal sellingRate) {}
    private record DispenseLine(UUID medicineId, UUID batchId, BigDecimal quantity,
                                BigDecimal unitRate, BigDecimal gstRate,
                                BigDecimal taxAmount, BigDecimal lineTotal) {}

    @GetMapping("/dispenses")
    public List<Map<String,Object>> recentDispenses(
        @RequestParam(defaultValue="20") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        return jdbc.queryForList("""
            SELECT d.invoice_number AS id, d.dispensed_at AS date,
                   TRIM(CONCAT_WS(' ',p.first_name,p.middle_name,p.last_name)) AS patient,
                   p.mrn, COUNT(di.id) AS items, d.total_amount AS total
            FROM pharmacy_dispenses d
            JOIN patients p ON p.id=d.patient_id
            LEFT JOIN pharmacy_dispense_items di ON di.dispense_id=d.id
            GROUP BY d.id, d.invoice_number, d.dispensed_at,
                     p.first_name, p.middle_name, p.last_name, p.mrn, d.total_amount
            ORDER BY d.dispensed_at DESC
            LIMIT ?
            """, safeLimit);
    }

    @PostMapping("/dispenses")
    @Transactional
    public Map<String,Object> dispense(@Valid @RequestBody DispenseRequest request) {
        Integer patientCount = jdbc.queryForObject(
            "SELECT COUNT(*) FROM patients WHERE id=?", Integer.class, request.patientId());
        if (patientCount == null || patientCount == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Selected patient was not found.");
        }

        List<DispenseLine> lines = new java.util.ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;

        for (DispenseItemRequest item : request.items()) {
            BigDecimal gstRate;
            try {
                gstRate = jdbc.queryForObject(
                    "SELECT gst_rate FROM pharmacy_medicines WHERE id=? AND is_active=TRUE",
                    BigDecimal.class, item.medicineId());
            } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "A selected medicine was not found or is inactive.");
            }

            List<StockBatch> batches = jdbc.query("""
                SELECT id, batch_number, quantity_available, selling_rate
                FROM pharmacy_stock_batches
                WHERE medicine_id=? AND expiry_date>CURRENT_DATE AND quantity_available>0
                ORDER BY expiry_date, created_at, batch_number
                FOR UPDATE
                """, (rs, rowNum) -> new StockBatch(
                    rs.getObject("id", UUID.class), rs.getString("batch_number"),
                    rs.getBigDecimal("quantity_available"), rs.getBigDecimal("selling_rate")),
                item.medicineId());

            BigDecimal remaining = item.quantity();
            BigDecimal requestedQty = item.quantity();
            for (StockBatch batch : batches) {
                if (remaining.signum() <= 0) break;
                BigDecimal allocated = remaining.min(batch.available());
                BigDecimal lineBase = batch.sellingRate().multiply(allocated).setScale(2, java.math.RoundingMode.HALF_UP);
                BigDecimal lineTax = lineBase.multiply(gstRate).divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
                BigDecimal lineTotal = lineBase.add(lineTax);
                lines.add(new DispenseLine(item.medicineId(), batch.id(), allocated,
                    batch.sellingRate(), gstRate, lineTax, lineTotal));
                subtotal = subtotal.add(lineBase);
                taxTotal = taxTotal.add(lineTax);
                remaining = remaining.subtract(allocated);
            }
            if (remaining.signum() > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Insufficient unexpired stock for the selected medicine. Requested: " + requestedQty);
            }
        }

        UUID dispenseId = UUID.randomUUID();
        Long sequence = jdbc.queryForObject("SELECT nextval('pharmacy_invoice_seq')", Long.class);
        String invoiceNumber = "PHARM-" + String.format("%06d", sequence);
        BigDecimal total = subtotal.add(taxTotal);
        jdbc.update("""
            INSERT INTO pharmacy_dispenses(id,invoice_number,patient_id,subtotal,tax_amount,total_amount,status)
            VALUES (?,?,?,?,?,?,'DISPENSED')
            """, dispenseId, invoiceNumber, request.patientId(), subtotal, taxTotal, total);

        for (DispenseLine line : lines) {
            jdbc.update("""
                INSERT INTO pharmacy_dispense_items(
                    dispense_id,medicine_id,batch_id,quantity,unit_rate,gst_rate,tax_amount,line_total)
                VALUES (?,?,?,?,?,?,?,?)
                """, dispenseId, line.medicineId(), line.batchId(), line.quantity(),
                line.unitRate(), line.gstRate(), line.taxAmount(), line.lineTotal());
            jdbc.update("""
                UPDATE pharmacy_stock_batches
                SET quantity_available=quantity_available-?
                WHERE id=? AND quantity_available>=?
                """, line.quantity(), line.batchId(), line.quantity());
            jdbc.update("""
                INSERT INTO pharmacy_stock_transactions(batch_id,transaction_type,quantity_change,reference_id,remarks)
                VALUES (?,'DISPENSE',?,?,?)
                """, line.batchId(), line.quantity().negate(), dispenseId,
                "Dispensed under invoice " + invoiceNumber);
        }

        Map<String,Object> patient = jdbc.queryForMap("""
            SELECT TRIM(CONCAT_WS(' ',first_name,middle_name,last_name)) AS name,
                   mrn, mobile FROM patients WHERE id=?
            """, request.patientId());
        List<Map<String,Object>> items = jdbc.queryForList("""
            SELECT m.name, m.strength, b.batch_number AS batch,
                   di.quantity AS qty, di.unit_rate AS price, di.line_total AS amount
            FROM pharmacy_dispense_items di
            JOIN pharmacy_medicines m ON m.id=di.medicine_id
            JOIN pharmacy_stock_batches b ON b.id=di.batch_id
            WHERE di.dispense_id=?
            ORDER BY m.name, b.expiry_date, b.batch_number
            """, dispenseId);

        return Map.of(
            "id", dispenseId,
            "invoiceNumber", invoiceNumber,
            "dispensedAt", jdbc.queryForObject("SELECT dispensed_at FROM pharmacy_dispenses WHERE id=?",
                java.time.OffsetDateTime.class, dispenseId),
            "patient", patient,
            "items", items,
            "subtotal", subtotal,
            "taxAmount", taxTotal,
            "totalAmount", total,
            "status", "DISPENSED"
        );
    }

}
