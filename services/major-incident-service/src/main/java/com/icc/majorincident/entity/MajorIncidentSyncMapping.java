package com.icc.majorincident.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "major_incident_sync_mapping")
public class MajorIncidentSyncMapping {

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

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected MajorIncidentSyncMapping() {
    }

    public MajorIncidentSyncMapping(String incidentNumber, String snSysId, String syncSource, String snUpdatedOn) {
        this.incidentNumber = incidentNumber;
        this.snSysId = snSysId;
        this.syncStatus = "SYNCED";
        this.syncSource = syncSource;
        this.lastSyncedAt = LocalDateTime.now();
        this.snUpdatedOn = snUpdatedOn;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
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

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
