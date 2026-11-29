package com.icc.rca.dto;

import com.icc.rca.dto.ProblemResponse.StatusChoice;

import java.util.List;

public record ProblemMetadataResponse(
        List<StatusChoice> problemStates,
        List<StatusChoice> actionStates,
        List<StatusChoice> rootCauseCategories) {
}
