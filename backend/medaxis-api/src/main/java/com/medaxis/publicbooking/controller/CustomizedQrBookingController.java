package com.medaxis.publicbooking.controller;

import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import com.medaxis.publicbooking.dto.CustomizedQrBookingRequest;
import com.medaxis.publicbooking.service.CustomizedQrBookingService;

@RestController
@RequestMapping("/api/public/booking/customized")
public class CustomizedQrBookingController {
    private final CustomizedQrBookingService service;
    public CustomizedQrBookingController(CustomizedQrBookingService service) { this.service = service; }

    @GetMapping("/details")
    public Map<String,Object> details(@RequestParam String token) { return service.details(token); }

    @GetMapping("/slots")
    public java.util.List<Map<String,Object>> slots(
        @RequestParam String token,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.slots(token, date);
    }

    @PostMapping("/book")
    public Map<String,Object> book(@RequestParam String token,
        @Valid @RequestBody CustomizedQrBookingRequest request) {
        return service.book(token, request);
    }
}
