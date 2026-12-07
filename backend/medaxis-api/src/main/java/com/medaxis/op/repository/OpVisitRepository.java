package com.medaxis.op.repository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.medaxis.op.entity.OpVisit;
public interface OpVisitRepository extends JpaRepository<OpVisit, UUID> {
    List<OpVisit> findTop500ByOrderByCreatedAtDesc();
}