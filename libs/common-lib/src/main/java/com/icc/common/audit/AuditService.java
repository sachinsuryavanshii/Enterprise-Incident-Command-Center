package com.icc.common.audit;

import com.icc.common.correlation.CorrelationIds;
import com.icc.common.jwt.JwtClaims;
import com.icc.common.page.PageResponse;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shared MySQL application audit log helper referencing ServiceNow user sys_ids and ticket numbers/sys_ids.
 */
public class AuditService {

    private static final int MAX_DETAILS = 500;

    private final AuditEventRepository repository;

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    public void record(String action, String entityType, String entityRef, String details) {
        record(currentUserSysId(), action, entityType, entityRef, details);
    }

    public void record(String actorSysId, String action, String entityType, String entityRef, String details) {
        String shortDetails = details != null && details.length() > MAX_DETAILS
                ? details.substring(0, MAX_DETAILS)
                : details;
        repository.save(new AuditEvent(actorSysId, action, entityType, entityRef, shortDetails,
                MDC.get(CorrelationIds.MDC_KEY)));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEventResponse> list(int page, int size) {
        Page<AuditEvent> result = repository.findAllByOrderByIdDesc(PageRequest.of(page, size));
        return new PageResponse<>(
                result.getContent().stream().map(AuditService::toResponse).toList(),
                result.getTotalElements(), result.getNumber(), result.getSize());
    }

    private static AuditEventResponse toResponse(AuditEvent e) {
        return new AuditEventResponse(e.getId(), e.getActorSysId(), e.getAction(), e.getEntityType(),
                e.getEntityRef(), e.getDetails(), e.getCorrelationId(), e.getCreatedAt());
    }

    private static String currentUserSysId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof JwtClaims claims) {
            return claims.userSysId();
        }
        return null;
    }
}
