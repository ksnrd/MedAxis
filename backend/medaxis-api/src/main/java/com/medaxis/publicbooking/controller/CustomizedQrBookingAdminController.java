package com.medaxis.publicbooking.controller;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/customized-qr-booking")
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class CustomizedQrBookingAdminController {
    private final JdbcTemplate jdbc;
    public CustomizedQrBookingAdminController(JdbcTemplate jdbc){this.jdbc=jdbc;}

    @GetMapping
    public Map<String,Object> get(){
        return jdbc.queryForMap("SELECT public_token AS \"publicToken\", enabled FROM customized_qr_booking_config WHERE id=1");
    }
    @PutMapping
    public Map<String,Object> update(@RequestBody Map<String,Object> body){
        boolean enabled=Boolean.TRUE.equals(body.get("enabled"));
        boolean rotate=Boolean.TRUE.equals(body.get("rotateToken"));
        if(rotate) jdbc.update("UPDATE customized_qr_booking_config SET public_token=?,updated_at=CURRENT_TIMESTAMP WHERE id=1",UUID.randomUUID().toString().replace("-",""));
        jdbc.update("UPDATE customized_qr_booking_config SET enabled=?,updated_at=CURRENT_TIMESTAMP WHERE id=1",enabled);
        return get();
    }
}