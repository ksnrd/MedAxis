package com.medaxis.patient.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.medaxis.patient.entity.Patient;

public interface PatientRepository extends JpaRepository<Patient, UUID> {
    List<Patient> findAllByOrderByCreatedAtDesc();

    @Query("""
        select p from Patient p
        where lower(p.mrn) like lower(concat('%', :term, '%'))
           or lower(p.firstName) like lower(concat('%', :term, '%'))
           or lower(p.middleName) like lower(concat('%', :term, '%'))
           or lower(p.lastName) like lower(concat('%', :term, '%'))
           or p.mobile like concat('%', :term, '%')
        order by p.createdAt desc
        """)
    List<Patient> search(@Param("term") String term);
}
