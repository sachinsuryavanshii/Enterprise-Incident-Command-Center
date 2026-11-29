package com.icc.majorincident.dto;

import java.util.List;

public record MajorIncidentDetailResponse(MajorIncidentResponse majorIncident, List<TimelineEntryResponse> timeline) {
}
