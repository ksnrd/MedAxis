package com.medaxis.op.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
public record OpVisitStatusRequest(@NotBlank @Pattern(regexp="Registered|Checked-in|In Consultation|Completed") String status) {}