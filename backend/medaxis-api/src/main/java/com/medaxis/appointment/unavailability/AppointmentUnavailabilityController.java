package com.medaxis.appointment.unavailability;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/appointment-unavailability")
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class AppointmentUnavailabilityController {

    private final AppointmentUnavailabilityService service;

    public AppointmentUnavailabilityController(AppointmentUnavailabilityService service) {
        this.service = service;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return service.list();
    }

    @PostMapping
    public Map<String, Object> create(@Valid @RequestBody UnavailabilityRequest request) {
        return service.create(request);
    }

    @PatchMapping("/{id}/status")
    public Map<String, Object> updateStatus(
            @PathVariable UUID id,
            @RequestBody Map<String, Boolean> body) {
        Boolean active = body.get("active");
        if (active == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "active is required.");
        }
        return service.updateStatus(id, active);
    }
}
