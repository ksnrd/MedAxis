package com.medaxis.publicbooking.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.medaxis.appointment.dto.AppointmentCreateRequest;
import com.medaxis.appointment.service.AppointmentService;
import com.medaxis.patient.entity.Patient;
import com.medaxis.patient.repository.PatientRepository;
import com.medaxis.publicbooking.dto.CustomizedQrBookingRequest;

@Service
public class CustomizedQrBookingService {
    private static final String DEPARTMENT_NAME = "General Medicine";
    private static final String DOCTOR_NAME = "Dr. M. R. Sathyanarayan";
    private final JdbcTemplate jdbc;
    private final PatientRepository patients;
    private final AppointmentService appointments;
    public CustomizedQrBookingService(JdbcTemplate jdbc, PatientRepository patients, AppointmentService appointments) {
        this.jdbc=jdbc; this.patients=patients; this.appointments=appointments;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> details(String token) {
        requireToken(token);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("hospital", "MRS Healthcare");
        result.put("department", DEPARTMENT_NAME);
        result.put("doctor", findDoctor().get("name"));
        return result;
    }

    @Transactional(readOnly=true)
    public java.util.List<Map<String,Object>> slots(String token, LocalDate date) {
        requireToken(token);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        LocalTime currentTime = LocalTime.now(ZoneId.of("Asia/Kolkata"));
        if(date.isBefore(today)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select today or a future date.");
        Map<String,Object> doctor=findDoctor();
        return jdbc.queryForList("""
            SELECT to_char(slot_time,'HH24:MI') AS time,
              (EXISTS(SELECT 1 FROM appointments a WHERE a.doctor_id=? AND a.appointment_date=? AND a.appointment_time=slot_time::time AND a.status<>'Cancelled')
               OR EXISTS(SELECT 1 FROM public_booking_slot_holds h WHERE h.doctor_id=? AND h.appointment_date=? AND h.appointment_time=slot_time::time AND h.status='HELD' AND h.expires_at>CURRENT_TIMESTAMP)) AS booked
            FROM doctor_schedules s CROSS JOIN LATERAL generate_series(
              (s.schedule_date+s.start_time),(s.schedule_date+s.end_time)-make_interval(mins=>s.slot_duration_minutes),
              make_interval(mins=>s.slot_duration_minutes)) slot_time
            WHERE s.doctor_id=? AND s.department_id=? AND s.schedule_date=? AND s.is_active=true
              AND (NOT ? OR slot_time::time > ?)
              AND NOT EXISTS (
                SELECT 1 FROM appointment_unavailability u
                WHERE u.is_active=true
                  AND ? BETWEEN u.start_date AND u.end_date
                  AND (
                    u.scope_type='HOSPITAL'
                    OR (u.scope_type='DEPARTMENT' AND u.department_id=s.department_id)
                    OR (u.scope_type='DOCTOR' AND u.doctor_id=s.doctor_id)
                  )
                  AND (
                    u.is_full_day=true
                    OR (slot_time::time >= u.start_time AND slot_time::time < u.end_time)
                  )
              )
            ORDER BY slot_time
            """, doctor.get("id"),date,doctor.get("id"),date,doctor.get("id"),doctor.get("department_id"),date,date.equals(today),currentTime,date);
    }

    @Transactional
    public Map<String,Object> book(String token, CustomizedQrBookingRequest request) {
        requireToken(token);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        LocalTime currentTime = LocalTime.now(ZoneId.of("Asia/Kolkata"));
        if(request.appointmentDate().isBefore(today) ||
          (request.appointmentDate().equals(today) && !request.appointmentTime().isAfter(currentTime)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Appointment date and time cannot be in the past.");
        Map<String,Object> doctor=findDoctor();
        String mobile=request.mobile().replaceAll("\\D","");
        if(mobile.length()<10 || mobile.length()>15) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter a valid mobile number.");
        String[] name=request.patientName().trim().split("\\s+",2);
        Patient patient=new Patient();
        patient.setMrn("MRN"+jdbc.queryForObject("SELECT nextval('patient_mrn_seq')",Long.class));
        patient.setFirstName(name[0]);
        patient.setLastName(name.length>1?name[1]:name[0]);
        patient.setDateOfBirth(null);
        patient.setAge(request.age());
        patient.setGender(request.gender());
        patient.setMobile(mobile);
        patient.setAddress(null);
        patient=patients.saveAndFlush(patient);
        Map<String,Object> appointment=appointments.create(new AppointmentCreateRequest(
            patient.getId(),(UUID)doctor.get("department_id"),(UUID)doctor.get("id"),
            request.appointmentDate(),request.appointmentTime(),null));
        jdbc.update("INSERT INTO customized_qr_booking_payment_reference(id,appointment_id,utr) VALUES (?,?,?)",
            UUID.randomUUID(),appointment.get("id"),clean(request.utr()));
        appointment.put("utrProvided",request.utr()!=null && !request.utr().isBlank());
        appointment.put("paymentMethod","UPI QR (payment reference optional)");
        return appointment;
    }

    private Map<String,Object> findDoctor() {
        try {
            return jdbc.queryForMap("""
                SELECT doc.id, doc.name, doc.department_id
                FROM doctors doc JOIN departments d ON d.id=doc.department_id
                WHERE doc.active=true AND d.active=true
                  AND lower(d.name)=lower(?)
                  AND lower(doc.name) LIKE lower(?)
                ORDER BY doc.name LIMIT 1
                """,DEPARTMENT_NAME,"%"+DOCTOR_NAME+"%");
        } catch(org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "The configured General Medicine department or Dr. M. R. Sathyanarayan is not active. Check the master records.");
        }
    }

    private void requireToken(String token) {
        Integer count=jdbc.queryForObject("SELECT count(*) FROM customized_qr_booking_config WHERE id=1 AND enabled=true AND public_token=?",Integer.class,token);
        if(count==null || count==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"This customized booking QR is inactive or invalid.");
    }
    private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
}
