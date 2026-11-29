package com.icc.common.audit;

import java.time.LocalDateTime;

public record AuditEventResponse(
        Long id,
        String actorSysId,
        String action,
        String entityType,
        String entityRef,
        String details,
        String correlationId,
        LocalDateTime createdAt) {
}
