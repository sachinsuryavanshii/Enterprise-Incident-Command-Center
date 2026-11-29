package com.icc.incident.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "sync_error_log")
public class SyncErrorLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String entityType;

    @Column(length = 40)
    private String incidentNumber;

    @Column(length = 64)
    private String snSysId;

    @Column(nullable = false, length = 30)
    private String operation;

    @Column(columnDefinition = "TEXT")
    private String payloadJson;

    @Column(nullable = false, length = 1000)
    private String errorMessage;

    private int retryCount;
    private boolean resolved;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime lastAttemptAt = LocalDateTime.now();

    protected SyncErrorLog() {
    }

    public SyncErrorLog(String entityType, String incidentNumber, String snSysId,
                        String operation, String payloadJson, String errorMessage) {
        this.entityType = entityType;
        this.incidentNumber = incidentNumber;
        this.snSysId = snSysId;
        this.operation = operation;
        this.payloadJson = payloadJson;
        this.errorMessage = errorMessage;
        this.retryCount = 0;
        this.resolved = false;
        this.createdAt = LocalDateTime.now();
        this.lastAttemptAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getIncidentNumber() {
        return incidentNumber;
    }

    public String getSnSysId() {
        return snSysId;
    }

    public String getOperation() {
        return operation;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public boolean isResolved() {
        return resolved;
    }

    public void markAttemptFailed(String message) {
        this.retryCount += 1;
        this.lastAttemptAt = LocalDateTime.now();
        this.errorMessage = message == null ? "Sync retry failed"
                : (message.length() > 950 ? message.substring(0, 950) : message);
    }

    public void markResolved() {
        this.resolved = true;
        this.lastAttemptAt = LocalDateTime.now();
    }
}
