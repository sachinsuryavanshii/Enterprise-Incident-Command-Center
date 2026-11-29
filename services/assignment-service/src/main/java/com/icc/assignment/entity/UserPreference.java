package com.icc.assignment.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_preference")
public class UserPreference {

    @Id
    private String userSysId;
    private String defaultDashboard;
    private int refreshIntervalSeconds = 10;
    private boolean compactMode;
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected UserPreference() {
    }

    public UserPreference(String userSysId, String defaultDashboard, int refreshIntervalSeconds, boolean compactMode) {
        this.userSysId = userSysId;
        this.defaultDashboard = defaultDashboard;
        this.refreshIntervalSeconds = refreshIntervalSeconds;
        this.compactMode = compactMode;
        this.updatedAt = LocalDateTime.now();
    }

    public String getUserSysId() {
        return userSysId;
    }

    public String getDefaultDashboard() {
        return defaultDashboard;
    }

    public int getRefreshIntervalSeconds() {
        return refreshIntervalSeconds;
    }

    public boolean isCompactMode() {
        return compactMode;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void update(String defaultDashboard, int refreshIntervalSeconds, boolean compactMode) {
        this.defaultDashboard = defaultDashboard;
        this.refreshIntervalSeconds = refreshIntervalSeconds;
        this.compactMode = compactMode;
        this.updatedAt = LocalDateTime.now();
    }
}
