package com.medaxis.appointment.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import com.medaxis.appointment.dto.*;
import com.medaxis.appointment.service.AppointmentService;

@RestController
@CrossOrigin(origins={"https://ksnrd.github.io","http://localhost:5500","http://127.0.0.1:5500"})
@RequestMapping("/api")
public class AppointmentController {
    private final AppointmentService service;
    public AppointmentController(AppointmentService service) { this.service=service; }

    @GetMapping("/doctor-schedules")
    public List<Map<String,Object>> schedules() { return service.schedules(); }

    @PostMapping("/doctor-schedules")
    public Map<String,Object> saveSchedule(@Valid @RequestBody DoctorScheduleRequest request) {
        return service.saveSchedule(request);
    }

    @DeleteMapping("/doctor-schedules/{id}")
    public void deleteSchedule(@PathVariable UUID id) { service.deleteSchedule(id); }

    @GetMapping("/appointments")
    public List<Map<String,Object>> list() { return service.list(); }

    @GetMapping("/appointment-reference-data")
    public List<Map<String,Object>> referenceData() { return service.referenceData(); }

    @GetMapping("/appointment-slots")
    public List<Map<String,Object>> slots(
        @RequestParam UUID doctorId,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.slots(doctorId,date);
    }

    @PostMapping("/appointments")
    public Map<String,Object> create(@Valid @RequestBody AppointmentCreateRequest request) {
        return service.create(request);
    }

    @PatchMapping("/appointments/{id}/status")
    public Map<String,Object> updateStatus(@PathVariable UUID id,
        @Valid @RequestBody AppointmentStatusRequest request) {
        return service.updateStatus(id,request.status());
    }

    @PutMapping("/appointments/{id}/reschedule")
    public Map<String,Object> reschedule(@PathVariable UUID id,
        @Valid @RequestBody AppointmentRescheduleRequest request) {
        return service.reschedule(id,request.appointmentDate(),request.appointmentTime());
    }
}
