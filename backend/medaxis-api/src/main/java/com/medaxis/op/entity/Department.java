package com.medaxis.op.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "departments")
public class Department {
    @Id private UUID id;
    @Column(nullable = false, unique = true) private String code;
    @Column(nullable = false, unique = true) private String name;
    @Column(nullable = false) private boolean active;
    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
}