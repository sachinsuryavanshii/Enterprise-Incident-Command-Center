package com.icc.majorincident.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Escalates an incident in ServiceNow; ServiceNow Business Rule enforces P1 eligibility
 * and sets commander/timestamp defaults.
 */
public record DeclareMajorIncidentRequest(
        @NotBlank String incidentId,
        @NotBlank @Size(max = 255) String summary,
        @NotBlank @Size(max = 4000) String impactSummary,
        String commanderSysId) {
}
