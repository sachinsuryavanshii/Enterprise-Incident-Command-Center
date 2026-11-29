package com.icc.incident.dto;

import java.util.List;

/** One incident with its comments. Employees receive only the COMMENT entries, never the work notes. */
public record IncidentDetailResponse(IncidentResponse incident, List<CommentResponse> comments) {
}
