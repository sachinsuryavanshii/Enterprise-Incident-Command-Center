package com.icc.majorincident.service;

import com.icc.common.audit.AuditService;
import com.icc.common.error.ConflictException;
import com.icc.common.error.NotFoundException;
import com.icc.common.jwt.JwtClaims;
import com.icc.common.page.PageResponse;
import com.icc.majorincident.client.IncidentClient;
import com.icc.majorincident.client.IncidentClient.IncidentDto;
import com.icc.majorincident.dto.DeclareMajorIncidentRequest;
import com.icc.majorincident.dto.InternalMajorIncidentResponse;
import com.icc.majorincident.dto.MajorIncidentDetailResponse;
import com.icc.majorincident.dto.MajorIncidentResponse;
import com.icc.majorincident.dto.MajorIncidentStatsResponse;
import com.icc.majorincident.dto.TimelineEntryResponse;
import com.icc.majorincident.entity.MajorIncidentSyncMapping;
import com.icc.majorincident.repository.MajorIncidentSyncMappingRepository;
import com.icc.majorincident.servicenow.ServiceNowMajorIncidentClient;
import com.icc.majorincident.servicenow.ServiceNowMajorIncidentClient.PagedMajorIncidents;
import com.icc.majorincident.servicenow.ServiceNowMajorIncidentClient.SnMajorIncident;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Orchestrates Major Incidents directly via ServiceNow (incident.u_major_* and sys_journal_field).
 * P1 eligibility and state progression rules (DECLARED -> MITIGATING -> RESOLVED -> CLOSED)
 * live exclusively in ServiceNow Business Rule 'ICC Major Incident Workflow'.
 */
@Service
public class MajorIncidentService {

    private static final DateTimeFormatter SN_LOCAL_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String DECLARED_OR_CLOSED_QUERY = "u_major_incident_stateINDECLARED,MITIGATING,RESOLVED,CLOSED";

    private final ServiceNowMajorIncidentClient snClient;
    private final MajorIncidentSyncMappingRepository mappingRepository;
    private final IncidentClient incidentClient;
    private final AuditService auditService;

    public MajorIncidentService(ServiceNowMajorIncidentClient snClient,
                                MajorIncidentSyncMappingRepository mappingRepository,
                                IncidentClient incidentClient,
                                AuditService auditService) {
        this.snClient = snClient;
        this.mappingRepository = mappingRepository;
        this.incidentClient = incidentClient;
        this.auditService = auditService;
    }

    @Transactional
    public MajorIncidentResponse declare(DeclareMajorIncidentRequest request, JwtClaims caller) {
        IncidentDto incident = incidentClient.get(request.incidentId().trim());
        if (incident.majorIncidentState() != null && !incident.majorIncidentState().isBlank()) {
            throw new ConflictException("Incident " + incident.number() + " already has an active Major Incident");
        }
        String commanderSysId = (request.commanderSysId() != null && !request.commanderSysId().isBlank())
                ? request.commanderSysId().trim()
                : caller.userSysId();

        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("u_major_incident_state", "DECLARED");
        patch.put("u_major_impact_summary", request.impactSummary().trim());
        patch.put("u_major_commander", commanderSysId);
        patch.put("u_major_declared_by", caller.userSysId());
        patch.put("work_notes", "[MI-TIMELINE][UPDATE] Declared: " + request.summary().trim());

        SnMajorIncident updated = snClient.patch(incident.snSysId(), patch);
        MajorIncidentSyncMapping mapping = recordSynced(updated, "icc");
        auditService.record(caller.userSysId(), "MAJOR_INCIDENT_DECLARED", "MAJOR_INCIDENT",
                updated.incidentNumber(), "Incident " + updated.incidentNumber());
        return toResponse(updated, mapping);
    }

    @Transactional
    public PageResponse<MajorIncidentResponse> list(String statusText, int page, int size) {
        StringBuilder q = new StringBuilder(DECLARED_OR_CLOSED_QUERY);
        if (statusText != null && !statusText.isBlank()) {
            String normalized = statusText.trim().toUpperCase();
            if ("PROPOSED".equals(normalized)) {
                return new PageResponse<>(List.of(), 0, page, size);
            }
            q.append("^u_major_incident_state=").append(normalized);
        }
        q.append("^ORDERBYDESCu_major_declared_at");

        PagedMajorIncidents result = snClient.query(q.toString(), page * size, size);
        List<String> sysIds = result.items().stream().map(SnMajorIncident::sysId).toList();
        Map<String, MajorIncidentSyncMapping> mappings = mappingRepository.findBySnSysIdIn(sysIds).stream()
                .collect(Collectors.toMap(MajorIncidentSyncMapping::getSnSysId, Function.identity(), (a, b) -> a));

        List<MajorIncidentResponse> items = result.items().stream()
                .map(r -> {
                    MajorIncidentSyncMapping m = mappings.get(r.sysId());
                    if (m == null) {
                        m = recordSynced(r, "servicenow");
                    }
                    return toResponse(r, m);
                })
                .toList();
        return new PageResponse<>(items, result.totalCount(), page, size);
    }

    @Transactional
    public MajorIncidentDetailResponse get(String sysIdOrNumber) {
        SnMajorIncident mi = snClient.fetch(sysIdOrNumber);
        if (mi.miStatus() == null || mi.miStatus().isBlank() || "PROPOSED".equalsIgnoreCase(mi.miStatus())) {
            throw new NotFoundException("Major incident", sysIdOrNumber);
        }
        MajorIncidentSyncMapping mapping = recordSynced(mi, "servicenow");
        List<TimelineEntryResponse> timeline = snClient.fetchTimeline(mi.sysId()).stream()
                .map(t -> new TimelineEntryResponse(t.sysId(), t.entryType(), t.text(), t.authorName(),
                        "servicenow", parseSnUtc(t.createdOn())))
                .toList();
        return new MajorIncidentDetailResponse(toResponse(mi, mapping), timeline);
    }

    @Transactional
    public TimelineEntryResponse addTimelineEntry(String sysIdOrNumber, String text, JwtClaims caller) {
        SnMajorIncident existing = snClient.fetch(sysIdOrNumber);
        if ("CLOSED".equalsIgnoreCase(existing.miStatus())) {
            throw new ConflictException("Major incident " + existing.incidentNumber() + " is CLOSED");
        }
        String trimmed = text.trim();
        snClient.patch(existing.sysId(), Map.of("work_notes", "[MI-TIMELINE][UPDATE] " + trimmed));
        recordSynced(existing, "icc");
        auditService.record(caller.userSysId(), "TIMELINE_ENTRY_ADDED", "MAJOR_INCIDENT",
                existing.incidentNumber(), trimmed);
        String author = caller.fullName() != null && !caller.fullName().isBlank() ? caller.fullName() : caller.email();
        return new TimelineEntryResponse(existing.sysId() + "-" + System.currentTimeMillis(),
                "UPDATE", trimmed, author, "icc", LocalDateTime.now());
    }

    @Transactional
    public MajorIncidentResponse changeStatus(String sysIdOrNumber, String requestedStatus, JwtClaims caller) {
        SnMajorIncident existing = snClient.fetch(sysIdOrNumber);
        String target = requestedStatus.trim().toUpperCase();
        SnMajorIncident updated = snClient.patch(existing.sysId(), Map.of("u_major_incident_state", target));
        MajorIncidentSyncMapping mapping = recordSynced(updated, "icc");
        auditService.record(caller.userSysId(), "MAJOR_INCIDENT_STATUS_CHANGED", "MAJOR_INCIDENT",
                updated.incidentNumber(), existing.miStatus() + " to " + target);
        return toResponse(updated, mapping);
    }

    @Transactional
    public MajorIncidentResponse syncFromServiceNow(String sysIdOrNumber, String actorSysId) {
        SnMajorIncident mi = snClient.fetch(sysIdOrNumber);
        if (mi.miStatus() == null || mi.miStatus().isBlank() || "PROPOSED".equalsIgnoreCase(mi.miStatus())) {
            throw new ConflictException("Incident " + mi.incidentNumber() + " is not an approved Major Incident yet");
        }
        MajorIncidentSyncMapping mapping = recordSynced(mi, "icc");
        String actor = (actorSysId != null && !actorSysId.isBlank()) ? actorSysId.trim() : "system";
        auditService.record(actor, "MAJOR_INCIDENT_DECLARED", "MAJOR_INCIDENT",
                mi.incidentNumber(), "Major Incident " + mi.majorIncidentNumber() + " approved & synced");
        return toResponse(mi, mapping);
    }

    public InternalMajorIncidentResponse getInternal(String sysIdOrNumber) {
        SnMajorIncident mi = snClient.fetch(sysIdOrNumber);
        return new InternalMajorIncidentResponse(mi.sysId(), mi.incidentNumber(), mi.majorIncidentNumber(),
                mi.summary(), mi.miStatus());
    }

    public MajorIncidentStatsResponse stats() {
        PagedMajorIncidents result = snClient.query(DECLARED_OR_CLOSED_QUERY, 0, 200);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        long active = 0;
        for (SnMajorIncident item : result.items()) {
            String st = item.miStatus().isBlank() ? "UNKNOWN" : item.miStatus().toUpperCase();
            byStatus.merge(st, 1L, Long::sum);
            if ("DECLARED".equals(st) || "MITIGATING".equals(st)) {
                active++;
            }
        }
        return new MajorIncidentStatsResponse(result.totalCount(), active, byStatus, LocalDateTime.now());
    }

    private MajorIncidentSyncMapping recordSynced(SnMajorIncident remote, String source) {
        MajorIncidentSyncMapping mapping = mappingRepository.findBySnSysId(remote.sysId())
                .orElseGet(() -> new MajorIncidentSyncMapping(remote.incidentNumber(), remote.sysId(), source, remote.updatedOn()));
        mapping.setIncidentNumber(remote.incidentNumber());
        mapping.setSyncStatus("SYNCED");
        mapping.setSyncSource(source);
        mapping.setLastSyncedAt(LocalDateTime.now());
        mapping.setUpdatedAt(LocalDateTime.now());
        if (!remote.updatedOn().isBlank()) {
            mapping.setSnUpdatedOn(remote.updatedOn());
        }
        return mappingRepository.save(mapping);
    }

    private static MajorIncidentResponse toResponse(SnMajorIncident r, MajorIncidentSyncMapping mapping) {
        String st = r.miStatus().toUpperCase();
        List<String> allowedNext = switch (st) {
            case "DECLARED" -> List.of("MITIGATING");
            case "MITIGATING" -> List.of("RESOLVED");
            case "RESOLVED" -> List.of("CLOSED");
            default -> List.of();
        };
        return new MajorIncidentResponse(
                r.sysId(),
                r.incidentNumber(),
                r.majorIncidentNumber(),
                r.sysId(),
                r.summary(),
                r.impactSummary(),
                r.commanderSysId(),
                r.commanderName(),
                st,
                r.incidentStateLabel(),
                r.proposedBySysId(),
                r.proposedByName(),
                r.proposedAt().isBlank() ? null : parseSnUtc(r.proposedAt()),
                r.proposalReason(),
                r.declaredBySysId(),
                r.declaredByName(),
                parseSnUtc(r.declaredAt()),
                r.resolvedAt().isBlank() ? null : parseSnUtc(r.resolvedAt()),
                r.closedAt().isBlank() ? null : parseSnUtc(r.closedAt()),
                mapping != null ? mapping.getSyncStatus() : "SYNCED",
                mapping != null ? mapping.getSyncSource() : "servicenow",
                mapping != null ? mapping.getLastSyncedAt() : LocalDateTime.now(),
                allowedNext);
    }

    private static LocalDateTime parseSnUtc(String snTimestamp) {
        if (snTimestamp == null || snTimestamp.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return LocalDateTime.parse(snTimestamp.trim(), SN_LOCAL_UTC)
                    .atOffset(ZoneOffset.UTC)
                    .atZoneSameInstant(ZoneId.systemDefault())
                    .toLocalDateTime();
        } catch (Exception ignored) {
            return LocalDateTime.now();
        }
    }
}
