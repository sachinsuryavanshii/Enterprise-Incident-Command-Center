package com.icc.incident.dto;

import jakarta.validation.constraints.NotBlank;

public record MajorIncidentLinkRequest(
        @NotBlank String majorIncidentState,
        String commanderSysId,
        String impactSummary) {
}
