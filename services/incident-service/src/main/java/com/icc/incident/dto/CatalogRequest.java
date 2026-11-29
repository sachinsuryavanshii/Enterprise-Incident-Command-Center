package com.icc.incident.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record CatalogRequest(
        @NotBlank @Size(max = 160) String shortDescription,
        @NotBlank @Size(max = 4000) String details,
        String category,
        @Size(max = 120) String subcategory,
        @Min(1) @Max(3) Integer impact,
        @Min(1) @Max(3) Integer urgency,
        Map<String, String> variables) {
}
