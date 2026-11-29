package com.icc.rca.dto;

import java.time.LocalDateTime;
import java.util.Map;

public record ProblemStatsResponse(
        long total,
        long open,
        long openActions,
        Map<String, Long> byStatus,
        LocalDateTime syncedAt) {
}
