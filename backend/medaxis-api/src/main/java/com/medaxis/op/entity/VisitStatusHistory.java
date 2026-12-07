package com.medaxis.op.entity;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "visit_status_history")
public class VisitStatusHistory {
    @Id private UUID id;
    @Column(name="op_visit_id", nullable=false) private UUID opVisitId;
    @Column(name="old_status") private String oldStatus;
    @Column(name="new_status", nullable=false) private String newStatus;
    @Column(name="changed_at", nullable=false) private Instant changedAt;
    protected VisitStatusHistory() {}
    public VisitStatusHistory(UUID opVisitId, String oldStatus, String newStatus) {
        this.opVisitId=opVisitId; this.oldStatus=oldStatus; this.newStatus=newStatus;
    }
    @PrePersist void onCreate(){if(id==null)id=UUID.randomUUID();if(changedAt==null)changedAt=Instant.now();}
}