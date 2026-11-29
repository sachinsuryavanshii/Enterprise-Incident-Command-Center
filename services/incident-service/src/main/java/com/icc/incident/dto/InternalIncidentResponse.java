package com.icc.incident.dto;

public record InternalIncidentResponse(
        String snSysId,
        String number,
        String shortDescription,
        String description,
        String category,
        String subcategory,
        String subcategoryLabel,
        int priority,
        String state,
        String stateLabel,
        String reporterSysId,
        String assignedGroupSysId,
        String assignedToSysId,
        String majorIncidentState,
        String majorIncidentNumber,
        String linkedProblemSysId) {
}
