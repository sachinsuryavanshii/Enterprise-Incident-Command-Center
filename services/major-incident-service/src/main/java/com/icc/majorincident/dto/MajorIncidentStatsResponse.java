package com.icc.majorincident.dto;

import java.time.LocalDateTime;
import java.util.Map;

public record MajorIncidentStatsResponse(
        long total,
        long active,
        Map<String, Long> byStatus,
        LocalDateTime syncedAt) {
}
