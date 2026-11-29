package com.icc.rca.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record ProblemResponse(
        String id,
        String number,
        String title,
        String description,
        String stateCode,
        String status,
        String rootCause,
        String rootCauseCategory,
        String workaround,
        String majorIncidentNumber,
        boolean majorProblem,
        String assignedToSysId,
        String assignedToName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime closedAt,
        String syncStatus,
        String syncSource,
        String snSysId,
        LocalDateTime lastSyncedAt,
        List<StatusChoice> nextStates) {

    public record StatusChoice(String value, String label) {
    }
}
