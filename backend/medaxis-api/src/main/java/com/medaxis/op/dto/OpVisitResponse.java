package com.medaxis.op.dto;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
public record OpVisitResponse(
    UUID id, String opNumber, UUID patientId, String mrn, String patientName,
    UUID departmentId, String department, UUID doctorId, String consultant,
    String consultationType, LocalDate visitDate, String remarks, String status, Instant createdAt
) {}