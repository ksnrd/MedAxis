package com.medaxis.publicbooking.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.medaxis.publicbooking.dto.PublicBookingPaymentRequest;
import com.medaxis.publicbooking.dto.PublicBookingRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PublicBookingPaymentService {
    private static final String SERVICE_CODE = "CONS001";
    private static final String CURRENCY = "INR";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final RestClient http;
    private final PublicBookingService bookings;

    @Value("${medaxis.payment.sandpay.base-url:http://127.0.0.1:4010/v1}")
    private String gatewayBaseUrl;
    @Value("${medaxis.payment.sandpay.key-id:}")
    private String keyId;
    @Value("${medaxis.payment.sandpay.key-secret:}")
    private String keySecret;
    @Value("${medaxis.payment.sandpay.webhook-secret:}")
    private String webhookSecret;
    @Value("${medaxis.payment.slot-hold-minutes:12}")
    private int holdMinutes;

    public PublicBookingPaymentService(JdbcTemplate jdbc, ObjectMapper mapper,
            RestClient.Builder restClientBuilder, PublicBookingService bookings) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.http = restClientBuilder.build();
        this.bookings = bookings;
    }

    @Transactional
    public Map<String,Object> initiate(PublicBookingPaymentRequest input) {
        PublicBookingRequest booking = input.booking();
        bookings.requireBookingToken(booking.bookingToken());
        if (keyId.isBlank() || keySecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Online payment is not configured. Please choose Pay at Hospital.");
        }

        UUID otpId = findVerifiedOtp(booking.verificationToken());
        if (booking.appointmentDate().isBefore(java.time.LocalDate.now()) ||
                (booking.appointmentDate().equals(java.time.LocalDate.now()) && booking.appointmentTime().isBefore(java.time.LocalTime.now()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Appointment date and time cannot be in the past.");
        }
        validateAvailableSlot(booking);

        // Release timed-out holds before attempting to reserve this slot.
        jdbc.update("""
            UPDATE public_booking_slot_holds SET status='EXPIRED',updated_at=CURRENT_TIMESTAMP
            WHERE status='HELD' AND expires_at<=CURRENT_TIMESTAMP
            """);

        UUID holdId = UUID.randomUUID();
        ObjectNode payload = mapper.valueToTree(booking);
        // Never persist the bearer OTP verification token in the booking payload.
        payload.remove("verificationToken");
        try {
            jdbc.update("""
                INSERT INTO public_booking_slot_holds
                    (id,doctor_id,department_id,appointment_date,appointment_time,
                     verification_otp_id,booking_payload,status,expires_at)
                VALUES (?,?,?,?,?,?,?::jsonb,'HELD',CURRENT_TIMESTAMP + (? * INTERVAL '1 minute'))
                """, holdId, booking.doctorId(), booking.departmentId(), booking.appointmentDate(),
                booking.appointmentTime(), otpId, payload.toString(), holdMinutes);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "This appointment slot is being held by another patient. Please select another time.");
        }

        Map<String,Object> service = jdbc.queryForMap("""
            SELECT id,service_code,service_name,default_rate
            FROM service_master WHERE service_code=? AND active=TRUE
            """, SERVICE_CODE);
        BigDecimal amount = (BigDecimal) service.get("default_rate");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Consultation charges are not configured. Please contact the hospital.");
        }
        long paise;
        try { paise = amount.movePointRight(2).longValueExact(); }
        catch (ArithmeticException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "The consultation charge is invalid.");
        }

        UUID paymentId = UUID.randomUUID();
        String receipt = "MA" + paymentId.toString().replace("-", "").substring(0, 18);
        Map<?,?> order;
        try {
            order = http.post().uri(gatewayBaseUrl + "/orders")
                .body(Map.of("amount", paise, "currency", CURRENCY, "receipt", receipt,
                    "notes", Map.of("medaxis_payment_id", paymentId.toString(),
                                   "medaxis_slot_hold_id", holdId.toString())))
                .retrieve().body(Map.class);
        } catch (RuntimeException ex) {
            jdbc.update("UPDATE public_booking_slot_holds SET status='RELEASED',updated_at=CURRENT_TIMESTAMP WHERE id=?", holdId);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Unable to start online payment. Please try Pay at Hospital or retry later.");
        }
        if (order == null || order.get("id") == null) {
            jdbc.update("UPDATE public_booking_slot_holds SET status='RELEASED',updated_at=CURRENT_TIMESTAMP WHERE id=?", holdId);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"Payment gateway returned an invalid order.");
        }
        String orderId = String.valueOf(order.get("id"));
        BigDecimal zero = BigDecimal.ZERO;
        jdbc.update("""
            INSERT INTO public_booking_payments
                (id,slot_hold_id,gateway,gateway_order_id,service_id,service_code,service_name,
                 base_amount,gst_amount,payable_amount,currency,status)
            VALUES (?,?,'SANDPAY_RAZORPAY',?,?,?,?,?,? ,?,'INR','CREATED')
            """, paymentId, holdId, orderId, service.get("id"), service.get("service_code"),
            service.get("service_name"), amount, zero, amount);

        Map<String,Object> result = new LinkedHashMap<>();
        result.put("paymentId", paymentId);
        result.put("orderId", orderId);
        result.put("keyId", keyId);
        result.put("amount", paise);
        result.put("currency", CURRENCY);
        result.put("serviceName", service.get("service_name"));
        result.put("expiresInSeconds", holdMinutes * 60);
        result.put("gatewayCheckoutScript", "/v1/checkout.js");
        result.put("message", "Complete payment before the slot hold expires.");
        return result;
    }

    @Transactional
    public Map<String,Object> verify(String orderId, String paymentId, String signature) {
        Map<String,Object> row;
        try {
            row = jdbc.queryForMap("""
                SELECT p.id AS payment_record_id,p.status AS payment_status,p.payable_amount,
                       p.gateway_order_id,h.id AS hold_id,h.verification_otp_id,
                       h.booking_payload,h.status AS hold_status,(h.expires_at>CURRENT_TIMESTAMP) AS hold_valid
                FROM public_booking_payments p
                JOIN public_booking_slot_holds h ON h.id=p.slot_hold_id
                WHERE p.gateway_order_id=?
                FOR UPDATE OF p,h
                """, orderId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Payment order not found.");
        }

        if ("PAID".equals(row.get("payment_status")) && paymentId.equals(
                jdbc.queryForObject("SELECT gateway_payment_id FROM public_booking_payments WHERE id=?",
                    String.class,row.get("payment_record_id")))) {
            return paymentResult(row.get("payment_record_id"), true);
        }
        if (!"HELD".equals(row.get("hold_status")) || !Boolean.TRUE.equals(row.get("hold_valid"))) {
            throw new ResponseStatusException(HttpStatus.GONE,"The appointment slot hold has expired. Please start booking again.");
        }

        String expected = hmacHex(orderId + "|" + paymentId, keySecret);
        if (!constantTimeEquals(expected, signature)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Payment signature verification failed.");
        }

        Map<?,?> gatewayPayment;
        try {
            Map<?,?> payments = http.get().uri(gatewayBaseUrl + "/orders/" + orderId + "/payments")
                .retrieve().body(Map.class);
            Object items = payments == null ? null : payments.get("items");
            if (!(items instanceof java.util.List<?> list) || list.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,"Gateway has not confirmed a payment yet.");
            }
            gatewayPayment = list.stream().filter(item -> item instanceof Map<?,?> m
                    && paymentId.equals(String.valueOf(m.get("id"))))
                .map(item -> (Map<?,?>) item).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,"Payment is not associated with this order."));
        } catch (ResponseStatusException ex) { throw ex; }
        catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"Could not verify payment with the gateway.");
        }

        String gatewayStatus = String.valueOf(gatewayPayment.get("status"));
        boolean captured = Boolean.TRUE.equals(gatewayPayment.get("captured"));
        BigDecimal paidAmount = new BigDecimal(String.valueOf(gatewayPayment.get("amount")))
            .movePointLeft(2);
        if (!"captured".equalsIgnoreCase(gatewayStatus) || !captured ||
                paidAmount.compareTo((BigDecimal)row.get("payable_amount")) != 0 ||
                !orderId.equals(String.valueOf(gatewayPayment.get("order_id")))) {
            String pendingStatus = "failed".equalsIgnoreCase(gatewayStatus) ? "FAILED" : "PENDING";
            jdbc.update("UPDATE public_booking_payments SET status=?,gateway_payment_id=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",
                pendingStatus, paymentId, row.get("payment_record_id"));
            if ("FAILED".equals(pendingStatus)) {
                jdbc.update("UPDATE public_booking_slot_holds SET status='RELEASED',updated_at=CURRENT_TIMESTAMP WHERE id=?",
                    row.get("hold_id"));
            }
            Map<String,Object> pending = new LinkedHashMap<>();
            pending.put("paymentStatus", pendingStatus);
            pending.put("message", "The gateway has not confirmed a successful full payment. No appointment has been booked.");
            pending.put("paymentId", row.get("payment_record_id"));
            return pending;
        }

        try {
            // Release this hold inside the same transaction so AppointmentService's
            // global hold check does not block the payment that owns this slot.
            jdbc.update("""
                UPDATE public_booking_slot_holds SET status='CONSUMED',updated_at=CURRENT_TIMESTAMP
                WHERE id=?
                """, row.get("hold_id"));
            JsonNode node = mapper.readTree(String.valueOf(row.get("booking_payload")));
            PublicBookingRequest booking = mapper.treeToValue(node,PublicBookingRequest.class);
            Map<String,Object> appointment = bookings.bookAfterVerifiedPayment(
                booking,(UUID)row.get("verification_otp_id"));
            jdbc.update("""
                UPDATE public_booking_payments SET status='PAID',gateway_payment_id=?,
                    appointment_id=?,paid_at=CURRENT_TIMESTAMP,updated_at=CURRENT_TIMESTAMP WHERE id=?
                """, paymentId, appointment.get("id"), row.get("payment_record_id"));
            Map<String,Object> result = new LinkedHashMap<>();
            result.put("paymentStatus","PAID");
            result.put("appointment",appointment);
            result.put("amount",row.get("payable_amount"));
            result.put("currency",CURRENCY);
            return result;
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Payment was received, but appointment confirmation needs hospital assistance. Keep your payment reference.");
        }
    }

    @Transactional
    public Map<String,Object> receiveWebhook(String rawBody,String signature,String eventId) {
        if (webhookSecret.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Payment webhook is not configured.");
        if (!constantTimeEquals(hmacHex(rawBody,webhookSecret),signature)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid payment webhook signature.");
        }
        try {
            JsonNode root=mapper.readTree(rawBody);
            String event=root.path("payload").path("event").asText(root.path("name").asText("unknown"));
            JsonNode payment=root.path("payload").path("payload").path("payment").path("entity");
            String gatewayPaymentId=payment.path("id").asText("");
            String orderId=payment.path("order_id").asText("");
            UUID internalPaymentId=null;
            if(!orderId.isBlank()) {
                java.util.List<UUID> ids=jdbc.query("SELECT id FROM public_booking_payments WHERE gateway_order_id=?",
                    (rs,n)->rs.getObject(1,UUID.class),orderId);
                if(!ids.isEmpty()) internalPaymentId=ids.get(0);
            }
            String payloadHash=java.util.HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(rawBody.getBytes(StandardCharsets.UTF_8)));
            int inserted=jdbc.update("""
                INSERT INTO public_booking_payment_events
                    (id,gateway_event_id,payment_id,event_type,payload_hash,signature_valid,processed_at)
                VALUES (?,?,?,?,?,TRUE,CURRENT_TIMESTAMP)
                ON CONFLICT (gateway_event_id) WHERE gateway_event_id IS NOT NULL DO NOTHING
                """,UUID.randomUUID(),eventId,internalPaymentId,event,payloadHash);
            if(inserted==0) return Map.of("received",true,"duplicate",true);
            if(internalPaymentId!=null && !gatewayPaymentId.isBlank()) {
                if("payment.captured".equals(event) || "order.paid".equals(event)) {
                    // The signed webhook is sufficient to trigger the same server-side
                    // gateway status/amount checks and appointment completion as the
                    // browser callback. If completion fails, this transaction rolls
                    // back the event insert so the gateway can retry.
                    verify(orderId,gatewayPaymentId,hmacHex(orderId + "|" + gatewayPaymentId,keySecret));
                } else if("payment.failed".equals(event)) {
                    jdbc.update("""
                        UPDATE public_booking_payments SET status='FAILED',gateway_payment_id=?,
                            failure_reason=?,updated_at=CURRENT_TIMESTAMP
                        WHERE id=? AND status IN ('CREATED','PENDING')
                        """,gatewayPaymentId,payment.path("error_description").asText("Payment failed"),internalPaymentId);
                    jdbc.update("""
                        UPDATE public_booking_slot_holds SET status='RELEASED',updated_at=CURRENT_TIMESTAMP
                        WHERE id=(SELECT slot_hold_id FROM public_booking_payments WHERE id=?)
                          AND status='HELD'
                        """,internalPaymentId);
                }
            }
            return Map.of("received",true,"duplicate",false);
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid payment webhook payload.");
        }
    }

    private void validateAvailableSlot(PublicBookingRequest b) {
        Integer doctor = jdbc.queryForObject("SELECT count(*) FROM doctors WHERE id=? AND department_id=? AND active=TRUE",
            Integer.class,b.doctorId(),b.departmentId());
        if (doctor == null || doctor == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a valid active doctor.");
        Integer schedule = jdbc.queryForObject("""
            SELECT count(*) FROM doctor_schedules s
            WHERE s.doctor_id=? AND s.department_id=? AND s.schedule_date=? AND s.is_active=TRUE
              AND ? >= s.start_time AND ? < s.end_time
              AND mod(extract(epoch FROM (? - s.start_time))/60,s.slot_duration_minutes::numeric)=0
            """,Integer.class,b.doctorId(),b.departmentId(),b.appointmentDate(),
            b.appointmentTime(),b.appointmentTime(),b.appointmentTime());
        if(schedule == null || schedule == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"The selected time is not in the doctor's active schedule.");
        Integer booked = jdbc.queryForObject("""
            SELECT count(*) FROM appointments WHERE doctor_id=? AND appointment_date=?
              AND appointment_time=? AND status<>'Cancelled'
            """,Integer.class,b.doctorId(),b.appointmentDate(),b.appointmentTime());
        if(booked != null && booked > 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"This appointment slot is already booked.");
    }

    private UUID findVerifiedOtp(String token) {
        // PublicBookingService validates the BCrypt-backed verification token.
        return bookings.findVerifiedOtpId(token);
    }

    private Map<String,Object> paymentResult(Object id, boolean alreadyPaid) {
        Map<String,Object> result = new LinkedHashMap<>();
        Map<String,Object> payment = jdbc.queryForMap("""
            SELECT payable_amount,appointment_id FROM public_booking_payments WHERE id=?
            """,id);
        Map<String,Object> appointment = jdbc.queryForMap("""
            SELECT a.id,a.appointment_number AS "appointmentNumber",a.patient_id AS "patientId",
                   p.mrn,concat_ws(' ',p.first_name,p.middle_name,p.last_name) AS "patientName",
                   a.department_id AS "departmentId",d.name AS department,
                   a.doctor_id AS "doctorId",doc.name AS doctor,
                   a.appointment_date AS "appointmentDate",a.appointment_time AS "appointmentTime",
                   a.reason,a.status,a.created_at AS "createdAt",a.linked_op_number AS "linkedOpNumber"
            FROM appointments a JOIN patients p ON p.id=a.patient_id
            JOIN departments d ON d.id=a.department_id JOIN doctors doc ON doc.id=a.doctor_id
            WHERE a.id=?
            """,payment.get("appointment_id"));
        result.put("paymentStatus","PAID");
        result.put("appointment",appointment);
        result.put("amount",payment.get("payable_amount"));
        result.put("currency",CURRENCY);
        result.put("alreadyPaid",alreadyPaid);
        return result;
    }

    private String hmacHex(String value,String secret) {
        try {
            javax.crypto.Mac mac=javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch(Exception ex) { throw new IllegalStateException("Unable to verify payment signature.",ex); }
    }
    private boolean constantTimeEquals(String a,String b) {
        if(a==null||b==null)return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),b.getBytes(StandardCharsets.UTF_8));
    }
}
