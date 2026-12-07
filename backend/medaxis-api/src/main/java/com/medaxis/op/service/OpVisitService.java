package com.medaxis.op.service;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.medaxis.op.dto.OpVisitCreateRequest;
import com.medaxis.op.dto.OpVisitResponse;
import com.medaxis.op.entity.*;
import com.medaxis.op.repository.*;
import com.medaxis.patient.repository.PatientRepository;

@Service
public class OpVisitService {
    private final OpVisitRepository visits;
    private final DepartmentRepository departments;
    private final DoctorRepository doctors;
    private final PatientRepository patients;
    private final VisitStatusHistoryRepository history;
    private final JdbcTemplate jdbc;

    public OpVisitService(OpVisitRepository visits, DepartmentRepository departments,
            DoctorRepository doctors, PatientRepository patients,
            VisitStatusHistoryRepository history, JdbcTemplate jdbc) {
        this.visits=visits; this.departments=departments; this.doctors=doctors;
        this.patients=patients; this.history=history; this.jdbc=jdbc;
    }

    @Transactional(readOnly=true)
    public List<Department> departments(){return departments.findByActiveTrueOrderByNameAsc();}
    @Transactional(readOnly=true)
    public List<Doctor> doctors(UUID departmentId){
        return departmentId==null?doctors.findByActiveTrueOrderByNameAsc():doctors.findByDepartmentIdAndActiveTrueOrderByNameAsc(departmentId);
    }
    @Transactional(readOnly=true)
    public List<OpVisitResponse> list(){
        return visits.findTop500ByOrderByCreatedAtDesc().stream().map(this::response).toList();
    }
    @Transactional
    public OpVisitResponse create(OpVisitCreateRequest request){
        var patient=patients.findById(request.patientId()).orElseThrow(()->new IllegalArgumentException("Patient not found."));
        var department=departments.findById(request.departmentId()).orElseThrow(()->new IllegalArgumentException("Department not found."));
        var doctor=doctors.findById(request.doctorId()).orElseThrow(()->new IllegalArgumentException("Doctor not found."));
        if(!department.isActive()||!doctor.isActive()||!doctor.getDepartmentId().equals(department.getId()))
            throw new IllegalArgumentException("Please select an active doctor belonging to the selected department.");
        long sequence=jdbc.queryForObject("SELECT nextval('op_visit_number_seq')",Long.class);
        var visit=new OpVisit();
        visit.setOpNumber("OP"+request.visitDate().toString().replace("-","")+String.format("%05d",sequence));
        visit.setPatientId(patient.getId()); visit.setDepartmentId(department.getId()); visit.setDoctorId(doctor.getId());
        visit.setConsultationType(request.consultationType()); visit.setVisitDate(request.visitDate());
        visit.setRemarks(clean(request.remarks())); visit.setStatus("Registered");
        visit=visits.save(visit);
        history.save(new VisitStatusHistory(visit.getId(),null,"Registered"));
        return response(visit);
    }
    @Transactional
    public OpVisitResponse updateStatus(UUID id,String status){
        var visit=visits.findById(id).orElseThrow(()->new IllegalArgumentException("OP visit not found."));
        String old=visit.getStatus();
        if(!old.equals(status)){visit.setStatus(status);visits.save(visit);history.save(new VisitStatusHistory(id,old,status));}
        return response(visit);
    }
    private OpVisitResponse response(OpVisit v){
        var p=patients.findById(v.getPatientId()).orElseThrow();
        var d=departments.findById(v.getDepartmentId()).orElseThrow();
        var doc=doctors.findById(v.getDoctorId()).orElseThrow();
        return new OpVisitResponse(v.getId(),v.getOpNumber(),p.getId(),p.getMrn(),
            String.join(" ",java.util.stream.Stream.of(p.getFirstName(),p.getMiddleName(),p.getLastName()).filter(x->x!=null&&!x.isBlank()).toList()),
            d.getId(),d.getName(),doc.getId(),doc.getName(),v.getConsultationType(),v.getVisitDate(),v.getRemarks(),v.getStatus(),v.getCreatedAt());
    }
    private String clean(String v){return v==null||v.isBlank()?null:v.trim();}
}