package com.medaxis.billing;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

@RestController
@RequestMapping("/api/admin/masters/services")
@PreAuthorize("hasAnyRole('ADMINISTRATOR','RECEPTIONIST')")
@CrossOrigin(origins={"https://ksnrd.github.io","http://localhost:5500","http://127.0.0.1:5500"})
public class ServiceMasterController {
 private final JdbcTemplate jdbc;
 public ServiceMasterController(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public record ServiceRequest(@NotBlank @Size(max=30) String serviceCode,
  @NotBlank @Size(max=180) String serviceName,@NotBlank @Size(max=80) String category,
  UUID departmentId,@NotNull @DecimalMin("0.00") BigDecimal defaultRate,
  @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal gstRate){}
 @GetMapping public List<Map<String,Object>> list(){return jdbc.queryForList("""
  SELECT s.id,s.service_code AS "serviceCode",s.service_name AS "serviceName",s.category,
   s.department_id AS "departmentId",d.name AS department,s.default_rate AS "defaultRate",
   s.gst_rate AS "gstRate",s.active
  FROM service_master s LEFT JOIN departments d ON d.id=s.department_id
  ORDER BY s.active DESC,LOWER(s.service_name)
  """);}
 @PostMapping @PreAuthorize("hasRole('ADMINISTRATOR')") @Transactional public Map<String,Object> create(@Valid @RequestBody ServiceRequest r){
  String code=r.serviceCode().trim().toUpperCase(Locale.ROOT);
  if(r.departmentId()!=null && jdbc.queryForObject("SELECT COUNT(*) FROM departments WHERE id=? AND active=TRUE",Integer.class,r.departmentId())==0)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select an active department.");
  UUID id=UUID.randomUUID();
  try{jdbc.update("INSERT INTO service_master(id,service_code,service_name,category,department_id,default_rate,gst_rate,active) VALUES(?,?,?,?,?,?,?,TRUE)",
   id,code,r.serviceName().trim(),r.category().trim(),r.departmentId(),r.defaultRate(),r.gstRate());}
  catch(org.springframework.dao.DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Service code or name already exists.");}
  return jdbc.queryForMap("SELECT s.id,s.service_code AS \"serviceCode\",s.service_name AS \"serviceName\",s.category,s.department_id AS \"departmentId\",d.name AS department,s.default_rate AS \"defaultRate\",s.gst_rate AS \"gstRate\",s.active FROM service_master s LEFT JOIN departments d ON d.id=s.department_id WHERE s.id=?",id);
 }
 @PatchMapping("/{id}/status") @PreAuthorize("hasRole('ADMINISTRATOR')") @Transactional public Map<String,Object> status(@PathVariable UUID id,@RequestBody Map<String,Boolean> body){
  Boolean active=body.get("active");if(active==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"active is required.");
  int n=jdbc.update("UPDATE service_master SET active=? WHERE id=?",active,id);
  if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Service not found.");
  return Map.of("id",id,"active",active);
 }
}