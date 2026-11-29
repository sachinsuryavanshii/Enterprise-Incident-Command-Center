package com.icc.assignment.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.LocalDateTime;

public record UserPreferenceResponse(
        String userSysId,
        String defaultDashboard,
        int refreshIntervalSeconds,
        boolean compactMode,
        LocalDateTime updatedAt) {

    public record UpdatePreferenceRequest(
            String defaultDashboard,
            @Min(5) @Max(300) Integer refreshIntervalSeconds,
            Boolean compactMode) {
    }
}
