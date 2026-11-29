package com.icc.incident.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Every field is optional; ServiceNow workflows validate state transitions and recalculate priority. */
public record UpdateIncidentRequest(
        String category,
        @Size(max = 120) String subcategory,
        @Min(1) @Max(3) Integer impact,
        @Min(1) @Max(3) Integer urgency,
        @Size(min = 1, max = 4000) String description,
        String state,
        String assignedGroupSysId,
        String assignedToSysId,
        @Size(max = 80) String resolutionCode,
        @Size(max = 4000) String resolutionNotes) {
}
