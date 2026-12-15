package com.medaxis.publicbooking.controller;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.medaxis.publicbooking.service.PublicBookingService;
@RestController
@RequestMapping("/api/admin/qr-booking")
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class QrBookingAdminController {
    private final PublicBookingService service;
    public QrBookingAdminController(PublicBookingService service){this.service=service;}
    @GetMapping public Map<String,Object> get(){return service.qrConfig();}
    @PutMapping public Map<String,Object> update(@RequestBody Map<String,Boolean> body){
        return service.updateQr(Boolean.TRUE.equals(body.get("enabled")),Boolean.TRUE.equals(body.get("rotateToken")));
    }
}
