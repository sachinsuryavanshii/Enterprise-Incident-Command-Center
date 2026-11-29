package com.icc.incident.dto;

import jakarta.validation.constraints.Size;

public record ApproveMajorProposalRequest(
        @Size(max = 1000, message = "Comment must be at most 1000 characters") String comment,
        String commanderSysId) {
}
