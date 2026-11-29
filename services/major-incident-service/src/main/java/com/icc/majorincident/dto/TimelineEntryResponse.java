package com.icc.majorincident.dto;

import java.time.LocalDateTime;

public record TimelineEntryResponse(
        String id,
        String entryType,
        String text,
        String authorName,
        String source,
        LocalDateTime createdAt) {
}
