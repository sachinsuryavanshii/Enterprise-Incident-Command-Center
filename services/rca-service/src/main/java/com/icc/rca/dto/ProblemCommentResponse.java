package com.icc.rca.dto;

import java.time.LocalDateTime;

public record ProblemCommentResponse(
        String id,
        String type,
        String body,
        String authorName,
        String source,
        LocalDateTime createdAt) {
}
