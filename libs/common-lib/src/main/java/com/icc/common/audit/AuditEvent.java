package com.icc.common.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Application-specific audit trail stored in MySQL. Uses ServiceNow sys_ids/numbers as references.
 */
@Entity
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String actorSysId;
    private String action;
    private String entityType;
    private String entityRef;
    private String details;
    private String correlationId;

    @Column(insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AuditEvent() {
    }

    public AuditEvent(String actorSysId, String action, String entityType, String entityRef,
                      String details, String correlationId) {
        this.actorSysId = actorSysId;
        this.action = action;
        this.entityType = entityType;
        this.entityRef = entityRef;
        this.details = details;
        this.correlationId = correlationId;
    }

    public Long getId() {
        return id;
    }

    public String getActorSysId() {
        return actorSysId;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getEntityRef() {
        return entityRef;
    }

    public String getDetails() {
        return details;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
