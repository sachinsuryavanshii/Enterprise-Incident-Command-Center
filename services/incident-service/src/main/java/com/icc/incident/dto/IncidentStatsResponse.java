package com.icc.incident.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record IncidentStatsResponse(
        long total,
        long open,
        long criticalOpen,
        long resolvedToday,
        Map<String, Long> byState,
        Map<Integer, Long> byPriority,
        List<DailyCount> daily,
        LocalDateTime syncedAt) {

    public record DailyCount(LocalDate date, long created, long resolved) {
    }
}
