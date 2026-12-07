package com.medaxis.op.repository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.medaxis.op.entity.Doctor;
public interface DoctorRepository extends JpaRepository<Doctor, UUID> {
    List<Doctor> findByActiveTrueOrderByNameAsc();
    List<Doctor> findByDepartmentIdAndActiveTrueOrderByNameAsc(UUID departmentId);
}