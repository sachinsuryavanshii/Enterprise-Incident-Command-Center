package com.icc.incident.servicenow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icc.common.error.BadRequestException;
import com.icc.common.error.ConflictException;
import com.icc.common.error.ForbiddenException;
import com.icc.common.error.NotFoundException;
import com.icc.incident.dto.CatalogItemResponse;
import com.icc.incident.dto.IncidentMetadataResponse;
import com.icc.incident.dto.IncidentMetadataResponse.ChoiceOption;
import com.icc.incident.dto.IncidentSubcategoriesResponse;
import com.icc.incident.servicenow.ServiceNowDtos.PagedRemoteIncidents;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowConnectionTestResponse;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowJournalEntry;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowRemoteIncident;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowSlaRecord;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowSyncResult;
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
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Authoritative REST Table API and Service Catalog API client for ServiceNow.
 * All incident data, priority lookups, category routing, state transitions, SLAs,
 * and journal entries are stored and enforced in ServiceNow.
 */
@Component
public class ServiceNowClient {

    private static final String INCIDENT_FIELDS =
            "sys_id,number,short_description,description,state,impact,urgency,priority,category,subcategory,"
                    + "assignment_group,assigned_to,caller_id,close_code,close_notes,"
                    + "u_major_incident_state,u_major_incident_number,u_major_proposed_by,u_major_proposed_at,"
                    + "u_major_proposal_reason,u_major_rejection_reason,u_major_reviewed_by,u_major_reviewed_at,"
                    + "u_problem,correlation_id,sys_created_on,resolved_at,closed_at,sys_updated_on";

    private static final Duration CHOICE_CACHE_TTL = Duration.ofSeconds(60);

    private static final DateTimeFormatter SN_UTC_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private final ServiceNowProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile CachedValue<IncidentMetadataResponse> metadataCache;
    private volatile CachedValue<Boolean> subcategoryMandatoryCache;
    private final ConcurrentHashMap<String, CachedValue<List<ChoiceOption>>> subcategoryChoicesCache =
            new ConcurrentHashMap<>();

    private record CachedValue<T>(T value, Instant expiresAt) {
        boolean isValid() {
            return value != null && Instant.now().isBefore(expiresAt);
        }
    }

    public ServiceNowClient(ServiceNowProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = restClientBuilder.requestFactory(requestFactory).build();
    }

    public ServiceNowConnectionTestResponse testConnection() {
        long start = System.currentTimeMillis();
        if (!properties.isEnabled()) {
            return new ServiceNowConnectionTestResponse(false, properties.isMockMode(),
                    properties.normalizedBaseUrl(), properties.getAuthMode(), 0, 0,
                    "ServiceNow integration is disabled (servicenow.enabled=false).");
        }
        if (properties.isMockMode()) {
            return new ServiceNowConnectionTestResponse(true, true,
                    properties.normalizedBaseUrl(), properties.getAuthMode(), 1, 1,
                    "Mock mode active: simulated ServiceNow Table API connection.");
        }
        if (!properties.isCredentialsConfigured()) {
            return new ServiceNowConnectionTestResponse(false, false,
                    properties.normalizedBaseUrl(), properties.getAuthMode(), 0, 0,
                    "ServiceNow instance URL or credentials are missing.");
        }
        try {
            JsonNode body = restClient.get()
                    .uri(properties.normalizedBaseUrl() + "/api/now/table/incident?sysparm_limit=1&sysparm_fields=sys_id,number")
                    .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            long latency = System.currentTimeMillis() - start;
            int count = body != null && body.has("result") && body.get("result").isArray()
                    ? body.get("result").size() : 0;
            return new ServiceNowConnectionTestResponse(true, false,
                    properties.normalizedBaseUrl(), properties.getAuthMode(), latency, count,
                    "Connected live to ServiceNow Table API.");
        } catch (Exception ex) {
            return new ServiceNowConnectionTestResponse(false, false,
                    properties.normalizedBaseUrl(), properties.getAuthMode(),
                    System.currentTimeMillis() - start, 0,
                    "Connection failed: " + summarizeError(ex));
        }
    }

    public ServiceNowRemoteIncident createIncident(Map<String, Object> payload) {
        if (properties.isMockMode()) {
            String sysId = UUID.randomUUID().toString().replace("-", "");
            String num = String.valueOf(payload.getOrDefault("number", "INC9000001"));
            int impact = parseSafeInt(String.valueOf(payload.getOrDefault("impact", "2")), 2);
            int urgency = parseSafeInt(String.valueOf(payload.getOrDefault("urgency", "2")), 2);
            int prio = Math.max(1, Math.min(4, impact + urgency - 1));
            String cat = str(payload.get("category"));
            String sub = str(payload.get("subcategory"));
            return new ServiceNowRemoteIncident(sysId, num,
                    str(payload.get("short_description")), str(payload.get("description")),
                    "1", "New", String.valueOf(impact), String.valueOf(urgency), String.valueOf(prio),
                    cat, cat, sub, sub,
                    str(payload.get("assignment_group")), str(payload.get("assignment_group")),
                    "", "", str(payload.get("caller_id")), "", "", "",
                    "", "", "", "", "", "", "", "", "", "",
                    "", "", num, nowUtc(), "", "", nowUtc());
        }
        requireConfigured();
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", INCIDENT_FIELDS)
                    .build()
                    .encode()
                    .toUri();
            JsonNode response = restClient.post()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return extractSingleResult(response, "create incident");
        } catch (HttpClientErrorException ex) {
            throw translateServiceNowError(ex);
        }
    }

    public ServiceNowRemoteIncident patchIncident(String sysId, Map<String, Object> payload) {
        if (properties.isMockMode()) {
            return fetchIncident(sysId);
        }
        requireConfigured();
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident/{sysId}")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", INCIDENT_FIELDS)
                    .buildAndExpand(sysId)
                    .encode()
                    .toUri();
            JsonNode response = restClient.patch()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return extractSingleResult(response, "update incident " + sysId);
        } catch (HttpClientErrorException ex) {
            throw translateServiceNowError(ex);
        }
    }

    public ServiceNowRemoteIncident fetchIncident(String sysIdOrNumber) {
        if (properties.isMockMode()) {
            String num = sysIdOrNumber != null && sysIdOrNumber.startsWith("INC") ? sysIdOrNumber : "INC0000001";
            return new ServiceNowRemoteIncident(sysIdOrNumber, num, "Mock ServiceNow Incident",
                    "Mock description", "1", "New", "2", "2", "3", "Network", "network", "vpn", "VPN",
                    "287ebd7da9fe198100f92cc8d1d2154e", "Network", "", "", "", "", "", "",
                    "", "", "", "", "", "", "", "", "", "",
                    "", "", num, nowUtc(), "", "", nowUtc());
        }
        requireConfigured();
        boolean isNumber = sysIdOrNumber != null && sysIdOrNumber.toUpperCase().startsWith("INC");
        if (!isNumber) {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident/{sysId}")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", INCIDENT_FIELDS)
                    .buildAndExpand(sysIdOrNumber)
                    .encode()
                    .toUri();
            try {
                JsonNode response = restClient.get()
                        .uri(uri)
                        .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(JsonNode.class);
                return extractSingleResult(response, sysIdOrNumber);
            } catch (HttpClientErrorException.NotFound e) {
                throw new NotFoundException("Incident", sysIdOrNumber);
            }
        }
        PagedRemoteIncidents byNum = queryIncidents("number=" + sysIdOrNumber.trim(), 0, 1);
        if (byNum.items().isEmpty()) {
            throw new NotFoundException("Incident", sysIdOrNumber);
        }
        return byNum.items().get(0);
    }

    public PagedRemoteIncidents queryIncidents(String query, int offset, int limit) {
        if (properties.isMockMode()) {
            return new PagedRemoteIncidents(List.of(), 0);
        }
        requireConfigured();
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/incident")
                .queryParam("sysparm_display_value", "all")
                .queryParam("sysparm_fields", INCIDENT_FIELDS)
                .queryParam("sysparm_offset", Math.max(0, offset))
                .queryParam("sysparm_limit", Math.max(1, Math.min(200, limit)));
        if (query != null && !query.isBlank()) {
            builder.queryParam("sysparm_query", query);
        }
        ResponseEntity<JsonNode> entity = restClient.get()
                .uri(builder.build().encode().toUri())
                .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(JsonNode.class);
        JsonNode body = entity.getBody();
        List<ServiceNowRemoteIncident> items = parseIncidentArray(body != null ? body.path("result") : null);
        long total = items.size();
        String totalHeader = entity.getHeaders().getFirst("X-Total-Count");
        if (totalHeader != null && !totalHeader.isBlank()) {
            try {
                total = Long.parseLong(totalHeader.trim());
            } catch (NumberFormatException ignored) {
                total = items.size();
            }
        }
        return new PagedRemoteIncidents(items, total);
    }

    public List<ServiceNowRemoteIncident> fetchUpdatedIncidentsSince(String sinceUtc, int limit) {
        String query = (sinceUtc != null && !sinceUtc.isBlank())
                ? "sys_updated_on>" + sinceUtc + "^ORDERBYsys_updated_on"
                : "ORDERBYDESCsys_updated_on";
        return queryIncidents(query, 0, limit).items();
    }

    public List<ServiceNowRemoteIncident> listRecentIncidents(int limit) {
        return queryIncidents("ORDERBYDESCsys_updated_on", 0, limit).items();
    }

    public List<ServiceNowJournalEntry> fetchIncidentJournalEntries(String incidentSysId) {
        if (properties.isMockMode() || incidentSysId == null || incidentSysId.isBlank()) {
            return List.of();
        }
        requireConfigured();
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sys_journal_field")
                .queryParam("sysparm_query", "name=incident^element_id=" + incidentSysId + "^elementINcomments,work_notes^ORDERBYsys_created_on")
                .queryParam("sysparm_fields", "sys_id,element_id,element,value,sys_created_by,sys_created_on")
                .queryParam("sysparm_limit", 100)
                .build()
                .encode()
                .toUri();
        JsonNode response = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        JsonNode result = response != null ? response.path("result") : null;
        List<ServiceNowJournalEntry> entries = new ArrayList<>();
        if (result != null && result.isArray()) {
            for (JsonNode node : result) {
                String value = node.path("value").asText("");
                if (!value.isBlank()) {
                    entries.add(new ServiceNowJournalEntry(
                            node.path("sys_id").asText(""),
                            node.path("element_id").asText(""),
                            node.path("element").asText(""),
                            value,
                            node.path("sys_created_by").asText(""),
                            node.path("sys_created_on").asText("")));
                }
            }
        }
        return entries;
    }

    public List<ServiceNowSlaRecord> fetchIncidentSlas(String incidentSysId) {
        if (properties.isMockMode() || incidentSysId == null || incidentSysId.isBlank()) {
            return List.of();
        }
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/task_sla")
                    .queryParam("sysparm_query", "task=" + incidentSysId + "^ORDERBYplanned_end_time")
                    .queryParam("sysparm_display_value", "all")
                    .queryParam("sysparm_fields", "sys_id,sla,stage,percentage,planned_end_time,has_breached")
                    .queryParam("sysparm_limit", 10)
                    .build()
                    .encode()
                    .toUri();
            JsonNode response = restClient.get()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode result = response != null ? response.path("result") : null;
            List<ServiceNowSlaRecord> slas = new ArrayList<>();
            if (result != null && result.isArray()) {
                for (JsonNode n : result) {
                    slas.add(new ServiceNowSlaRecord(
                            val(n, "sys_id"),
                            disp(n, "sla"),
                            disp(n, "stage"),
                            disp(n, "percentage"),
                            disp(n, "planned_end_time"),
                            "true".equalsIgnoreCase(val(n, "has_breached"))));
                }
            }
            return slas;
        } catch (Exception ex) {
            return List.of();
        }
    }

    public IncidentMetadataResponse fetchIncidentMetadata() {
        CachedValue<IncidentMetadataResponse> cached = metadataCache;
        if (cached != null && cached.isValid()) {
            return cached.value();
        }
        if (properties.isMockMode()) {
            return new IncidentMetadataResponse(
                    List.of(new ChoiceOption("network", "Network"), new ChoiceOption("database", "Database"),
                            new ChoiceOption("software", "Software"), new ChoiceOption("hardware", "Hardware"),
                            new ChoiceOption("inquiry", "Inquiry / Help")),
                    List.of(new ChoiceOption("1", "New"), new ChoiceOption("2", "In Progress"),
                            new ChoiceOption("3", "On Hold"), new ChoiceOption("6", "Resolved"),
                            new ChoiceOption("7", "Closed"), new ChoiceOption("8", "Canceled")),
                    List.of(new ChoiceOption("Resolved \u2013 Permanent Fix Applied", "Resolved \u2013 Permanent Fix Applied"),
                            new ChoiceOption("Workaround provided", "Resolved \u2013 Workaround Applied")),
                    false);
        }
        requireConfigured();
        List<ChoiceOption> categories = fetchChoices("category");
        List<ChoiceOption> states = fetchChoices("state");
        List<ChoiceOption> closeCodes = fetchChoices("close_code");
        boolean subcategoryRequired = isSubcategoryMandatory();
        IncidentMetadataResponse built = new IncidentMetadataResponse(categories, states, closeCodes, subcategoryRequired);
        this.metadataCache = new CachedValue<>(built, Instant.now().plus(CHOICE_CACHE_TTL));
        return built;
    }

    public IncidentSubcategoriesResponse fetchSubcategories(String category) {
        String resolvedCategory = resolveCategoryValue(category);
        boolean required = isSubcategoryMandatory();
        if (resolvedCategory.isBlank()) {
            return new IncidentSubcategoriesResponse("", required, List.of());
        }
        if (properties.isMockMode()) {
            List<ChoiceOption> mockOpts = switch (resolvedCategory) {
                case "network" -> List.of(
                        new ChoiceOption("vpn", "VPN"),
                        new ChoiceOption("firewall", "Firewall"),
                        new ChoiceOption("wireless", "Wireless"));
                case "database" -> List.of(
                        new ChoiceOption("db_connection", "DB Connection"),
                        new ChoiceOption("db_performance", "DB Performance"));
                case "software" -> List.of(
                        new ChoiceOption("application_error", "Application Error"));
                default -> List.of();
            };
            return new IncidentSubcategoriesResponse(resolvedCategory, required, mockOpts);
        }
        requireConfigured();
        CachedValue<List<ChoiceOption>> cached = subcategoryChoicesCache.get(resolvedCategory);
        if (cached != null && cached.isValid()) {
            return new IncidentSubcategoriesResponse(resolvedCategory, required, cached.value());
        }
        List<ChoiceOption> fresh = fetchChoices(
                "name=incident^element=subcategory^dependent_value=" + resolvedCategory
                        + "^inactive=false^language=en^ORDERBYsequence^ORDERBYlabel");
        subcategoryChoicesCache.put(resolvedCategory, new CachedValue<>(fresh, Instant.now().plus(CHOICE_CACHE_TTL)));
        return new IncidentSubcategoriesResponse(resolvedCategory, required, fresh);
    }

    public boolean isSubcategoryMandatory() {
        if (properties.isMockMode()) {
            return false;
        }
        CachedValue<Boolean> cached = subcategoryMandatoryCache;
        if (cached != null && cached.isValid()) {
            return cached.value();
        }
        requireConfigured();
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sys_dictionary")
                .queryParam("sysparm_query", "name=incident^element=subcategory^active=true")
                .queryParam("sysparm_fields", "element,mandatory")
                .queryParam("sysparm_limit", 5)
                .build()
                .encode()
                .toUri();
        JsonNode response = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        boolean mandatory = false;
        JsonNode result = response != null ? response.path("result") : null;
        if (result != null && result.isArray()) {
            for (JsonNode n : result) {
                if ("true".equalsIgnoreCase(val(n, "mandatory"))) {
                    mandatory = true;
                    break;
                }
            }
        }
        this.subcategoryMandatoryCache = new CachedValue<>(mandatory, Instant.now().plus(CHOICE_CACHE_TTL));
        return mandatory;
    }

    public String resolveCategoryValue(String rawOrLabel) {
        if (rawOrLabel == null || rawOrLabel.isBlank()) {
            return "";
        }
        String trimmed = rawOrLabel.trim();
        IncidentMetadataResponse meta = fetchIncidentMetadata();
        for (ChoiceOption c : meta.categories()) {
            if (c.value().equalsIgnoreCase(trimmed) || c.label().equalsIgnoreCase(trimmed)) {
                return c.value();
            }
        }
        return toServiceNowCategory(trimmed);
    }

    public List<CatalogItemResponse> listCatalogItems() {
        if (properties.isMockMode()) {
            return List.of(
                    new CatalogItemResponse("3f1dd0320a0a0b99000a53f7604a2ef9", "Create Incident",
                            "Report an IT issue via ServiceNow record producer", "inquiry", "incident", "RECORD_PRODUCER"),
                    new CatalogItemResponse("29a39e830a0a0b27007d1e200ad52253", "Password Reset",
                            "Request password or access reset", "access", "incident", "RECORD_PRODUCER"));
        }
        requireConfigured();
        List<CatalogItemResponse> items = new ArrayList<>();
        URI prodUri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sc_cat_item_producer")
                .queryParam("sysparm_query", "table_name=incident^active=true^ORDERBYname")
                .queryParam("sysparm_display_value", "all")
                .queryParam("sysparm_fields", "sys_id,name,short_description,category,table_name")
                .queryParam("sysparm_limit", 15)
                .build()
                .encode()
                .toUri();
        JsonNode prodResp = restClient.get()
                .uri(prodUri)
                .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        if (prodResp != null && prodResp.path("result").isArray()) {
            for (JsonNode n : prodResp.path("result")) {
                String name = disp(n, "name");
                items.add(new CatalogItemResponse(
                        val(n, "sys_id"),
                        name,
                        disp(n, "short_description").replaceAll("\\s+", " ").trim(),
                        inferCategoryForProducer(name),
                        val(n, "table_name"),
                        "RECORD_PRODUCER"));
            }
        }
        return items;
    }

    public String resolveCloseCode(String wanted) {
        String target = wanted == null ? "" : wanted.trim();
        IncidentMetadataResponse meta = fetchIncidentMetadata();
        if (meta.closeCodes().isEmpty()) {
            return target.isEmpty() ? "Resolved \u2013 Permanent Fix Applied" : target;
        }
        if (!target.isEmpty()) {
            for (ChoiceOption c : meta.closeCodes()) {
                if (c.value().equalsIgnoreCase(target) || c.label().equalsIgnoreCase(target)) {
                    return c.value();
                }
            }
            String lower = target.toLowerCase();
            for (ChoiceOption c : meta.closeCodes()) {
                if (c.value().toLowerCase().contains(lower) || c.label().toLowerCase().contains(lower)) {
                    return c.value();
                }
            }
        }
        for (ChoiceOption c : meta.closeCodes()) {
            if (c.value().toLowerCase().contains("permanent")) {
                return c.value();
            }
        }
        return meta.closeCodes().get(0).value();
    }

    private List<ChoiceOption> fetchChoices(String elementOrQuery) {
        String sysparmQuery = elementOrQuery.contains("=")
                ? elementOrQuery
                : "name=incident^element=" + elementOrQuery + "^inactive=false^language=en^ORDERBYsequence";
        URI uri = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sys_choice")
                .queryParam("sysparm_query", sysparmQuery)
                .queryParam("sysparm_fields", "value,label")
                .queryParam("sysparm_limit", 100)
                .build()
                .encode()
                .toUri();
        JsonNode response = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, basicAuthHeader())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        JsonNode result = response != null ? response.path("result") : null;
        List<ChoiceOption> options = new ArrayList<>();
        if (result != null && result.isArray()) {
            for (JsonNode n : result) {
                String value = n.path("value").asText("");
                String label = n.path("label").asText("");
                if (!value.isBlank() && options.stream().noneMatch(o -> o.value().equalsIgnoreCase(value))) {
                    options.add(new ChoiceOption(value, label.isBlank() ? value : label));
                }
            }
        }
        return options;
    }

    public static String toServiceNowState(String state) {
        if (state == null || state.isBlank()) {
            return "1";
        }
        String trimmed = state.trim();
        return switch (trimmed.toUpperCase()) {
            case "1", "NEW" -> "1";
            case "2", "IN_PROGRESS", "IN PROGRESS" -> "2";
            case "3", "ON_HOLD", "ON HOLD" -> "3";
            case "6", "RESOLVED" -> "6";
            case "7", "CLOSED" -> "7";
            case "8", "CANCELLED", "CANCELED" -> "8";
            default -> trimmed;
        };
    }

    public static String toNormalizedStateName(String snState) {
        if (snState == null) {
            return "NEW";
        }
        return switch (snState.trim()) {
            case "1" -> "NEW";
            case "2" -> "IN_PROGRESS";
            case "3" -> "ON_HOLD";
            case "6" -> "RESOLVED";
            case "7" -> "CLOSED";
            case "8" -> "CANCELLED";
            default -> snState.trim().toUpperCase();
        };
    }

    public static String describeServiceNowState(String snState) {
        if (snState == null) {
            return "Unknown";
        }
        return switch (snState.trim()) {
            case "1" -> "New";
            case "2" -> "In Progress";
            case "3" -> "On Hold";
            case "6" -> "Resolved";
            case "7" -> "Closed";
            case "8" -> "Canceled";
            default -> snState;
        };
    }

    public static String toServiceNowCategory(String category) {
        if (category == null || category.isBlank()) {
            return "inquiry";
        }
        String trimmed = category.trim().toLowerCase();
        if ("other".equals(trimmed)) {
            return "inquiry";
        }
        return trimmed;
    }

    private ServiceNowRemoteIncident extractSingleResult(JsonNode response, String context) {
        JsonNode result = response != null ? response.path("result") : null;
        if (result == null || result.isMissingNode() || result.isNull()) {
            throw new IllegalStateException("ServiceNow returned an empty result for " + context);
        }
        return toRemoteIncident(result);
    }

    private List<ServiceNowRemoteIncident> parseIncidentArray(JsonNode result) {
        List<ServiceNowRemoteIncident> list = new ArrayList<>();
        if (result != null && result.isArray()) {
            for (JsonNode node : result) {
                list.add(toRemoteIncident(node));
            }
        }
        return list;
    }

    private ServiceNowRemoteIncident toRemoteIncident(JsonNode node) {
        String state = val(node, "state");
        String stateLabel = disp(node, "state");
        if (stateLabel.isBlank()) {
            stateLabel = describeServiceNowState(state);
        }
        String rawCategory = val(node, "category");
        String dispCategory = disp(node, "category");
        String rawSubcategory = val(node, "subcategory");
        String dispSubcategory = disp(node, "subcategory");
        return new ServiceNowRemoteIncident(
                val(node, "sys_id"),
                val(node, "number"),
                val(node, "short_description"),
                val(node, "description"),
                state,
                stateLabel,
                val(node, "impact"),
                val(node, "urgency"),
                val(node, "priority"),
                dispCategory.isBlank() ? rawCategory : dispCategory,
                rawCategory.isBlank() ? toServiceNowCategory(dispCategory) : rawCategory,
                rawSubcategory,
                dispSubcategory.isBlank() ? rawSubcategory : dispSubcategory,
                val(node, "assignment_group"),
                disp(node, "assignment_group"),
                val(node, "assigned_to"),
                disp(node, "assigned_to"),
                val(node, "caller_id"),
                disp(node, "caller_id"),
                val(node, "close_code"),
                val(node, "close_notes"),
                val(node, "u_major_incident_state"),
                val(node, "u_major_incident_number"),
                val(node, "u_major_proposed_by"),
                disp(node, "u_major_proposed_by"),
                val(node, "u_major_proposed_at"),
                val(node, "u_major_proposal_reason"),
                val(node, "u_major_rejection_reason"),
                val(node, "u_major_reviewed_by"),
                disp(node, "u_major_reviewed_by"),
                val(node, "u_major_reviewed_at"),
                val(node, "u_problem"),
                disp(node, "u_problem"),
                val(node, "correlation_id"),
                val(node, "sys_created_on"),
                val(node, "resolved_at"),
                val(node, "closed_at"),
                val(node, "sys_updated_on"));
    }

    private RuntimeException translateServiceNowError(HttpClientErrorException ex) {
        String msg = ex.getResponseBodyAsString();
        String detail = msg;
        try {
            JsonNode node = objectMapper.readTree(msg).path("error");
            String d = node.path("detail").asText("");
            String m = node.path("message").asText("");
            detail = !d.isBlank() ? d : (!m.isBlank() ? m : ex.getMessage());
        } catch (Exception ignored) {
            detail = ex.getMessage();
        }
        String lower = detail == null ? "" : detail.toLowerCase();
        if (lower.contains("proposer cannot approve")) {
            return new ForbiddenException("ServiceNow workflow rejected action: " + detail);
        }
        if (ex.getStatusCode().value() == 403
                || lower.contains("resolved")
                || lower.contains("closed")
                || lower.contains("reopen")
                || lower.contains("propose")
                || lower.contains("major incident")
                || lower.contains("rejection")) {
            return new ConflictException("ServiceNow workflow rejected action: " + detail);
        }
        return new BadRequestException("ServiceNow rejected update: " + detail);
    }

    private static String val(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull()) {
            return "";
        }
        if (child.isObject()) {
            JsonNode v = child.path("value");
            return (v.isMissingNode() || v.isNull()) ? "" : v.asText("");
        }
        return child.asText("");
    }

    private static String disp(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull()) {
            return "";
        }
        if (child.isObject()) {
            JsonNode dNode = child.path("display_value");
            String d = (dNode.isMissingNode() || dNode.isNull()) ? "" : dNode.asText("");
            return d.isBlank() ? val(node, field) : d;
        }
        return child.asText("");
    }

    private static String inferCategoryForProducer(String name) {
        String lower = name == null ? "" : name.toLowerCase();
        if (lower.contains("password") || lower.contains("access")) {
            return "access";
        }
        if (lower.contains("network")) {
            return "network";
        }
        if (lower.contains("database")) {
            return "database";
        }
        if (lower.contains("outage") || lower.contains("performance")) {
            return "software";
        }
        return "inquiry";
    }

    private void requireConfigured() {
        if (!properties.isEnabled()) {
            throw new IllegalStateException("ServiceNow integration is disabled");
        }
        if (!properties.isCredentialsConfigured()) {
            throw new IllegalStateException("ServiceNow instance URL or credentials are not configured");
        }
    }

    private String basicAuthHeader() {
        String raw = properties.getUsername() + ":" + properties.getPassword();
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static String nowUtc() {
        return SN_UTC_FORMAT.format(Instant.now());
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }

    private static int parseSafeInt(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String summarizeError(Exception ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return msg.length() > 180 ? msg.substring(0, 180) + "..." : msg;
    }
}
