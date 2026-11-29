package com.icc.incident.dto;

import java.time.LocalDateTime;
import java.util.Map;

/** Caller-scoped dashboard aggregation computed by Spring Boot over live ServiceNow incidents. */
public record CallerSummaryResponse(
        long total,
        long openCount,
        long newCount,
        long myActiveCount,
        long resolvedCount,
        long highPriorityCount,
        Map<String, Long> byState,
        Map<Integer, Long> byPriority,
        LocalDateTime syncedAt) {
}
