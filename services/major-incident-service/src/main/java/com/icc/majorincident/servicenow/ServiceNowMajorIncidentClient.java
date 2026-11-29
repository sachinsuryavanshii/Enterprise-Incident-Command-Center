package com.icc.majorincident.servicenow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icc.common.error.BadRequestException;
import com.icc.common.error.ConflictException;
import com.icc.common.error.NotFoundException;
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

/**
 * REST Table API client for ServiceNow-backed Major Incidents (incident.u_major_*)
 * and war-room timelines (sys_journal_field work_notes).
 */
@Component
public class ServiceNowMajorIncidentClient {

    private static final String MI_FIELDS =
            "sys_id,number,short_description,priority,state,u_major_incident_state,u_major_incident_number,"
                    + "u_major_impact_summary,u_major_proposed_by,u_major_proposed_at,u_major_proposal_reason,"
                    + "u_major_commander,u_major_declared_by,u_major_declared_at,resolved_at,closed_at,sys_updated_on";

    private final ServiceNowMajorIncidentProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ServiceNowMajorIncidentClient(ServiceNowMajorIncidentProperties properties,
                                         RestClient.Builder restClientBuilder) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = restClientBuilder.requestFactory(requestFactory).build();
    }

    public SnMajorIncident fetch(String sysIdOrNumber) {
        if (properties.isMockMode()) {
            return new SnMajorIncident(sysIdOrNumber, "INC0010001", "MI-0001", "Mock outage", "All systems impacted",
                    "1", "NEW", "u1", "Mohit Bali", "DECLARED", "", "", "", "", "u1", "Mohit Bali",
                    "2026-11-28 09:00:00", "", "", "2026-11-28 09:00:00");
        }
        String trimmed = sysIdOrNumber != null ? sysIdOrNumber.trim() : "";
        boolean isIncNumber = trimmed.toUpperCase().startsWith("INC");
        boolean isMiNumber = trimmed.toUpperCase().startsWith("MI-");
        if (!isIncNumber && !isMiNumber) {
            try {
                URI uri = UriComponentsBuilder
                        .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident/{sysId}")
                        .queryParam("sysparm_display_value", "all")
                        .queryParam("sysparm_fields", MI_FIELDS)
                        .buildAndExpand(trimmed)
                        .encode()
                        .toUri();
                JsonNode resp = restClient.get()
                        .uri(uri)
                        .header(HttpHeaders.AUTHORIZATION, basicAuth())
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(JsonNode.class);
                JsonNode res = resp != null ? resp.path("result") : null;
                if (res == null || res.isMissingNode() || res.isNull()) {
                    throw new NotFoundException("Major incident", sysIdOrNumber);
                }
                return toRecord(res);
            } catch (HttpClientErrorException.NotFound ex) {
                throw new NotFoundException("Major incident", sysIdOrNumber);
            }
        }
        String fieldQuery = isMiNumber
                ? "u_major_incident_number=" + trimmed
                : "number=" + trimmed;
        PagedMajorIncidents list = query("u_major_incident_stateINDECLARED,MITIGATING,RESOLVED,CLOSED^" + fieldQuery, 0, 1);
        if (list.items().isEmpty()) {
            throw new NotFoundException("Major incident", sysIdOrNumber);
        }
        return list.items().get(0);
    }

    public PagedMajorIncidents query(String extraQuery, int offset, int limit) {
        if (properties.isMockMode()) {
            return new PagedMajorIncidents(List.of(), 0);
        }
        String q = (extraQuery == null || extraQuery.isBlank())
                ? "u_major_incident_stateINDECLARED,MITIGATING,RESOLVED,CLOSED^ORDERBYDESCu_major_declared_at"
                : extraQuery;
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident")
                .queryParam("sysparm_query", q)
                .queryParam("sysparm_display_value", "all")
                .queryParam("sysparm_fields", MI_FIELDS)
                .queryParam("sysparm_offset", Math.max(0, offset))
                .queryParam("sysparm_limit", Math.max(1, Math.min(200, limit)))
                .build()
                .encode()
                .toUri();
        ResponseEntity<JsonNode> entity = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(JsonNode.class);
        JsonNode body = entity.getBody();
        List<SnMajorIncident> items = new ArrayList<>();
        if (body != null && body.path("result").isArray()) {
            for (JsonNode n : body.path("result")) {
                items.add(toRecord(n));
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
        return new PagedMajorIncidents(items, total);
    }

    public SnMajorIncident patch(String incidentSysId, Map<String, Object> fields) {
        if (properties.isMockMode()) {
            return fetch(incidentSysId);
        }
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident/{sysId}")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", MI_FIELDS)
                    .buildAndExpand(incidentSysId)
                    .encode()
                    .toUri();
            JsonNode resp = restClient.patch()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(fields)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode res = resp != null ? resp.path("result") : null;
            if (res == null || res.isMissingNode() || res.isNull()) {
                throw new IllegalStateException("ServiceNow returned empty result for major incident patch");
            }
            return toRecord(res);
        } catch (HttpClientErrorException ex) {
            throw translateError(ex);
        }
    }

    public List<SnTimelineEntry> fetchTimeline(String incidentSysId) {
        if (properties.isMockMode() || incidentSysId == null || incidentSysId.isBlank()) {
            return List.of();
        }
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sys_journal_field")
                .queryParam("sysparm_query", "name=incident^element_id=" + incidentSysId + "^element=work_notes^ORDERBYsys_created_on")
                .queryParam("sysparm_fields", "sys_id,value,sys_created_by,sys_created_on")
                .queryParam("sysparm_limit", 100)
                .build()
                .encode()
                .toUri();
        JsonNode resp = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuth())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        List<SnTimelineEntry> entries = new ArrayList<>();
        if (resp != null && resp.path("result").isArray()) {
            for (JsonNode n : resp.path("result")) {
                String raw = n.path("value").asText("");
                if (raw.isBlank()) {
                    continue;
                }
                String entryType = raw.startsWith("[MI-TIMELINE][STATUS_CHANGE]") || raw.startsWith("[MI-PROPOSAL]")
                        ? "STATUS_CHANGE"
                        : "UPDATE";
                String cleanText = raw
                        .replace("[MI-TIMELINE][STATUS_CHANGE]", "")
                        .replace("[MI-TIMELINE][UPDATE]", "")
                        .replace("[MI-PROPOSAL][PROPOSED]", "[Proposal Submitted]")
                        .replace("[MI-PROPOSAL][APPROVED]", "[Proposal Approved]")
                        .replace("[MI-PROPOSAL][REJECTED]", "[Proposal Rejected]")
                        .trim();
                entries.add(new SnTimelineEntry(
                        n.path("sys_id").asText(""),
                        entryType,
                        cleanText,
                        n.path("sys_created_by").asText("ServiceNow"),
                        n.path("sys_created_on").asText("")));
            }
        }
        return entries;
    }

    private RuntimeException translateError(HttpClientErrorException ex) {
        String body = ex.getResponseBodyAsString();
        String detail = body;
        try {
            JsonNode err = objectMapper.readTree(body).path("error");
            String d = err.path("detail").asText("");
            String m = err.path("message").asText("");
            detail = !d.isBlank() ? d : (!m.isBlank() ? m : ex.getMessage());
        } catch (Exception ignored) {
            detail = ex.getMessage();
        }
        if (ex.getStatusCode().value() == 403) {
            return new ConflictException("ServiceNow major incident workflow rejected action: " + detail);
        }
        return new BadRequestException("ServiceNow rejected major incident update: " + detail);
    }

    private SnMajorIncident toRecord(JsonNode n) {
        return new SnMajorIncident(
                val(n, "sys_id"),
                val(n, "number"),
                val(n, "u_major_incident_number"),
                val(n, "short_description"),
                val(n, "u_major_impact_summary"),
                val(n, "priority"),
                disp(n, "state"),
                val(n, "u_major_commander"),
                disp(n, "u_major_commander"),
                val(n, "u_major_incident_state"),
                val(n, "u_major_proposed_by"),
                disp(n, "u_major_proposed_by"),
                val(n, "u_major_proposed_at"),
                val(n, "u_major_proposal_reason"),
                val(n, "u_major_declared_by"),
                disp(n, "u_major_declared_by"),
                val(n, "u_major_declared_at"),
                val(n, "resolved_at"),
                val(n, "closed_at"),
                val(n, "sys_updated_on"));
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

    public record SnMajorIncident(
            String sysId,
            String incidentNumber,
            String majorIncidentNumber,
            String summary,
            String impactSummary,
            String priority,
            String incidentStateLabel,
            String commanderSysId,
            String commanderName,
            String miStatus,
            String proposedBySysId,
            String proposedByName,
            String proposedAt,
            String proposalReason,
            String declaredBySysId,
            String declaredByName,
            String declaredAt,
            String resolvedAt,
            String closedAt,
            String updatedOn) {
    }

    public record PagedMajorIncidents(List<SnMajorIncident> items, long totalCount) {
    }

    public record SnTimelineEntry(String sysId, String entryType, String text, String authorName, String createdOn) {
    }
}
