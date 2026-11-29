package com.icc.assignment.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "app_setting")
public class AppSetting {

    @Id
    private String settingKey;
    private String settingValue;
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected AppSetting() {
    }

    public AppSetting(String settingKey, String settingValue) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
        this.updatedAt = LocalDateTime.now();
    }

    public String getSettingKey() {
        return settingKey;
    }

    public String getSettingValue() {
        return settingValue;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
