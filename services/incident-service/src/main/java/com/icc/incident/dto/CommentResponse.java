package com.icc.incident.dto;

import com.icc.incident.entity.CommentType;

import java.time.LocalDateTime;

public record CommentResponse(
        String id,
        String incidentNumber,
        CommentType type,
        String body,
        String authorSysId,
        String authorName,
        String source,
        String snCommentSysId,
        String syncStatus,
        LocalDateTime createdAt) {
}
