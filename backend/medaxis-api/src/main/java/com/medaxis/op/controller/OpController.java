package com.medaxis.op.controller;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import com.medaxis.op.dto.*;
import com.medaxis.op.entity.Department;
import com.medaxis.op.entity.Doctor;
import com.medaxis.op.service.OpVisitService;

@RestController
@CrossOrigin(origins={"https://ksnrd.github.io","http://localhost:5500","http://127.0.0.1:5500"})
@RequestMapping("/api")
public class OpController {
    private final OpVisitService service;
    public OpController(OpVisitService service){this.service=service;}
    @GetMapping("/departments") public List<Department> departments(){return service.departments();}
    @GetMapping("/doctors") public List<Doctor> doctors(@RequestParam(required=false) UUID departmentId){return service.doctors(departmentId);}
    @GetMapping("/op-visits") public List<OpVisitResponse> visits(){return service.list();}
    @PostMapping("/op-visits") public OpVisitResponse create(@Valid @RequestBody OpVisitCreateRequest request){return service.create(request);}
    @PatchMapping("/op-visits/{id}/status") public OpVisitResponse updateStatus(@PathVariable UUID id,@Valid @RequestBody OpVisitStatusRequest request){return service.updateStatus(id,request.status());}
}