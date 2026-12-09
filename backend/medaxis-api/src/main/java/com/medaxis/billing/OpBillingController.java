package com.medaxis.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/op-billing")
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
@PreAuthorize("hasAnyRole('ADMINISTRATOR','RECEPTIONIST')")
public class OpBillingController {
    private final JdbcTemplate jdbc;

    public OpBillingController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record InvoiceItemRequest(
        @NotBlank String description,
        @NotNull @DecimalMin("0.01") BigDecimal quantity,
        @NotNull @DecimalMin("0.00") BigDecimal unitPrice
    ) {}

    public record InvoiceRequest(
        @NotNull UUID patientId,
        String payorName,
        String remarks,
        String discountType,
        @NotNull @DecimalMin("0.00") BigDecimal discountValue,
        String discountReason,
        String authorizedBy,
        @NotEmpty List<@Valid InvoiceItemRequest> items
    ) {}

    public record PaymentRequest(
        @NotBlank String paymentMode,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        String referenceNumber
    ) {}

    @GetMapping("/invoices")
    public List<Map<String,Object>> list(@RequestParam(required=false) UUID patientId) {
        String sql = """
            SELECT i.*, p.mrn, p.first_name, p.middle_name, p.last_name, p.mobile
            FROM op_invoices i JOIN patients p ON p.id=i.patient_id
            WHERE (?::uuid IS NULL OR i.patient_id=?::uuid)
            ORDER BY i.invoice_date DESC LIMIT 300
            """;
        return jdbc.queryForList(sql, patientId, patientId);
    }

    @GetMapping("/invoices/{id}")
    public Map<String,Object> get(@PathVariable UUID id) {
        Map<String,Object> invoice = jdbc.queryForMap("""
            SELECT i.*, p.mrn, p.first_name, p.middle_name, p.last_name, p.mobile
            FROM op_invoices i JOIN patients p ON p.id=i.patient_id WHERE i.id=?
            """, id);
        invoice.put("items", jdbc.queryForList("SELECT * FROM op_invoice_items WHERE invoice_id=? ORDER BY description", id));
        invoice.put("payments", jdbc.queryForList("SELECT * FROM op_invoice_payments WHERE invoice_id=? ORDER BY received_at", id));
        return invoice;
    }

    @PostMapping("/invoices")
    @Transactional
    public Map<String,Object> create(@Valid @RequestBody InvoiceRequest request) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM patients WHERE id=?", Integer.class, request.patientId()) == 0) {
            throw new IllegalArgumentException("Selected patient was not found.");
        }
        if (request.items().size() > 100) throw new IllegalArgumentException("An invoice can contain at most 100 line items.");
        String discountType = request.discountType() == null ? "PERCENT" : request.discountType().toUpperCase();
        if (!List.of("PERCENT","AMOUNT").contains(discountType)) throw new IllegalArgumentException("Discount must be PERCENT or AMOUNT.");
        BigDecimal gross = request.items().stream()
            .map(i -> i.quantity().multiply(i.unitPrice()).setScale(2, RoundingMode.HALF_UP))
            .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal discountValue = request.discountValue().setScale(2, RoundingMode.HALF_UP);
        if ("PERCENT".equals(discountType) && discountValue.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("Percentage discount cannot exceed 100.");
        }
        BigDecimal discount = "PERCENT".equals(discountType)
            ? gross.multiply(discountValue).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
            : discountValue;
        if (discount.compareTo(gross) > 0) throw new IllegalArgumentException("Discount cannot exceed invoice gross amount.");
        BigDecimal net = gross.subtract(discount).setScale(2, RoundingMode.HALF_UP);
        Long sequence = jdbc.queryForObject("SELECT nextval('op_invoice_number_seq')", Long.class);
        String invoiceNumber = "OPI-" + LocalDate.now().toString().replace("-","") + "-" + String.format("%06d", sequence);
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO op_invoices(id,invoice_number,patient_id,payor_name,remarks,discount_type,discount_value,
              discount_reason,authorized_by,gross_amount,discount_amount,net_amount,created_by)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
            """, id, invoiceNumber, request.patientId(), request.payorName(), request.remarks(), discountType,
            discountValue, request.discountReason(), request.authorizedBy(), gross, discount, net,
            SecurityContextHolder.getContext().getAuthentication().getName());
        for (InvoiceItemRequest item : request.items()) {
            BigDecimal line = item.quantity().multiply(item.unitPrice()).setScale(2, RoundingMode.HALF_UP);
            jdbc.update("INSERT INTO op_invoice_items(invoice_id,description,quantity,unit_price,line_amount) VALUES (?,?,?,?,?)",
                id, item.description().trim(), item.quantity(), item.unitPrice(), line);
        }
        return get(id);
    }

    @PostMapping("/invoices/{id}/approve")
    @Transactional
    public Map<String,Object> approve(@PathVariable UUID id) {
        int changed = jdbc.update("UPDATE op_invoices SET status='Approved', approved_at=CURRENT_TIMESTAMP WHERE id=? AND status='Draft'", id);
        if (changed == 0) throw new IllegalArgumentException("Only a draft invoice can be approved.");
        return get(id);
    }

    @PostMapping("/invoices/{id}/payments")
    @Transactional
    public Map<String,Object> addPayment(@PathVariable UUID id, @Valid @RequestBody PaymentRequest request) {
        Map<String,Object> invoice = jdbc.queryForMap("SELECT status,net_amount,collected_amount FROM op_invoices WHERE id=?", id);
        if (!"Approved".equals(invoice.get("status"))) throw new IllegalArgumentException("Approve the invoice before recording payment.");
        BigDecimal balance = ((BigDecimal) invoice.get("net_amount")).subtract((BigDecimal) invoice.get("collected_amount"));
        if (request.amount().compareTo(balance) > 0) throw new IllegalArgumentException("Payment cannot exceed the outstanding invoice balance.");
        jdbc.update("INSERT INTO op_invoice_payments(invoice_id,payment_mode,amount,reference_number,received_by) VALUES (?,?,?,?,?)",
            id, request.paymentMode(), request.amount(), request.referenceNumber(), SecurityContextHolder.getContext().getAuthentication().getName());
        jdbc.update("UPDATE op_invoices SET collected_amount=collected_amount+? WHERE id=?", request.amount(), id);
        return get(id);
    }
}
