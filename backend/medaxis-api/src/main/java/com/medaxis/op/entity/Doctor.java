package com.medaxis.op.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "doctors")
public class Doctor {
    @Id private UUID id;
    @Column(name = "doctor_code", nullable = false, unique = true) private String doctorCode;
    @Column(nullable = false) private String name;
    @Column(name = "department_id", nullable = false) private UUID departmentId;
    private String specialization;
    @Column(nullable = false) private boolean active;
    public UUID getId() { return id; }
    public String getDoctorCode() { return doctorCode; }
    public String getName() { return name; }
    public UUID getDepartmentId() { return departmentId; }
    public String getSpecialization() { return specialization; }
    public boolean isActive() { return active; }
}