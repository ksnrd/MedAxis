package com.medaxis.op.repository;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.medaxis.op.entity.VisitStatusHistory;
public interface VisitStatusHistoryRepository extends JpaRepository<VisitStatusHistory, UUID> {}