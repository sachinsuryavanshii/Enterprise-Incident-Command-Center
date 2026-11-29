package com.icc.majorincident.dto;

import java.time.LocalDateTime;
import java.util.List;

public record MajorIncidentResponse(
        String id,
        String incidentNumber,
        String majorIncidentNumber,
        String incidentSysId,
        String summary,
        String impactSummary,
        String commanderSysId,
        String commanderName,
        String status,
        String incidentState,
        String proposedBySysId,
        String proposedByName,
        LocalDateTime proposedAt,
        String proposalReason,
        String declaredBySysId,
        String declaredByName,
        LocalDateTime declaredAt,
        LocalDateTime resolvedAt,
        LocalDateTime closedAt,
        String syncStatus,
        String syncSource,
        LocalDateTime lastSyncedAt,
        List<String> allowedNextStatuses) {
}
