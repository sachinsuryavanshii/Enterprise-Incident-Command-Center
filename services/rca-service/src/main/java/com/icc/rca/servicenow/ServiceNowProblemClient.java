package com.icc.rca.servicenow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icc.common.error.BadRequestException;
import com.icc.common.error.ConflictException;
import com.icc.common.error.NotFoundException;
import com.icc.rca.dto.ProblemDetailResponse.LinkedIncidentSummary;
import com.icc.rca.dto.ProblemMetadataResponse;
import com.icc.rca.dto.ProblemResponse.StatusChoice;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Authoritative REST Table API client for ServiceNow problem and problem_task workflows.
 */
@Component
public class ServiceNowProblemClient {

    private static final String PROBLEM_FIELDS =
            "sys_id,number,short_description,description,state,cause_notes,fix_notes,workaround,"
                    + "u_root_cause_category,first_reported_by_task,first_reported_by_task.u_major_incident_number,"
                    + "major_problem,assigned_to,sys_created_on,sys_updated_on,closed_at";

    private static final String PTASK_FIELDS =
            "sys_id,number,problem,short_description,assigned_to,due_date,state";

    private final ServiceNowProblemProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile ProblemMetadataResponse metadataCache;

    public ServiceNowProblemClient(ServiceNowProblemProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = restClientBuilder.requestFactory(requestFactory).build();
    }

    public SnProblemRecord createProblem(Map<String, Object> payload) {
        if (properties.isMockMode()) {
            return new SnProblemRecord(UUID.randomUUID().toString().replace("-", ""), "PRB0010001",
                    String.valueOf(payload.getOrDefault("short_description", "")),
                    String.valueOf(payload.getOrDefault("description", "")),
                    "101", "New", "", "", "", "", "", "", "", false, "", "",
                    "2026-11-28 09:00:00", "2026-11-28 09:00:00", "");
        }
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", PROBLEM_FIELDS)
                    .build().encode().toUri();
            JsonNode resp = restClient.post()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return toProblem(resp != null ? resp.path("result") : null);
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    public SnProblemRecord patchProblem(String prbSysId, Map<String, Object> payload) {
        if (properties.isMockMode()) {
            return fetchProblem(prbSysId);
        }
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem/{sysId}")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", PROBLEM_FIELDS)
                    .buildAndExpand(prbSysId).encode().toUri();
            JsonNode resp = restClient.patch()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return toProblem(resp != null ? resp.path("result") : null);
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    public void linkIncidentToProblem(String incidentSysId, String problemSysId) {
        if (properties.isMockMode() || incidentSysId == null || incidentSysId.isBlank()) {
            return;
        }
        restClient.patch()
                .uri(properties.normalizedBaseUrl() + "/api/now/table/incident/{sysId}", incidentSysId)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("u_problem", problemSysId))
                .retrieve()
                .toBodilessEntity();
    }

    public SnProblemRecord fetchProblem(String sysIdOrNumber) {
        if (properties.isMockMode()) {
            String num = sysIdOrNumber != null && sysIdOrNumber.startsWith("PRB") ? sysIdOrNumber : "PRB0010001";
            return new SnProblemRecord(sysIdOrNumber, num, "Mock Problem", "Mock description",
                    "101", "New", "", "", "", "", "", "", "", false, "", "",
                    "2026-11-28 09:00:00", "2026-11-28 09:00:00", "");
        }
        boolean isNumber = sysIdOrNumber != null && sysIdOrNumber.toUpperCase().startsWith("PRB");
        if (!isNumber) {
            try {
                URI uri = UriComponentsBuilder
                        .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem/{sysId}")
                        .queryParam("sysparm_display_value", "all")
                        .queryParam("sysparm_fields", PROBLEM_FIELDS)
                        .buildAndExpand(sysIdOrNumber).encode().toUri();
                JsonNode resp = restClient.get()
                        .uri(uri)
                        .header(HttpHeaders.AUTHORIZATION, basicAuth())
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(JsonNode.class);
                JsonNode res = resp != null ? resp.path("result") : null;
                if (res == null || res.isMissingNode() || res.isNull()) {
                    throw new NotFoundException("Problem", sysIdOrNumber);
                }
                return toProblem(res);
            } catch (HttpClientErrorException.NotFound ex) {
                throw new NotFoundException("Problem", sysIdOrNumber);
            }
        }
        PagedProblems paged = queryProblems("number=" + sysIdOrNumber.trim(), 0, 1);
        if (paged.items().isEmpty()) {
            throw new NotFoundException("Problem", sysIdOrNumber);
        }
        return paged.items().get(0);
    }

    public PagedProblems queryProblems(String query, int offset, int limit) {
        if (properties.isMockMode()) {
            return new PagedProblems(List.of(), 0);
        }
        UriComponentsBuilder b = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem")
                .queryParam("sysparm_display_value", "all")
                .queryParam("sysparm_fields", PROBLEM_FIELDS)
                .queryParam("sysparm_offset", Math.max(0, offset))
                .queryParam("sysparm_limit", Math.max(1, Math.min(200, limit)));
        if (query != null && !query.isBlank()) {
            b.queryParam("sysparm_query", query);
        }
        ResponseEntity<JsonNode> entity = restClient.get()
                .uri(b.build().encode().toUri())
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(JsonNode.class);
        JsonNode body = entity.getBody();
        List<SnProblemRecord> items = new ArrayList<>();
        if (body != null && body.path("result").isArray()) {
            for (JsonNode n : body.path("result")) {
                items.add(toProblem(n));
            }
        }
        long total = items.size();
        String totalHdr = entity.getHeaders().getFirst("X-Total-Count");
        if (totalHdr != null && !totalHdr.isBlank()) {
            try {
                total = Long.parseLong(totalHdr.trim());
            } catch (NumberFormatException ignored) {
                total = items.size();
            }
        }
        return new PagedProblems(items, total);
    }

    public List<LinkedIncidentSummary> fetchLinkedIncidents(String prbSysId, String firstReportedTaskSysId) {
        if (properties.isMockMode()) {
            return List.of();
        }
        String query = (firstReportedTaskSysId != null && !firstReportedTaskSysId.isBlank())
                ? "u_problem=" + prbSysId + "^ORsys_id=" + firstReportedTaskSysId
                : "u_problem=" + prbSysId;
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident")
                .queryParam("sysparm_query", query)
                .queryParam("sysparm_display_value", "all")
                .queryParam("sysparm_fields", "sys_id,number,short_description,state,u_major_incident_state,u_major_incident_number")
                .queryParam("sysparm_limit", 50)
                .build().encode().toUri();
        JsonNode resp = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        List<LinkedIncidentSummary> out = new ArrayList<>();
        if (resp != null && resp.path("result").isArray()) {
            for (JsonNode n : resp.path("result")) {
                out.add(new LinkedIncidentSummary(
                        val(n, "sys_id"),
                        val(n, "number"),
                        val(n, "short_description"),
                        disp(n, "state"),
                        val(n, "u_major_incident_state"),
                        val(n, "u_major_incident_number")));
            }
        }
        return out;
    }

    public List<SnProblemJournalEntry> fetchComments(String prbSysId) {
        if (properties.isMockMode() || prbSysId == null || prbSysId.isBlank()) {
            return List.of();
        }
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sys_journal_field")
                .queryParam("sysparm_query", "name=problem^element_id=" + prbSysId + "^elementINcomments,work_notes^ORDERBYsys_created_on")
                .queryParam("sysparm_fields", "sys_id,element,value,sys_created_by,sys_created_on")
                .queryParam("sysparm_limit", 100)
                .build().encode().toUri();
        JsonNode resp = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        List<SnProblemJournalEntry> out = new ArrayList<>();
        if (resp != null && resp.path("result").isArray()) {
            for (JsonNode n : resp.path("result")) {
                String value = n.path("value").asText("");
                if (value.isBlank()) {
                    continue;
                }
                String el = n.path("element").asText("comments");
                out.add(new SnProblemJournalEntry(
                        n.path("sys_id").asText(""),
                        "work_notes".equalsIgnoreCase(el) ? "WORK_NOTE" : "COMMENT",
                        value,
                        n.path("sys_created_by").asText("ServiceNow"),
                        n.path("sys_created_on").asText("")));
            }
        }
        return out;
    }

    public void addComment(String prbSysId, String element, String text) {
        if (properties.isMockMode()) {
            return;
        }
        String field = "WORK_NOTE".equalsIgnoreCase(element) || "work_notes".equalsIgnoreCase(element)
                ? "work_notes" : "comments";
        try {
            patchProblem(prbSysId, Map.of(field, text));
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    public SnProblemRecord transitionProblem(String prbSysId, String targetState, String assignedToSysId, String workNotes) {
        if (properties.isMockMode()) {
            return fetchProblem(prbSysId);
        }
        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("state", targetState);
            if (assignedToSysId != null && !assignedToSysId.isBlank()) {
                body.put("assigned_to", assignedToSysId);
            }
            if (workNotes != null && !workNotes.isBlank()) {
                body.put("work_notes", workNotes);
            }
            URI uri = URI.create(properties.normalizedBaseUrl() + normalizedWorkflowBaseUri() + "/problems/" + prbSysId + "/transition");
            restClient.post()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return fetchProblem(prbSysId);
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    public SnProblemTaskRecord transitionTask(String taskSysId, String targetState, String closeNotes) {
        if (properties.isMockMode()) {
            return new SnProblemTaskRecord(taskSysId, "PTASK0010001", "", "", "", "", "", targetState,
                    "157".equals(targetState) ? "Closed" : "Work in Progress");
        }
        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("state", targetState);
            if (closeNotes != null && !closeNotes.isBlank()) {
                body.put("close_notes", closeNotes);
            }
            URI uri = URI.create(properties.normalizedBaseUrl() + normalizedWorkflowBaseUri() + "/tasks/" + taskSysId + "/transition");
            restClient.post()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            URI fetchUri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem_task/{sysId}")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", PTASK_FIELDS)
                    .buildAndExpand(taskSysId).encode().toUri();
            JsonNode resp = restClient.get()
                    .uri(fetchUri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            return toTask(resp != null ? resp.path("result") : null);
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    private String normalizedWorkflowBaseUri() {
        String uri = properties.getProblemWorkflowBaseUri();
        if (uri == null || uri.isBlank()) {
            return "/api/2316129/icc_problem";
        }
        String trimmed = uri.trim();
        if (!trimmed.startsWith("/")) {
            trimmed = "/" + trimmed;
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    public List<SnProblemTaskRecord> fetchTasksForProblem(String prbSysId) {
        if (properties.isMockMode()) {
            return List.of();
        }
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem_task")
                .queryParam("sysparm_query", "problem=" + prbSysId + "^ORDERBYsys_created_on")
                .queryParam("sysparm_display_value", "all")
                .queryParam("sysparm_fields", PTASK_FIELDS)
                .queryParam("sysparm_limit", 50)
                .build().encode().toUri();
        return queryTasks(uri);
    }

    public long countOpenTasks() {
        if (properties.isMockMode()) {
            return 0;
        }
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem_task")
                .queryParam("sysparm_query", "state!=157")
                .queryParam("sysparm_fields", "sys_id")
                .queryParam("sysparm_limit", 1)
                .build().encode().toUri();
        ResponseEntity<JsonNode> entity = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(JsonNode.class);
        String hdr = entity.getHeaders().getFirst("X-Total-Count");
        if (hdr != null && !hdr.isBlank()) {
            try {
                return Long.parseLong(hdr.trim());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    public SnProblemTaskRecord createTask(Map<String, Object> payload) {
        if (properties.isMockMode()) {
            return new SnProblemTaskRecord(UUID.randomUUID().toString().replace("-", ""), "PTASK0010001",
                    String.valueOf(payload.getOrDefault("problem", "")),
                    String.valueOf(payload.getOrDefault("short_description", "")),
                    String.valueOf(payload.getOrDefault("assigned_to", "")),
                    "Assignee", String.valueOf(payload.getOrDefault("due_date", "")), "151", "New");
        }
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem_task")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", PTASK_FIELDS)
                    .build().encode().toUri();
            JsonNode resp = restClient.post()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return toTask(resp != null ? resp.path("result") : null);
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    public SnProblemTaskRecord patchTask(String taskSysId, Map<String, Object> payload) {
        if (properties.isMockMode()) {
            return new SnProblemTaskRecord(taskSysId, "PTASK0010001", "", "", "", "", "", "157", "Closed");
        }
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/problem_task/{sysId}")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", PTASK_FIELDS)
                    .buildAndExpand(taskSysId).encode().toUri();
            JsonNode resp = restClient.patch()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return toTask(resp != null ? resp.path("result") : null);
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    public ProblemMetadataResponse metadata() {
        if (metadataCache != null) {
            return metadataCache;
        }
        if (properties.isMockMode()) {
            return new ProblemMetadataResponse(
                    List.of(new StatusChoice("101", "New"), new StatusChoice("102", "Assess"),
                            new StatusChoice("103", "Root Cause Analysis"), new StatusChoice("104", "Fix in Progress"),
                            new StatusChoice("106", "Resolved"), new StatusChoice("107", "Closed")),
                    List.of(new StatusChoice("151", "New"), new StatusChoice("152", "Assess"),
                            new StatusChoice("154", "Work in Progress"), new StatusChoice("157", "Closed")),
                    List.of(new StatusChoice("Configuration", "Configuration"),
                            new StatusChoice("Hardware Failure", "Hardware Failure"),
                            new StatusChoice("Network", "Network"),
                            new StatusChoice("Software Bug", "Software Bug")));
        }
        ProblemMetadataResponse built = new ProblemMetadataResponse(
                fetchChoices("problem", "state"),
                fetchChoices("problem_task", "state"),
                fetchChoices("problem", "u_root_cause_category"));
        this.metadataCache = built;
        return built;
    }

    private List<StatusChoice> fetchChoices(String table, String element) {
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sys_choice")
                .queryParam("sysparm_query", "name=" + table + "^element=" + element + "^inactive=false^language=en^ORDERBYsequence")
                .queryParam("sysparm_fields", "value,label")
                .queryParam("sysparm_limit", 50)
                .build().encode().toUri();
        JsonNode resp = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        List<StatusChoice> list = new ArrayList<>();
        if (resp != null && resp.path("result").isArray()) {
            for (JsonNode n : resp.path("result")) {
                String v = n.path("value").asText("");
                String l = n.path("label").asText("");
                if (!v.isBlank() && list.stream().noneMatch(c -> c.value().equals(v))) {
                    list.add(new StatusChoice(v, l.isBlank() ? v : l));
                }
            }
        }
        return list;
    }

    private List<SnProblemTaskRecord> queryTasks(URI uri) {
        JsonNode resp = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        List<SnProblemTaskRecord> out = new ArrayList<>();
        if (resp != null && resp.path("result").isArray()) {
            for (JsonNode n : resp.path("result")) {
                out.add(toTask(n));
            }
        }
        return out;
    }

    private RuntimeException translateError(HttpClientErrorException ex) {
        String body = ex.getResponseBodyAsString();
        String detail = body;
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode err = root.path("error");
            if (err.isMissingNode() || err.isNull() || err.isEmpty()) {
                err = root.path("result").path("error");
            }
            String d = err.path("detail").asText("");
            String m = err.path("message").asText("");
            detail = !d.isBlank() ? d : (!m.isBlank() ? m : ex.getMessage());
        } catch (Exception ignored) {
            detail = ex.getMessage();
        }
        int code = ex.getStatusCode().value();
        if (code == 403 || code == 409) {
            return new ConflictException("ServiceNow problem workflow rejected action: " + detail);
        }
        return new BadRequestException("ServiceNow rejected problem update: " + detail);
    }

    private SnProblemRecord toProblem(JsonNode n) {
        String stateCode = val(n, "state");
        String stateLabel = disp(n, "state");
        if (stateLabel.isBlank()) {
            stateLabel = stateLabelFor(stateCode);
        }
        return new SnProblemRecord(
                val(n, "sys_id"),
                val(n, "number"),
                val(n, "short_description"),
                val(n, "description"),
                stateCode,
                stateLabel,
                stripHtml(val(n, "cause_notes")),
                stripHtml(val(n, "fix_notes")),
                stripHtml(val(n, "workaround")),
                val(n, "u_root_cause_category"),
                val(n, "first_reported_by_task"),
                disp(n, "first_reported_by_task"),
                val(n, "first_reported_by_task.u_major_incident_number"),
                "true".equalsIgnoreCase(val(n, "major_problem")),
                val(n, "assigned_to"),
                disp(n, "assigned_to"),
                val(n, "sys_created_on"),
                val(n, "sys_updated_on"),
                val(n, "closed_at"));
    }

    private SnProblemTaskRecord toTask(JsonNode n) {
        String code = val(n, "state");
        String label = disp(n, "state");
        if (label.isBlank()) {
            label = "157".equals(code) ? "Closed" : "Open";
        }
        return new SnProblemTaskRecord(
                val(n, "sys_id"),
                val(n, "number"),
                val(n, "problem"),
                val(n, "short_description"),
                val(n, "assigned_to"),
                disp(n, "assigned_to"),
                val(n, "due_date"),
                code,
                label);
    }

    public static String toServiceNowProblemState(String raw) {
        if (raw == null || raw.isBlank()) {
            return "101";
        }
        return switch (raw.trim().toUpperCase()) {
            case "101", "NEW", "DRAFT" -> "101";
            case "102", "ASSESS" -> "102";
            case "103", "ROOT_CAUSE_ANALYSIS", "ROOT CAUSE ANALYSIS", "SUBMITTED" -> "103";
            case "104", "FIX_IN_PROGRESS", "FIX IN PROGRESS" -> "104";
            case "106", "RESOLVED" -> "106";
            case "107", "CLOSED" -> "107";
            default -> raw.trim();
        };
    }

    public static String toServiceNowTaskState(String raw) {
        if (raw == null || raw.isBlank()) {
            return "151";
        }
        return switch (raw.trim().toUpperCase()) {
            case "151", "OPEN", "NEW" -> "151";
            case "152", "ASSESS" -> "152";
            case "154", "IN_PROGRESS", "WORK IN PROGRESS" -> "154";
            case "157", "DONE", "CLOSED" -> "157";
            default -> raw.trim();
        };
    }

    private static String stateLabelFor(String code) {
        return switch (code) {
            case "101" -> "New";
            case "102" -> "Assess";
            case "103" -> "Root Cause Analysis";
            case "104" -> "Fix in Progress";
            case "106" -> "Resolved";
            case "107" -> "Closed";
            default -> code;
        };
    }

    private static String stripHtml(String s) {
        if (s == null || s.isBlank()) {
            return "";
        }
        return s.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }

    private static String val(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull()) {
            return "";
        }
        return child.isObject() ? child.path("value").asText("") : child.asText("");
    }

    private static String disp(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull()) {
            return "";
        }
        if (child.isObject()) {
            String d = child.path("display_value").asText("");
            return d.isBlank() ? child.path("value").asText("") : d;
        }
        return child.asText("");
    }

    private String basicAuth() {
        String raw = properties.getUsername() + ":" + properties.getPassword();
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public record SnProblemRecord(
            String sysId, String number, String title, String description,
            String stateCode, String stateLabel, String causeNotes, String fixNotes,
            String workaround, String rootCauseCategory, String firstReportedTaskSysId,
            String firstReportedTaskNumber, String firstReportedMajorIncidentNumber,
            boolean majorProblem, String assignedToSysId,
            String assignedToName, String createdOn, String updatedOn, String closedAt) {
    }

    public record SnProblemTaskRecord(
            String sysId, String number, String problemSysId, String description,
            String ownerSysId, String ownerName, String dueDate, String stateCode, String statusLabel) {
    }

    public record SnProblemJournalEntry(
            String sysId, String type, String body, String authorName, String createdOn) {
    }

    public record PagedProblems(List<SnProblemRecord> items, long totalCount) {
    }
}
