package com.icc.incident.servicenow;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icc.common.audit.AuditService;
import com.icc.common.correlation.CorrelationIds;
import com.icc.incident.entity.IncidentSyncMapping;
import com.icc.incident.entity.SyncCursor;
import com.icc.incident.entity.SyncErrorLog;
import com.icc.incident.repository.IncidentSyncMappingRepository;
import com.icc.incident.repository.SyncCursorRepository;
import com.icc.incident.repository.SyncErrorLogRepository;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowRemoteIncident;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowSyncCycleResponse;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowWebhookPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Maintains MySQL sync mappings (incident_number <-> sn_sys_id), sync cursors,
 * loop-prevention state (sync_source + sn_updated_on + last_synced_at),
 * webhook handling, polling fallback on sys_updated_on, and retry error logs.
 */
@Service
public class ServiceNowSyncService {

    private static final Logger log = LoggerFactory.getLogger(ServiceNowSyncService.class);

    public static final String SYNC_SYNCED = "SYNCED";
    public static final String SYNC_FAILED = "SYNC_FAILED";
    public static final String SOURCE_ICC = "icc";
    public static final String SOURCE_SERVICENOW = "servicenow";

    private static final String POLL_CURSOR_KEY = "incident_sys_updated_on";
    private static final DateTimeFormatter SN_UTC_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private final ServiceNowProperties properties;
    private final ServiceNowClient client;
    private final AuditService auditService;
    private final IncidentSyncMappingRepository mappingRepository;
    private final SyncCursorRepository cursorRepository;
    private final SyncErrorLogRepository errorLogRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ServiceNowSyncService(ServiceNowProperties properties,
                                 ServiceNowClient client,
                                 AuditService auditService,
                                 IncidentSyncMappingRepository mappingRepository,
                                 SyncCursorRepository cursorRepository,
                                 SyncErrorLogRepository errorLogRepository) {
        this.properties = properties;
        this.client = client;
        this.auditService = auditService;
        this.mappingRepository = mappingRepository;
        this.cursorRepository = cursorRepository;
        this.errorLogRepository = errorLogRepository;
    }

    @Transactional
    public IncidentSyncMapping recordSynced(ServiceNowRemoteIncident remote, String source, String actorSysId, String action) {
        IncidentSyncMapping mapping = mappingRepository.findBySnSysId(remote.sysId())
                .or(() -> remote.number().isBlank() ? Optional.empty() : mappingRepository.findByIncidentNumber(remote.number()))
                .orElseGet(() -> new IncidentSyncMapping(
                        remote.number(), remote.sysId(), SYNC_SYNCED, source,
                        LocalDateTime.now(), remote.updatedOn(), MDC.get(CorrelationIds.MDC_KEY)));

        if (!remote.number().isBlank()) {
            mapping.setIncidentNumber(remote.number());
        }
        mapping.setSnSysId(remote.sysId());
        mapping.setSyncStatus(SYNC_SYNCED);
        mapping.setSyncSource(source);
        mapping.setSyncError(null);
        mapping.setSyncRetryCount(0);
        mapping.setLastSyncedAt(LocalDateTime.now());
        mapping.setUpdatedAt(LocalDateTime.now());
        if (!remote.updatedOn().isBlank()) {
            mapping.setSnUpdatedOn(remote.updatedOn());
        }
        mapping.setCorrelationId(MDC.get(CorrelationIds.MDC_KEY));
        IncidentSyncMapping saved = mappingRepository.save(mapping);

        if (action != null) {
            String sub = remote.subcategory() != null && !remote.subcategory().isBlank()
                    ? remote.subcategory() : "none";
            auditService.record(actorSysId, action, "INCIDENT", saved.getIncidentNumber(),
                    "sn_sys_id=" + saved.getSnSysId() + ", category=" + remote.categoryValue()
                            + ", subcategory=" + sub + ", source=" + source);
        }
        return saved;
    }

    @Transactional
    public void recordSyncFailure(String incidentNumber, String snSysId, String operation,
                                  Map<String, Object> payload, Exception ex, String actorSysId) {
        String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        String shortDetail = detail.length() > 450 ? detail.substring(0, 450) : detail;
        if (snSysId != null && !snSysId.isBlank()) {
            mappingRepository.findBySnSysId(snSysId).ifPresent(m -> {
                m.setSyncStatus(SYNC_FAILED);
                m.setSyncError(shortDetail);
                m.setSyncRetryCount(m.getSyncRetryCount() + 1);
                m.setUpdatedAt(LocalDateTime.now());
                mappingRepository.save(m);
            });
        }
        String payloadJson = serializeQuietly(payload);
        errorLogRepository.save(new SyncErrorLog("INCIDENT", incidentNumber, snSysId, operation, payloadJson, detail));
        auditService.record(actorSysId, "SERVICENOW_SYNC_FAILED", "INCIDENT",
                incidentNumber != null ? incidentNumber : snSysId, shortDetail);
    }

    @Transactional
    public ServiceNowRemoteIncident processWebhook(ServiceNowWebhookPayload payload) {
        if (payload == null) {
            throw new IllegalArgumentException("Webhook payload is required");
        }
        String sysIdOrNum = (payload.sysId() != null && !payload.sysId().isBlank())
                ? payload.sysId().trim() : (payload.number() != null ? payload.number().trim() : "");
        if (sysIdOrNum.isBlank()) {
            throw new IllegalArgumentException("Webhook payload must include sys_id or number");
        }

        ServiceNowRemoteIncident remote = client.fetchIncident(sysIdOrNum);
        Optional<IncidentSyncMapping> existingOpt = mappingRepository.findBySnSysId(remote.sysId());
        if (existingOpt.isPresent() && isOutboundEcho(existingOpt.get(), remote)) {
            IncidentSyncMapping existing = existingOpt.get();
            existing.setLastSyncedAt(LocalDateTime.now());
            mappingRepository.save(existing);
            return remote;
        }

        recordSynced(remote, SOURCE_SERVICENOW, null, "SERVICENOW_WEBHOOK_SYNCED");
        return remote;
    }

    @Transactional
    public ServiceNowSyncCycleResponse pollUpdatesAndRetry() {
        if (!properties.isEnabled() || properties.isMockMode()) {
            return new ServiceNowSyncCycleResponse(0, 0, 0, 0, List.of());
        }

        SyncCursor cursor = cursorRepository.findById(POLL_CURSOR_KEY)
                .orElseGet(() -> cursorRepository.save(
                        new SyncCursor(POLL_CURSOR_KEY, SN_UTC_FORMAT.format(Instant.now().minusSeconds(60)))));

        String sinceUtc = cursor.getCursorValue();
        List<ServiceNowRemoteIncident> remoteUpdates = client.fetchUpdatedIncidentsSince(sinceUtc, 50);

        int updated = 0;
        int created = 0;
        List<String> syncedNumbers = new ArrayList<>();
        String maxUpdatedOn = sinceUtc;

        for (ServiceNowRemoteIncident remote : remoteUpdates) {
            if (!remote.updatedOn().isBlank() && remote.updatedOn().compareTo(maxUpdatedOn) > 0) {
                maxUpdatedOn = remote.updatedOn();
            }
            if (remote.sysId().isBlank()) {
                continue;
            }
            Optional<IncidentSyncMapping> existingOpt = mappingRepository.findBySnSysId(remote.sysId());
            if (existingOpt.isPresent()) {
                IncidentSyncMapping existing = existingOpt.get();
                if (isOutboundEcho(existing, remote)) {
                    continue;
                }
                recordSynced(remote, SOURCE_SERVICENOW, null, "SERVICENOW_POLLED");
                updated++;
                syncedNumbers.add(remote.number());
            } else {
                recordSynced(remote, SOURCE_SERVICENOW, null, "SERVICENOW_POLLED_CREATE");
                created++;
                syncedNumbers.add(remote.number());
            }
        }

        if (!maxUpdatedOn.equals(sinceUtc)) {
            cursor.updateValue(maxUpdatedOn);
            cursorRepository.save(cursor);
        }

        int retried = retryFailedSyncs();
        return new ServiceNowSyncCycleResponse(remoteUpdates.size(), updated, created, retried, syncedNumbers);
    }

    @Transactional
    public int retryFailedSyncs() {
        if (!properties.isEnabled() || properties.isMockMode()) {
            return 0;
        }
        int retried = 0;
        List<SyncErrorLog> pending = errorLogRepository
                .findByResolvedFalseAndRetryCountLessThanOrderByIdAsc(properties.getMaxRetries());
        for (SyncErrorLog err : pending) {
            try {
                if (err.getPayloadJson() == null || err.getPayloadJson().isBlank()) {
                    err.markResolved();
                    errorLogRepository.save(err);
                    continue;
                }
                Map<String, Object> payload = objectMapper.readValue(
                        err.getPayloadJson(), new TypeReference<>() {});
                ServiceNowRemoteIncident result = (err.getSnSysId() == null || err.getSnSysId().isBlank())
                        ? client.createIncident(payload)
                        : client.patchIncident(err.getSnSysId(), payload);
                recordSynced(result, SOURCE_ICC, null, "SERVICENOW_RETRY_SYNCED");
                err.markResolved();
                errorLogRepository.save(err);
                retried++;
            } catch (Exception ex) {
                log.warn("Retry {} failed for {}: {}", err.getId(), err.getIncidentNumber(), ex.getMessage());
                err.markAttemptFailed(ex.getMessage());
                errorLogRepository.save(err);
            }
        }
        return retried;
    }

    public List<SyncErrorLog> listOpenErrors() {
        return errorLogRepository.findByResolvedFalseAndRetryCountLessThanOrderByIdAsc(100);
    }

    private boolean isOutboundEcho(IncidentSyncMapping existing, ServiceNowRemoteIncident remote) {
        if (!SOURCE_ICC.equalsIgnoreCase(existing.getSyncSource())) {
            return false;
        }
        return existing.getSnUpdatedOn() != null
                && !existing.getSnUpdatedOn().isBlank()
                && existing.getSnUpdatedOn().equals(remote.updatedOn());
    }

    private String serializeQuietly(Map<String, Object> payload) {
        if (payload == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ignored) {
            return null;
        }
    }
}
