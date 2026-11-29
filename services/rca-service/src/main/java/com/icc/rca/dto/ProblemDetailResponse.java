package com.icc.rca.dto;

import java.util.List;

public record ProblemDetailResponse(
        ProblemResponse problem,
        List<LinkedIncidentSummary> incidents,
        List<ActionResponse> actions,
        List<ProblemCommentResponse> comments) {

    public record LinkedIncidentSummary(
            String snSysId,
            String number,
            String shortDescription,
            String state,
            String majorIncidentState,
            String majorIncidentNumber) {
    }
}
