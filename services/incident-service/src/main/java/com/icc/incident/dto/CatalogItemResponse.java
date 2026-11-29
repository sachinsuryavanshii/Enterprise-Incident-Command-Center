package com.icc.incident.dto;

public record CatalogItemResponse(
        String id,
        String title,
        String summary,
        String category,
        String snTable,
        String itemType) {
}
