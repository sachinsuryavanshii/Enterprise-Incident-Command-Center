package com.icc.dashboard.dto;

import java.time.LocalDate;
import java.util.List;

/** Incidents created and resolved per day, oldest first. */
public record TrendsResponse(int days, List<DailyCount> daily) {

    public record DailyCount(LocalDate date, long created, long resolved) {
    }
}
