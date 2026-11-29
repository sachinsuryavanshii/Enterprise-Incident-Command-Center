package com.icc.incident.dto;

import java.time.LocalDateTime;
import java.util.List;

public record IncidentResponse(
        String id,
        String number,
        String shortDescription,
        String description,
        String category,
        String categoryValue,
        String subcategory,
        String subcategoryLabel,
        int impact,
        int urgency,
        int priority,
        String state,
        String stateLabel,
        String reporterSysId,
        String reporterName,
        String assignedGroupSysId,
        String assignedGroupName,
        String assignedToSysId,
        String assignedToName,
        String resolutionCode,
        String resolutionNotes,
        String majorIncidentState,
        String majorIncidentNumber,
        String majorProposedBySysId,
        String majorProposedByName,
        LocalDateTime majorProposedAt,
        String majorProposalReason,
        String majorRejectionReason,
        String majorReviewedBySysId,
        String majorReviewedByName,
        LocalDateTime majorReviewedAt,
        String linkedProblemSysId,
        String linkedProblemNumber,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime resolvedAt,
        LocalDateTime closedAt,
        String syncStatus,
        String syncSource,
        String syncError,
        String snSysId,
        LocalDateTime lastSyncedAt,
        List<SlaInfo> slas,
        List<String> allowedActions) {

    public record SlaInfo(
            String sysId,
            String slaName,
            String stage,
            String percentage,
            String plannedEndTime,
            boolean breached) {
    }
}
