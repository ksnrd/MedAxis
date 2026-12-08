package com.medaxis.pharmacy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/pharmacy")
@CrossOrigin(origins = {
    "https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"
})
public class PharmacyDispensingController {
    private final JdbcTemplate jdbc;

    public PharmacyDispensingController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record DispenseLine(@NotNull UUID medicineId,
        @NotNull @DecimalMin("0.001") BigDecimal quantity) {}
    public record DispenseRequest(@NotNull UUID patientId,
        @NotEmpty List<@Valid DispenseLine> items) {}

    @GetMapping("/stock")
    public List<Map<String,Object>> stock(@RequestParam(required=false) String search) {
        String term=search==null?"":search.trim().toLowerCase();
        return jdbc.queryForList("""
            SELECT m.id AS "medicineId", m.medicine_code AS "medicineCode", m.name,
                   m.generic_name AS "genericName", m.strength, m.dosage_form AS "dosageForm",
                   m.gst_rate AS "gstRate", u.abbreviation AS unit,
                   SUM(b.quantity_available) AS "availableQuantity",
                   MIN(b.selling_rate) FILTER (WHERE b.quantity_available > 0 AND b.expiry_date >= CURRENT_DATE) AS "sellingRate",
                   MIN(b.expiry_date) FILTER (WHERE b.quantity_available > 0 AND b.expiry_date >= CURRENT_DATE) AS "nextExpiry"
            FROM pharmacy_medicines m
            LEFT JOIN pharmacy_units u ON u.id=m.unit_id
            LEFT JOIN pharmacy_stock_batches b ON b.medicine_id=m.id
                AND b.quantity_available > 0 AND b.expiry_date >= CURRENT_DATE
            WHERE m.is_active=TRUE AND (?='' OR LOWER(m.name) LIKE ? OR LOWER(m.medicine_code) LIKE ? OR LOWER(COALESCE(m.generic_name,'')) LIKE ?)
            GROUP BY m.id,u.abbreviation
            HAVING COALESCE(SUM(b.quantity_available),0)>0
            ORDER BY LOWER(m.name)
            """,term,"%"+term+"%","%"+term+"%","%"+term+"%");
    }

    @PostMapping("/dispenses")
    @Transactional
    public Map<String,Object> dispense(@Valid @RequestBody DispenseRequest request) {
        Integer patientCount=jdbc.queryForObject("SELECT COUNT(*) FROM patients WHERE id=?",Integer.class,request.patientId());
        if(patientCount==null||patientCount==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Patient not found.");

        UUID dispenseId=UUID.randomUUID();
        String invoice="PH-"+jdbc.queryForObject("SELECT nextval('pharmacy_invoice_seq')",Long.class);
        BigDecimal subtotal=BigDecimal.ZERO, tax=BigDecimal.ZERO;
        List<Map<String,Object>> resultLines=new ArrayList<>();

        for(DispenseLine line:request.items()) {
            BigDecimal remaining=line.quantity();
            Integer medicineCount=jdbc.queryForObject("SELECT COUNT(*) FROM pharmacy_medicines WHERE id=? AND is_active=TRUE",Integer.class,line.medicineId());
            if(medicineCount==null||medicineCount==0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"A selected medicine is inactive or unavailable.");

            List<Map<String,Object>> batches=jdbc.queryForList("""
                SELECT b.id,b.quantity_available,b.selling_rate,m.gst_rate,b.batch_number
                FROM pharmacy_stock_batches b
                JOIN pharmacy_medicines m ON m.id=b.medicine_id
                WHERE b.medicine_id=? AND b.quantity_available>0 AND b.expiry_date>=CURRENT_DATE
                ORDER BY b.expiry_date,b.created_at
                FOR UPDATE OF b
                """,line.medicineId());

            for(Map<String,Object> batch:batches) {
                if(remaining.signum()<=0) break;
                BigDecimal available=(BigDecimal)batch.get("quantity_available");
                BigDecimal take=available.min(remaining);
                BigDecimal rate=(BigDecimal)batch.get("selling_rate");
                BigDecimal gst=(BigDecimal)batch.get("gst_rate");
                BigDecimal lineSubtotal=rate.multiply(take).setScale(2,RoundingMode.HALF_UP);
                BigDecimal lineTax=lineSubtotal.multiply(gst).divide(new BigDecimal("100"),2,RoundingMode.HALF_UP);
                UUID batchId=(UUID)batch.get("id");
                jdbc.update("UPDATE pharmacy_stock_batches SET quantity_available=quantity_available-? WHERE id=?",take,batchId);
                jdbc.update("""
                    INSERT INTO pharmacy_dispense_items(id,dispense_id,medicine_id,batch_id,quantity,unit_rate,gst_rate,tax_amount,line_total)
                    VALUES (gen_random_uuid(),?,?,?,?,?,?,?,?)
                    """,dispenseId,line.medicineId(),batchId,take,rate,gst,lineTax,lineSubtotal.add(lineTax));
                jdbc.update("""
                    INSERT INTO pharmacy_stock_transactions(batch_id,transaction_type,quantity_change,reference_id,remarks)
                    VALUES (?,'DISPENSE',?,?,?)
                    """,batchId,take.negate(),dispenseId,"Patient dispense "+invoice);
                subtotal=subtotal.add(lineSubtotal); tax=tax.add(lineTax); remaining=remaining.subtract(take);
                resultLines.add(Map.of("medicineId",line.medicineId(),"batchNumber",batch.get("batch_number"),"quantity",take,"unitRate",rate,"tax",lineTax,"lineTotal",lineSubtotal.add(lineTax)));
            }
            if(remaining.signum()>0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient non-expired stock for one or more selected medicines. No stock was dispensed.");
        }

        BigDecimal total=subtotal.add(tax);
        jdbc.update("""
            INSERT INTO pharmacy_dispenses(id,invoice_number,patient_id,subtotal,tax_amount,total_amount)
            VALUES (?,?,?,?,?,?)
            """,dispenseId,invoice,request.patientId(),subtotal,tax,total);
        return Map.of("id",dispenseId,"invoiceNumber",invoice,"patientId",request.patientId(),
            "subtotal",subtotal,"taxAmount",tax,"totalAmount",total,"items",resultLines,"status","DISPENSED");
    }
}
