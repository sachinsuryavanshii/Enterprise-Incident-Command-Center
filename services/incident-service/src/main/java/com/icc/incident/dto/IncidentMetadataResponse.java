package com.icc.incident.dto;

import java.util.List;

public record IncidentMetadataResponse(
        List<ChoiceOption> categories,
        List<ChoiceOption> states,
        List<ChoiceOption> closeCodes,
        boolean subcategoryRequired) {

    public record ChoiceOption(String value, String label) {
    }
}
