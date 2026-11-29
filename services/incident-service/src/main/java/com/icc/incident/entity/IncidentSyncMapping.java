package com.icc.incident.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Guideline 5 MySQL-only metadata: maps canonical INC number <-> ServiceNow sys_id
 * and tracks two-way synchronization state, timestamps, and error counts.
 */
@Entity
@Table(name = "incident_sync_mapping")
public class IncidentSyncMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String incidentNumber;

    @Column(nullable = false, unique = true, length = 64)
    private String snSysId;

    @Column(nullable = false, length = 20)
    private String syncStatus = "SYNCED";

    @Column(nullable = false, length = 20)
    private String syncSource = "icc";

    private LocalDateTime lastSyncedAt;

    @Column(length = 32)
    private String snUpdatedOn;

    @Column(length = 500)
    private String syncError;

    private int syncRetryCount;

    @Column(length = 64)
    private String correlationId;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected IncidentSyncMapping() {
    }

    public IncidentSyncMapping(String incidentNumber, String snSysId, String syncStatus,
                               String syncSource, LocalDateTime lastSyncedAt, String snUpdatedOn,
                               String correlationId) {
        this.incidentNumber = incidentNumber;
        this.snSysId = snSysId;
        this.syncStatus = syncStatus;
        this.syncSource = syncSource;
        this.lastSyncedAt = lastSyncedAt;
        this.snUpdatedOn = snUpdatedOn;
        this.correlationId = correlationId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getIncidentNumber() {
        return incidentNumber;
    }

    public void setIncidentNumber(String incidentNumber) {
        this.incidentNumber = incidentNumber;
    }

    public String getSnSysId() {
        return snSysId;
    }

    public void setSnSysId(String snSysId) {
        this.snSysId = snSysId;
    }

    public String getSyncStatus() {
        return syncStatus;
    }

    public void setSyncStatus(String syncStatus) {
        this.syncStatus = syncStatus;
    }

    public String getSyncSource() {
        return syncSource;
    }

    public void setSyncSource(String syncSource) {
        this.syncSource = syncSource;
    }

    public LocalDateTime getLastSyncedAt() {
        return lastSyncedAt;
    }

    public void setLastSyncedAt(LocalDateTime lastSyncedAt) {
        this.lastSyncedAt = lastSyncedAt;
    }

    public String getSnUpdatedOn() {
        return snUpdatedOn;
    }

    public void setSnUpdatedOn(String snUpdatedOn) {
        this.snUpdatedOn = snUpdatedOn;
    }

    public String getSyncError() {
        return syncError;
    }

    public void setSyncError(String syncError) {
        this.syncError = syncError;
    }

    public int getSyncRetryCount() {
        return syncRetryCount;
    }

    public void setSyncRetryCount(int syncRetryCount) {
        this.syncRetryCount = syncRetryCount;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
