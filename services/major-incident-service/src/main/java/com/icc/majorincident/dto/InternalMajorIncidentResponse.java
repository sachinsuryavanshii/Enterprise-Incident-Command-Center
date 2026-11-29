package com.icc.majorincident.dto;

public record InternalMajorIncidentResponse(
        String snSysId,
        String incidentNumber,
        String majorIncidentNumber,
        String summary,
        String status) {
}
