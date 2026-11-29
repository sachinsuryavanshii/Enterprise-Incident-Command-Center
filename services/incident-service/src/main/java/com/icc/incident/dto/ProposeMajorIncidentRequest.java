package com.icc.incident.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProposeMajorIncidentRequest(
        @NotBlank(message = "Justification / business impact reason is required")
        @Size(max = 1000, message = "Justification must be at most 1000 characters")
        String reason) {
}
