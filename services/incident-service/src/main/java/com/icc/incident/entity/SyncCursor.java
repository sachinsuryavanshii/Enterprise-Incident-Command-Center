package com.icc.incident.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "sync_cursor")
public class SyncCursor {

    @Id
    private String cursorKey;

    private String cursorValue;
    private LocalDateTime updatedAt;

    protected SyncCursor() {
    }

    public SyncCursor(String cursorKey, String cursorValue) {
        this.cursorKey = cursorKey;
        this.cursorValue = cursorValue;
        this.updatedAt = LocalDateTime.now();
    }

    public String getCursorKey() {
        return cursorKey;
    }

    public String getCursorValue() {
        return cursorValue;
    }

    public void updateValue(String cursorValue) {
        this.cursorValue = cursorValue;
        this.updatedAt = LocalDateTime.now();
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
