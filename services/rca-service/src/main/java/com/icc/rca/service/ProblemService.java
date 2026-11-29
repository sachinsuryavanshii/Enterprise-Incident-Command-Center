package com.icc.rca.service;

import com.icc.common.audit.AuditService;
import com.icc.common.error.BadRequestException;
import com.icc.common.error.ConflictException;
import com.icc.common.jwt.JwtClaims;
import com.icc.common.page.PageResponse;
import com.icc.rca.client.IncidentClient;
import com.icc.rca.client.IncidentClient.IncidentDto;
import com.icc.rca.client.MajorIncidentClient;
import com.icc.rca.dto.ActionResponse;
import com.icc.rca.dto.AddActionRequest;
import com.icc.rca.dto.CreateProblemRequest;
import com.icc.rca.dto.ProblemCommentRequest;
import com.icc.rca.dto.ProblemCommentResponse;
import com.icc.rca.dto.ProblemDetailResponse;
import com.icc.rca.dto.ProblemDetailResponse.LinkedIncidentSummary;
import com.icc.rca.dto.ProblemMetadataResponse;
import com.icc.rca.dto.ProblemResponse;
import com.icc.rca.dto.ProblemResponse.StatusChoice;
import com.icc.rca.dto.ProblemStatsResponse;
import com.icc.rca.dto.SaveRcaRequest;
import com.icc.rca.entity.ProblemSyncMapping;
import com.icc.rca.repository.ProblemSyncMappingRepository;
import com.icc.rca.servicenow.ServiceNowProblemClient;
import com.icc.rca.servicenow.ServiceNowProblemClient.PagedProblems;
import com.icc.rca.servicenow.ServiceNowProblemClient.SnProblemJournalEntry;
import com.icc.rca.servicenow.ServiceNowProblemClient.SnProblemRecord;
import com.icc.rca.servicenow.ServiceNowProblemClient.SnProblemTaskRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Orchestrates Problem & RCA records natively against ServiceNow problem and problem_task tables.
 * Workflow validation (state transitions, RCA completeness, open action closure guard) runs in ServiceNow.
 */
@Service
public class ProblemService {

    private static final DateTimeFormatter SN_LOCAL_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ServiceNowProblemClient snClient;
    private final ProblemSyncMappingRepository mappingRepository;
    private final IncidentClient incidentClient;
    private final MajorIncidentClient majorIncidentClient;
    private final AuditService auditService;

    public ProblemService(ServiceNowProblemClient snClient,
                          ProblemSyncMappingRepository mappingRepository,
                          IncidentClient incidentClient,
                          MajorIncidentClient majorIncidentClient,
                          AuditService auditService) {
        this.snClient = snClient;
        this.mappingRepository = mappingRepository;
        this.incidentClient = incidentClient;
        this.majorIncidentClient = majorIncidentClient;
        this.auditService = auditService;
    }

    @Transactional
    public ProblemResponse create(CreateProblemRequest request, JwtClaims caller) {
        List<IncidentDto> linkedIncidents = new ArrayList<>();
        for (String incRef : request.incidentIds()) {
            linkedIncidents.add(incidentClient.get(incRef.trim()));
        }
        String miNumber = null;
        if (request.majorIncidentId() != null && !request.majorIncidentId().isBlank()) {
            var mi = majorIncidentClient.get(request.majorIncidentId().trim());
            miNumber = (mi.majorIncidentNumber() != null && !mi.majorIncidentNumber().isBlank())
                    ? mi.majorIncidentNumber() : mi.incidentNumber();
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("short_description", request.title().trim());
        payload.put("description", request.description().trim());
        if (!linkedIncidents.isEmpty()) {
            payload.put("first_reported_by_task", linkedIncidents.get(0).snSysId());
        }
        if (miNumber != null) {
            payload.put("major_problem", true);
        }

        SnProblemRecord created = snClient.createProblem(payload);
        for (IncidentDto inc : linkedIncidents) {
            snClient.linkIncidentToProblem(inc.snSysId(), created.sysId());
        }

        ProblemSyncMapping mapping = recordSynced(created, "icc");
        auditService.record(caller.userSysId(), "PROBLEM_CREATED", "PROBLEM", created.number(),
                "Linked incidents=" + linkedIncidents.stream().map(IncidentDto::number).toList());
        return toResponse(created, mapping, miNumber, snClient.metadata().problemStates());
    }

    @Transactional
    public PageResponse<ProblemResponse> list(String statusText, int page, int size) {
        StringBuilder q = new StringBuilder("ORDERBYDESCsys_updated_on");
        if (statusText != null && !statusText.isBlank()) {
            q.insert(0, "state=" + ServiceNowProblemClient.toServiceNowProblemState(statusText) + "^");
        }
        PagedProblems result = snClient.queryProblems(q.toString(), page * size, size);
        List<String> sysIds = result.items().stream().map(SnProblemRecord::sysId).toList();
        Map<String, ProblemSyncMapping> mappings = mappingRepository.findBySnSysIdIn(sysIds).stream()
                .collect(Collectors.toMap(ProblemSyncMapping::getSnSysId, Function.identity(), (a, b) -> a));
        List<StatusChoice> stateChoices = snClient.metadata().problemStates();

        List<ProblemResponse> items = result.items().stream()
                .map(r -> {
                    ProblemSyncMapping m = mappings.get(r.sysId());
                    if (m == null) {
                        m = recordSynced(r, "servicenow");
                    }
                    return toResponse(r, m, null, stateChoices);
                })
                .toList();
        return new PageResponse<>(items, result.totalCount(), page, size);
    }

    @Transactional
    public ProblemDetailResponse get(String sysIdOrNumber) {
        SnProblemRecord problem = snClient.fetchProblem(sysIdOrNumber);
        ProblemSyncMapping mapping = recordSynced(problem, "servicenow");
        List<LinkedIncidentSummary> incidents = snClient.fetchLinkedIncidents(
                problem.sysId(), problem.firstReportedTaskSysId());
        List<ActionResponse> actions = snClient.fetchTasksForProblem(problem.sysId()).stream()
                .map(ProblemService::toActionResponse)
                .toList();
        List<ProblemCommentResponse> comments = snClient.fetchComments(problem.sysId()).stream()
                .map(ProblemService::toCommentResponse)
                .toList();
        String miNumber = incidents.stream()
                .map(LinkedIncidentSummary::majorIncidentNumber)
                .filter(s -> s != null && !s.isBlank())
                .findFirst()
                .orElse(null);
        return new ProblemDetailResponse(
                toResponse(problem, mapping, miNumber, snClient.metadata().problemStates()),
                incidents, actions, comments);
    }

    @Transactional
    public ProblemResponse saveRca(String sysIdOrNumber, SaveRcaRequest request, JwtClaims caller) {
        String rootCause = request.rootCause() != null ? request.rootCause().trim() : "";
        String category = request.rootCauseCategory() != null ? request.rootCauseCategory().trim() : "";
        if (rootCause.isBlank() || category.isBlank()) {
            throw new BadRequestException("Root cause analysis and category are required");
        }
        SnProblemRecord existing = snClient.fetchProblem(sysIdOrNumber);
        if ("107".equals(existing.stateCode()) || "Closed".equalsIgnoreCase(existing.stateLabel())) {
            throw new ConflictException("Closed Problems are final and RCA cannot be edited");
        }
        String workaround = request.workaround() != null ? request.workaround().trim() : "";
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("cause_notes", rootCause);
        patch.put("u_root_cause_category", category);
        patch.put("workaround", workaround);
        patch.put("fix_notes", workaround.isBlank() ? rootCause : workaround);
        patch.put("work_notes", "[RCA-SAVED] Saved by " + displayCaller(caller) + " | Category: " + category);

        SnProblemRecord updated = snClient.patchProblem(existing.sysId(), patch);
        ProblemSyncMapping mapping = recordSynced(updated, "icc");
        auditService.record(caller.userSysId(), "RCA_SAVED", "PROBLEM", updated.number(),
                "Category=" + category);
        return toResponse(updated, mapping, null, snClient.metadata().problemStates());
    }

    @Transactional
    public ProblemCommentResponse addComment(String sysIdOrNumber, ProblemCommentRequest request, JwtClaims caller) {
        String body = request.body() != null ? request.body().trim() : "";
        if (body.isBlank()) {
            throw new BadRequestException("Comment body is required");
        }
        SnProblemRecord existing = snClient.fetchProblem(sysIdOrNumber);
        if ("107".equals(existing.stateCode()) || "Closed".equalsIgnoreCase(existing.stateLabel())) {
            throw new ConflictException("Closed Problems are final and cannot accept comments");
        }
        boolean isWorkNote = "WORK_NOTE".equalsIgnoreCase(request.type());
        String author = displayCaller(caller);
        String snField = isWorkNote ? "WORK_NOTE" : "COMMENT";
        snClient.addComment(existing.sysId(), snField, "[" + author + "] " + body);
        recordSynced(existing, "icc");
        auditService.record(caller.userSysId(), "PROBLEM_COMMENT_ADDED", "PROBLEM", existing.number(),
                (isWorkNote ? "Work note: " : "Comment: ") + body);
        return new ProblemCommentResponse(existing.sysId() + "-" + System.currentTimeMillis(),
                snField, "[" + author + "] " + body, author, "icc", LocalDateTime.now());
    }

    @Transactional
    public ActionResponse addAction(String sysIdOrNumber, AddActionRequest request, JwtClaims caller) {
        SnProblemRecord problem = snClient.fetchProblem(sysIdOrNumber);
        if ("107".equals(problem.stateCode()) || "Closed".equalsIgnoreCase(problem.stateLabel())) {
            throw new ConflictException("Cannot add corrective actions to a Closed Problem");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("problem", problem.sysId());
        payload.put("short_description", request.description().trim());
        payload.put("description", request.description().trim());
        payload.put("assigned_to", request.ownerSysId().trim());
        payload.put("due_date", request.dueDate().toString());
        SnProblemTaskRecord created = snClient.createTask(payload);
        recordSynced(problem, "icc");
        auditService.record(caller.userSysId(), "CORRECTIVE_ACTION_ADDED", "PROBLEM", problem.number(),
                created.number() + ": " + request.description().trim());
        return toActionResponse(created);
    }

    @Transactional
    public ActionResponse updateAction(String sysIdOrNumber, String actionSysId, String status, JwtClaims caller) {
        SnProblemRecord problem = snClient.fetchProblem(sysIdOrNumber);
        String snState = ServiceNowProblemClient.toServiceNowTaskState(status);
        SnProblemTaskRecord updated = snClient.transitionTask(actionSysId, snState,
                "Updated in ICC by " + displayCaller(caller));
        recordSynced(problem, "icc");
        auditService.record(caller.userSysId(), "CORRECTIVE_ACTION_UPDATED", "PROBLEM_TASK",
                updated.number(), "State " + updated.statusLabel());
        return toActionResponse(updated);
    }

    @Transactional
    public ProblemResponse changeStatus(String sysIdOrNumber, String requestedStatus, JwtClaims caller) {
        SnProblemRecord existing = snClient.fetchProblem(sysIdOrNumber);
        String targetSnState = ServiceNowProblemClient.toServiceNowProblemState(requestedStatus);
        SnProblemRecord updated = snClient.transitionProblem(existing.sysId(), targetSnState, caller.userSysId(),
                "[PROBLEM-WORKFLOW] Status transitioned by " + displayCaller(caller) + " to " + requestedStatus);
        ProblemSyncMapping mapping = recordSynced(updated, "icc");
        auditService.record(caller.userSysId(), "PROBLEM_STATUS_CHANGED", "PROBLEM",
                updated.number(), existing.stateLabel() + " to " + updated.stateLabel());
        return toResponse(updated, mapping, null, snClient.metadata().problemStates());
    }

    @Transactional
    public void pollUpdatesFromServiceNow() {
        PagedProblems recent = snClient.queryProblems("ORDERBYDESCsys_updated_on", 0, 50);
        if (recent.items().isEmpty()) {
            return;
        }
        List<String> sysIds = recent.items().stream().map(SnProblemRecord::sysId).toList();
        Map<String, ProblemSyncMapping> existing = mappingRepository.findBySnSysIdIn(sysIds).stream()
                .collect(Collectors.toMap(ProblemSyncMapping::getSnSysId, Function.identity(), (a, b) -> a));
        for (SnProblemRecord remote : recent.items()) {
            ProblemSyncMapping m = existing.get(remote.sysId());
            if (m == null || !remote.updatedOn().isBlank() && !remote.updatedOn().equals(m.getSnUpdatedOn())) {
                recordSynced(remote, "servicenow");
            }
        }
    }

    @Transactional
    public ProblemResponse processWebhook(String sysIdOrNumber) {
        SnProblemRecord remote = snClient.fetchProblem(sysIdOrNumber);
        ProblemSyncMapping mapping = recordSynced(remote, "servicenow");
        auditService.record(null, "SERVICENOW_PROBLEM_WEBHOOK_SYNCED", "PROBLEM", remote.number(),
                "State " + remote.stateLabel());
        return toResponse(remote, mapping, null, snClient.metadata().problemStates());
    }

    public ProblemMetadataResponse metadata() {
        return snClient.metadata();
    }

    public ProblemStatsResponse stats() {
        PagedProblems paged = snClient.queryProblems("ORDERBYDESCsys_updated_on", 0, 200);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        long open = 0;
        for (SnProblemRecord p : paged.items()) {
            String label = p.stateLabel().isBlank() ? p.stateCode() : p.stateLabel();
            byStatus.merge(label, 1L, Long::sum);
            if (!"107".equals(p.stateCode()) && !"Closed".equalsIgnoreCase(label)) {
                open++;
            }
        }
        long openActions = snClient.countOpenTasks();
        return new ProblemStatsResponse(paged.totalCount(), open, openActions, byStatus, LocalDateTime.now());
    }

    private ProblemSyncMapping recordSynced(SnProblemRecord remote, String source) {
        ProblemSyncMapping existing = mappingRepository.findBySnSysId(remote.sysId()).orElse(null);
        ProblemSyncMapping mapping = existing != null
                ? existing
                : new ProblemSyncMapping(remote.number(), remote.sysId(), source, remote.updatedOn());
        boolean unchangedRemote = existing != null
                && "servicenow".equals(source)
                && !remote.updatedOn().isBlank()
                && remote.updatedOn().equals(existing.getSnUpdatedOn());
        mapping.setProblemNumber(remote.number());
        mapping.setSyncStatus("SYNCED");
        if (!unchangedRemote) {
            mapping.setSyncSource(source);
        }
        mapping.setLastSyncedAt(LocalDateTime.now());
        mapping.setUpdatedAt(LocalDateTime.now());
        if (!remote.updatedOn().isBlank()) {
            mapping.setSnUpdatedOn(remote.updatedOn());
        }
        return mappingRepository.save(mapping);
    }

    private static ProblemResponse toResponse(SnProblemRecord r, ProblemSyncMapping mapping,
                                              String miNum, List<StatusChoice> stateChoices) {
        List<StatusChoice> nextStates;
        if ("107".equals(r.stateCode()) || "Closed".equalsIgnoreCase(r.stateLabel())) {
            nextStates = List.of();
        } else if (stateChoices == null || stateChoices.isEmpty()) {
            nextStates = List.of();
        } else {
            int curIdx = -1;
            for (int i = 0; i < stateChoices.size(); i++) {
                if (stateChoices.get(i).value().equals(r.stateCode())) {
                    curIdx = i;
                    break;
                }
            }
            if (curIdx >= 0 && curIdx + 1 < stateChoices.size()) {
                nextStates = stateChoices.subList(curIdx + 1, stateChoices.size());
            } else {
                nextStates = stateChoices.stream().filter(c -> !c.value().equals(r.stateCode())).toList();
            }
        }
        String resolvedMi = miNum != null
                ? miNum
                : (!r.firstReportedMajorIncidentNumber().isBlank()
                        ? r.firstReportedMajorIncidentNumber()
                        : (r.majorProblem() ? r.firstReportedTaskNumber() : null));
        return new ProblemResponse(
                r.sysId(),
                r.number(),
                r.title(),
                r.description(),
                r.stateCode(),
                r.stateLabel(),
                r.causeNotes(),
                r.rootCauseCategory(),
                r.workaround(),
                resolvedMi,
                r.majorProblem(),
                r.assignedToSysId(),
                r.assignedToName(),
                parseSnUtc(r.createdOn()),
                parseSnUtc(r.updatedOn()),
                r.closedAt().isBlank() ? null : parseSnUtc(r.closedAt()),
                mapping != null ? mapping.getSyncStatus() : "SYNCED",
                mapping != null ? mapping.getSyncSource() : "servicenow",
                r.sysId(),
                mapping != null ? mapping.getLastSyncedAt() : LocalDateTime.now(),
                nextStates);
    }

    private static ProblemCommentResponse toCommentResponse(SnProblemJournalEntry j) {
        return new ProblemCommentResponse(j.sysId(), j.type(), j.body(), j.authorName(),
                "servicenow", parseSnUtc(j.createdOn()));
    }

    private static String displayCaller(JwtClaims caller) {
        return caller.fullName() != null && !caller.fullName().isBlank() ? caller.fullName() : caller.email();
    }

    private static ActionResponse toActionResponse(SnProblemTaskRecord t) {
        LocalDate due = null;
        if (t.dueDate() != null && !t.dueDate().isBlank()) {
            try {
                due = LocalDate.parse(t.dueDate().substring(0, Math.min(10, t.dueDate().length())));
            } catch (Exception ignored) {
                due = null;
            }
        }
        return new ActionResponse(t.sysId(), t.number(), t.problemSysId(), t.description(),
                t.ownerSysId(), t.ownerName(), due, t.stateCode(), t.statusLabel());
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
