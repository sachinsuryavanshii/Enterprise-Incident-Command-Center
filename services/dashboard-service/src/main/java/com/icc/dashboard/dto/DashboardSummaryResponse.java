package com.icc.dashboard.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record DashboardSummaryResponse(
        IncidentSummary incidents,
        MajorIncidentSummary majorIncidents,
        ProblemSummary problems,
        List<String> unavailable,
        LocalDateTime syncedAt) {

    public record IncidentSummary(long total, long open, long criticalOpen, long resolvedToday,
                                  Map<String, Long> byState, Map<Integer, Long> byPriority,
                                  LocalDateTime syncedAt) {
    }

    public record MajorIncidentSummary(long total, long active, Map<String, Long> byStatus,
                                       LocalDateTime syncedAt) {
    }

    public record ProblemSummary(long total, long open, long openActions, Map<String, Long> byStatus,
                                 LocalDateTime syncedAt) {
    }
}
