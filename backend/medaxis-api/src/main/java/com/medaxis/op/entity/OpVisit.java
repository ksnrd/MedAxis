package com.medaxis.op.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "op_visits")
public class OpVisit {
    @Id private UUID id;
    @Column(name = "op_number", nullable = false, unique = true) private String opNumber;
    @Column(name = "patient_id", nullable = false) private UUID patientId;
    @Column(name = "department_id", nullable = false) private UUID departmentId;
    @Column(name = "doctor_id", nullable = false) private UUID doctorId;
    @Column(name = "consultation_type", nullable = false) private String consultationType;
    @Column(name = "visit_date", nullable = false) private LocalDate visitDate;
    @Column(columnDefinition = "text") private String remarks;
    @Column(nullable = false) private String status;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() { Instant now=Instant.now(); if(id==null)id=UUID.randomUUID(); createdAt=now; updatedAt=now; }
    @PreUpdate void onUpdate() { updatedAt=Instant.now(); }
    public UUID getId(){return id;} public String getOpNumber(){return opNumber;} public void setOpNumber(String v){opNumber=v;}
    public UUID getPatientId(){return patientId;} public void setPatientId(UUID v){patientId=v;}
    public UUID getDepartmentId(){return departmentId;} public void setDepartmentId(UUID v){departmentId=v;}
    public UUID getDoctorId(){return doctorId;} public void setDoctorId(UUID v){doctorId=v;}
    public String getConsultationType(){return consultationType;} public void setConsultationType(String v){consultationType=v;}
    public LocalDate getVisitDate(){return visitDate;} public void setVisitDate(LocalDate v){visitDate=v;}
    public String getRemarks(){return remarks;} public void setRemarks(String v){remarks=v;}
    public String getStatus(){return status;} public void setStatus(String v){status=v;}
    public Instant getCreatedAt(){return createdAt;}
}