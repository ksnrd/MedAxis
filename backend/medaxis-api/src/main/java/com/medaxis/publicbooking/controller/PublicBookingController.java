package com.medaxis.publicbooking.controller;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import com.medaxis.publicbooking.dto.*;
import com.medaxis.publicbooking.service.PublicBookingService;
@RestController
@RequestMapping("/api/public/booking")
@CrossOrigin(origins={"https://ksnrd.github.io","http://localhost:5500","http://127.0.0.1:5500"})
public class PublicBookingController {
    private final PublicBookingService service;
    public PublicBookingController(PublicBookingService service){this.service=service;}
    @PostMapping("/otp/request") public Map<String,Object> requestOtp(@Valid @RequestBody OtpRequest request){return service.requestOtp(request);}
    @PostMapping("/otp/verify") public Map<String,Object> verifyOtp(@Valid @RequestBody OtpVerifyRequest request){return service.verifyOtp(request);}
    @GetMapping("/departments") public List<Map<String,Object>> departments(@RequestParam String token){service.requireBookingToken(token);return service.departments();}
    @GetMapping("/doctors") public List<Map<String,Object>> doctors(@RequestParam UUID departmentId,@RequestParam String token){service.requireBookingToken(token);return service.doctors(departmentId);}
    @GetMapping("/slots") public List<Map<String,Object>> slots(@RequestParam UUID doctorId,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,@RequestParam String token){service.requireBookingToken(token);return service.slots(doctorId,date);}
    @PostMapping public Map<String,Object> book(@Valid @RequestBody PublicBookingRequest request){return service.book(request);}
}
