package com.medaxis.op.dto;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record OpVisitCreateRequest(
    @NotNull UUID patientId,
    @NotNull UUID departmentId,
    @NotNull UUID doctorId,
    @NotNull @Pattern(regexp="New|Follow-up") String consultationType,
    @NotNull LocalDate visitDate,
    @Size(max=2000) String remarks
) {}