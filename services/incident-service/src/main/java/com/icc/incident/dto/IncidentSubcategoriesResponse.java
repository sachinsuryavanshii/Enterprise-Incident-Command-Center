package com.icc.incident.dto;

import com.icc.incident.dto.IncidentMetadataResponse.ChoiceOption;

import java.util.List;

public record IncidentSubcategoriesResponse(
        String category,
        boolean required,
        List<ChoiceOption> subcategories) {
}
