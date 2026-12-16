package com.medaxis.publicbooking.service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.Period;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.medaxis.appointment.dto.AppointmentCreateRequest;
import com.medaxis.appointment.service.AppointmentService;
import com.medaxis.patient.dto.PatientCreateRequest;
import com.medaxis.patient.entity.Patient;
import com.medaxis.patient.repository.PatientRepository;
import com.medaxis.patient.service.PatientService;
import com.medaxis.publicbooking.dto.*;
import com.medaxis.publicbooking.messaging.MessageProvider;

@Service
public class PublicBookingService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final MessageProvider messages;
    private final PatientRepository patients;
    private final PatientService patientService;
    private final AppointmentService appointments;
    private final Environment environment;
    private final SecureRandom random = new SecureRandom();
    @Value("${medaxis.public-booking.otp-expiry-minutes:5}") private int otpExpiryMinutes;
    @Value("${medaxis.public-booking.ec2-test-otp-enabled:false}") private boolean ec2TestOtpEnabled;
    @Value("${medaxis.public-booking.ec2-test-otp-mobile:}") private String ec2TestOtpMobile;

    public PublicBookingService(JdbcTemplate jdbc, PasswordEncoder encoder, MessageProvider messages,
            PatientRepository patients, PatientService patientService, AppointmentService appointments,
            Environment environment) {
        this.jdbc=jdbc; this.encoder=encoder; this.messages=messages; this.patients=patients;
        this.patientService=patientService; this.appointments=appointments; this.environment=environment;
    }

    @Transactional
    public Map<String,Object> requestOtp(OtpRequest request) {
        requireBookingToken(request.bookingToken());
        String mobile=digits(request.mobile());
        if (mobile.length()<10 || mobile.length()>15) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter a valid mobile number.");
        if (request.mrn()!=null && !request.mrn().isBlank()) {
            Integer match=jdbc.queryForObject("SELECT count(*) FROM patients WHERE upper(mrn)=upper(?) AND regexp_replace(mobile,'\\D','','g')=?",Integer.class,request.mrn().trim(),mobile);
            if (match==null || match==0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"The MRN and mobile number could not be verified.");
        }
        Integer recent=jdbc.queryForObject("SELECT count(*) FROM public_booking_otp WHERE mobile=? AND created_at > CURRENT_TIMESTAMP - INTERVAL '1 hour'",Integer.class,mobile);
        if (recent!=null && recent>=5) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many OTP requests. Please try again later.");
        Integer last=jdbc.queryForObject("SELECT count(*) FROM public_booking_otp WHERE mobile=? AND created_at > CURRENT_TIMESTAMP - INTERVAL '60 seconds'",Integer.class,mobile);
        if(last!=null && last>0) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Please wait before requesting another OTP.");
        String otp=String.format("%06d",random.nextInt(1_000_000));
        UUID id=UUID.randomUUID();
        jdbc.update("INSERT INTO public_booking_otp(id,mobile,patient_mrn,otp_hash,expires_at) VALUES (?,?,?,?,CURRENT_TIMESTAMP + (? * INTERVAL '1 minute'))",
            id,mobile,blankToNull(request.mrn()),encoder.encode(otp),otpExpiryMinutes);
        boolean ec2TestDelivery=isEc2TestOtpMobile(mobile);
        boolean localTestDelivery=environment.acceptsProfiles(Profiles.of("local"));
        try {
            // EC2 test mode is restricted to one explicitly configured test mobile.
            // All other numbers continue through the normal WhatsApp provider.
            if (!ec2TestDelivery && !localTestDelivery) messages.sendAuthenticationCode(mobile,otp);
        }
        catch(RuntimeException ex) {
            jdbc.update("DELETE FROM public_booking_otp WHERE id=?",id);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Verification code delivery is currently unavailable. Please contact hospital reception.");
        }
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("message","If the details are valid, a verification code has been sent.");
        result.put("expiresInSeconds",otpExpiryMinutes*60);
        if(localTestDelivery) {
            result.put("devOtp",otp);
            result.put("deliveryMode","LOCAL_TEST");
        } else if(ec2TestDelivery) {
            result.put("devOtp",otp);
            result.put("deliveryMode","EC2_TEST");
        }
        return result;
    }

    private boolean isEc2TestOtpMobile(String mobile) {
        return ec2TestOtpEnabled && ec2TestOtpMobile != null
                && !ec2TestOtpMobile.isBlank()
                && mobile.equals(digits(ec2TestOtpMobile));
    }

    @Transactional
    public Map<String,Object> verifyOtp(OtpVerifyRequest request) {
        requireBookingToken(request.bookingToken());
        String mobile=digits(request.mobile());
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT id,otp_hash,expires_at,attempts FROM public_booking_otp WHERE mobile=? AND verified_at IS NULL ORDER BY created_at DESC LIMIT 1",mobile);
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"OTP is invalid or expired.");
        Map<String,Object> row=rows.get(0); UUID id=(UUID)row.get("id");
        if(((Number)row.get("attempts")).intValue()>=5) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many incorrect attempts. Request a new OTP.");
        jdbc.update("UPDATE public_booking_otp SET attempts=attempts+1 WHERE id=?",id);
        if(!encoder.matches(request.otp(),(String)row.get("otp_hash"))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"OTP is invalid or expired.");
        Integer valid=jdbc.queryForObject("SELECT count(*) FROM public_booking_otp WHERE id=? AND expires_at>CURRENT_TIMESTAMP",Integer.class,id);
        if(valid==null || valid==0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"OTP is invalid or expired.");
        String verification=UUID.randomUUID().toString();
        jdbc.update("UPDATE public_booking_otp SET verified_at=CURRENT_TIMESTAMP,verification_token_hash=? WHERE id=?",encoder.encode(verification),id);
        Map<String,Object> result=new LinkedHashMap<>(); result.put("verificationToken",verification);
        String mrn=(String)jdbc.queryForObject("SELECT patient_mrn FROM public_booking_otp WHERE id=?",String.class,id);
        if(mrn!=null){
            Map<String,Object> patient=jdbc.queryForMap("SELECT mrn,first_name AS \"firstName\",middle_name AS \"middleName\",last_name AS \"lastName\",date_of_birth AS \"dateOfBirth\",gender FROM patients WHERE upper(mrn)=upper(?)",mrn);
            result.put("patient",patient);
        }
        return result;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> departments(){return jdbc.queryForList("SELECT id,code,name FROM departments WHERE active=true ORDER BY name");}
    @Transactional(readOnly=true)
    public List<Map<String,Object>> doctors(UUID departmentId){return jdbc.queryForList("SELECT id,name,specialization FROM doctors WHERE active=true AND department_id=? ORDER BY name",departmentId);}
    @Transactional(readOnly=true)
    public List<Map<String,Object>> slots(UUID doctorId,LocalDate date){return jdbc.queryForList("""
        SELECT to_char(slot_time,'HH24:MI') AS time,
               (EXISTS(SELECT 1 FROM appointments a WHERE a.doctor_id=? AND a.appointment_date=? AND a.appointment_time=slot_time::time AND a.status<>'Cancelled')
                OR EXISTS(SELECT 1 FROM public_booking_slot_holds h WHERE h.doctor_id=? AND h.appointment_date=? AND h.appointment_time=slot_time::time AND h.status='HELD' AND h.expires_at>CURRENT_TIMESTAMP)) AS booked
        FROM doctor_schedules s CROSS JOIN LATERAL generate_series((s.schedule_date+s.start_time),(s.schedule_date+s.end_time)-make_interval(mins=>s.slot_duration_minutes),make_interval(mins=>s.slot_duration_minutes)) slot_time
        WHERE s.doctor_id=? AND s.schedule_date=? AND s.is_active=true ORDER BY slot_time
        """,doctorId,date,doctorId,date,doctorId,date);}

    @Transactional
    public Map<String,Object> book(PublicBookingRequest request){
        requireBookingToken(request.bookingToken());
        UUID otpId=findVerifiedOtp(request.verificationToken());
        return createBookingFromVerifiedOtp(request,otpId);
    }

    /**
     * Completes an online booking only after the payment service has verified
     * the gateway payment. The OTP id is taken from the server-side slot hold,
     * never from browser input.
     */
    @Transactional
    public Map<String,Object> bookAfterVerifiedPayment(PublicBookingRequest request, UUID otpId){
        Integer valid=jdbc.queryForObject(
            "SELECT count(*) FROM public_booking_otp WHERE id=? AND verified_at IS NOT NULL AND verification_token_hash IS NOT NULL",
            Integer.class,otpId);
        if(valid==null||valid==0) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Mobile verification expired. Please start booking again.");
        return createBookingFromVerifiedOtp(request,otpId);
    }

    private Map<String,Object> createBookingFromVerifiedOtp(PublicBookingRequest request,UUID otpId){
        Map<String,Object> otp=jdbc.queryForMap("SELECT mobile,patient_mrn FROM public_booking_otp WHERE id=?",otpId);
        String mobile=(String)otp.get("mobile"); String verifiedMrn=(String)otp.get("patient_mrn");
        UUID patientId;
        if(verifiedMrn!=null){
            Patient patient=jdbc.query("SELECT * FROM patients WHERE upper(mrn)=upper(?)",rs->{if(!rs.next())return null;return patients.findById((UUID)rs.getObject("id")).orElse(null);},verifiedMrn);
            if(patient==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Patient record not found.");
            patientId=patient.getId();
        }else{
            if(request.mrn()!=null && !request.mrn().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Please verify the existing patient details again.");
            if(request.firstName()==null||request.firstName().isBlank()||request.lastName()==null||request.lastName().isBlank()||request.dateOfBirth()==null||request.gender()==null)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter patient name, date of birth and sex.");
            LocalDate dob=request.dateOfBirth(); if(dob.isAfter(LocalDate.now()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Date of birth cannot be in the future.");
            int age=Period.between(dob,LocalDate.now()).getYears();
            PatientCreateRequest create=new PatientCreateRequest(request.firstName().trim(),blankToNull(request.middleName()),request.lastName().trim(),dob,age,request.gender(),null,null,mobile,null,request.address()==null?"":request.address().trim(),"India",null,null,null,null,null,null,null);
            Patient created=patientService.create(create);
            patients.flush();
            patientId=created.getId();
        }
        Map<String,Object> result=appointments.create(new AppointmentCreateRequest(patientId,request.departmentId(),request.doctorId(),request.appointmentDate(),request.appointmentTime(),request.reason()));
        jdbc.update("UPDATE public_booking_otp SET verification_token_hash=NULL WHERE id=?",otpId);
        return result;
    }

    public Map<String,Object> qrConfig(){
        ensureConfig(); return jdbc.queryForMap("SELECT public_token AS \"publicToken\",enabled,updated_at AS \"updatedAt\" FROM public_booking_config WHERE id=1");
    }
    @Transactional public Map<String,Object> updateQr(boolean enabled,boolean rotate){
        ensureConfig(); if(rotate)jdbc.update("UPDATE public_booking_config SET public_token=?,updated_at=CURRENT_TIMESTAMP WHERE id=1",UUID.randomUUID().toString().replace("-",""));
        jdbc.update("UPDATE public_booking_config SET enabled=?,updated_at=CURRENT_TIMESTAMP WHERE id=1",enabled);return qrConfig();
    }
    public void requireBookingToken(String token){ensureConfig();Integer count=jdbc.queryForObject("SELECT count(*) FROM public_booking_config WHERE id=1 AND enabled=true AND public_token=?",Integer.class,token);if(count==null||count==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"This hospital booking QR is inactive or invalid.");}
    public UUID findVerifiedOtpId(String token){ return findVerifiedOtp(token); }
    private UUID findVerifiedOtp(String token){
        List<UUID> ids=jdbc.query("SELECT id FROM public_booking_otp WHERE verified_at IS NOT NULL AND verification_token_hash IS NOT NULL AND expires_at>CURRENT_TIMESTAMP AND created_at>CURRENT_TIMESTAMP - INTERVAL '15 minutes' ORDER BY verified_at DESC LIMIT 200",(rs,n)->rs.getObject(1,UUID.class));
        for(UUID id:ids){String hash=jdbc.queryForObject("SELECT verification_token_hash FROM public_booking_otp WHERE id=?",String.class,id);if(encoder.matches(token,hash))return id;}
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please verify your mobile number again.");
    }
    private void ensureConfig(){Integer count=jdbc.queryForObject("SELECT count(*) FROM public_booking_config WHERE id=1",Integer.class);if(count==null||count==0)jdbc.update("INSERT INTO public_booking_config(id,public_token,enabled) VALUES(1,?,true) ON CONFLICT DO NOTHING",UUID.randomUUID().toString().replace("-",""));}
    private String digits(String value){return value.replaceAll("\\D","");}
    private String blankToNull(String value){return value==null||value.isBlank()?null:value.trim();}
}