package com.icc.incident.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectMajorProposalRequest(
        @NotBlank(message = "Rejection comment is required")
        @Size(max = 1000, message = "Rejection comment must be at most 1000 characters")
        String comment) {
}
