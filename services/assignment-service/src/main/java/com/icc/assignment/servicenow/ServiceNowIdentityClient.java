package com.icc.assignment.servicenow;

import com.fasterxml.jackson.databind.JsonNode;
import com.icc.common.jwt.Roles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Authoritative ServiceNow identity client backed by sys_user, sys_user_group,
 * sys_user_grmember, sys_group_has_role, sys_user_role, and sys_user_has_role.
 * Reads live from ServiceNow, verifies credentials directly against ServiceNow REST,
 * and caches directory snapshots briefly for low latency.
 */
@Component
public class ServiceNowIdentityClient {

    private static final Logger log = LoggerFactory.getLogger(ServiceNowIdentityClient.class);
    private static final String IGNORED_SN_SYSTEM_GROUP = "Conditional Script Writer";
    private static final String DEFAULT_GROUP_QUERY =
            "active=true^nameINService Desk,Network,Database,Application,Employee_ICC,Administration_ICC^ORdescriptionLIKEICC^ORDERBYname";

    private final ServiceNowIdentityProperties properties;
    private final RestClient restClient;
    private volatile SnDirectorySnapshot cachedDirectory;

    public ServiceNowIdentityClient(ServiceNowIdentityProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = restClientBuilder.requestFactory(requestFactory).build();
    }

    public SnDirectorySnapshot getDirectory(boolean forceRefresh) {
        SnDirectorySnapshot current = cachedDirectory;
        Instant now = Instant.now();
        if (!forceRefresh && current != null
                && now.isBefore(current.loadedAt().plusSeconds(Math.max(1, properties.getCacheTtlSeconds())))) {
            return current;
        }
        SnDirectorySnapshot loaded = loadDirectory();
        this.cachedDirectory = loaded;
        return loaded;
    }

    public Optional<SnUserRecord> authenticateAndFetchUser(String email, String rawPassword) {
        if (email == null || email.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            return Optional.empty();
        }
        if (properties.isMockMode() || !properties.isEnabled()) {
            if (!"iccDemo@2026".equals(rawPassword)) {
                return Optional.empty();
            }
            return mockDirectory().users().stream()
                    .filter(u -> u.email().equalsIgnoreCase(email.trim()) && u.active() && !u.lockedOut())
                    .findFirst();
        }

        SnDirectorySnapshot directory = getDirectory(true);
        Optional<SnUserRecord> candidateOpt = directory.findUserByEmail(email.trim());
        if (candidateOpt.isEmpty()) {
            // Also check sys_user dynamically in case a new user was added without @icc.com suffix.
            candidateOpt = fetchSingleUserWithRelations(email.trim());
        }
        if (candidateOpt.isEmpty()) {
            return Optional.empty();
        }
        SnUserRecord candidate = candidateOpt.get();
        if (!candidate.active() || candidate.lockedOut()) {
            return Optional.empty();
        }

        if (!verifyServiceNowCredentials(candidate.userName(), candidate.sysId(), rawPassword)) {
            return Optional.empty();
        }
        return Optional.of(candidate);
    }

    private boolean verifyServiceNowCredentials(String userName, String sysId, String rawPassword) {
        try {
            URI uri = UriComponentsBuilder
                    .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/sys_user")
                    .queryParam("sysparm_query", "sys_id=" + sysId)
                    .queryParam("sysparm_fields", "sys_id")
                    .queryParam("sysparm_limit", 1)
                    .build()
                    .encode()
                    .toUri();
            JsonNode response = restClient.get()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, basicHeader(userName, rawPassword))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode result = response != null ? response.path("result") : null;
            return result != null && result.isArray() && !result.isEmpty();
        } catch (Exception ex) {
            log.debug("ServiceNow credential verification failed for {}: {}", userName, ex.getMessage());
            return false;
        }
    }

    private SnDirectorySnapshot loadDirectory() {
        if (properties.isMockMode() || !properties.isEnabled()) {
            return mockDirectory();
        }
        if (!properties.isCredentialsConfigured()) {
            throw new IllegalStateException("ServiceNow credentials are not configured for identity directory");
        }

        JsonNode usersNode = getTable("sys_user",
                "emailENDSWITH@icc.com^active=true^ORDERBYname",
                "sys_id,user_name,email,name,active,locked_out", 200);
        Map<String, RawUser> rawUsers = new LinkedHashMap<>();
        if (usersNode.isArray()) {
            for (JsonNode n : usersNode) {
                String sysId = extractRef(n, "sys_id");
                if (!sysId.isBlank()) {
                    rawUsers.put(sysId, new RawUser(
                            sysId,
                            extractRef(n, "user_name"),
                            extractRef(n, "email"),
                            extractDisplay(n, "name"),
                            isTruthyOrBlank(extractRef(n, "active")),
                            isTruthy(extractRef(n, "locked_out"))));
                }
            }
        }

        Map<String, RawGroup> rawGroups = new LinkedHashMap<>();
        JsonNode groupsNode = getTable("sys_user_group", DEFAULT_GROUP_QUERY, "sys_id,name,description", 200);
        collectRawGroups(groupsNode, rawGroups);

        Map<String, List<String>> userGroupIds = new LinkedHashMap<>();
        if (!rawUsers.isEmpty()) {
            String userIdsCsv = String.join(",", rawUsers.keySet());
            JsonNode membersNode = getTable("sys_user_grmember",
                    "userIN" + userIdsCsv + "^ORDERBYgroup.name",
                    "user,group", 500);
            Set<String> extraGroupIds = new LinkedHashSet<>();
            if (membersNode.isArray()) {
                for (JsonNode m : membersNode) {
                    String uId = extractRef(m, "user");
                    String gId = extractRef(m, "group");
                    String gDisplay = extractDisplay(m, "group");
                    if (IGNORED_SN_SYSTEM_GROUP.equalsIgnoreCase(gDisplay)) {
                        continue;
                    }
                    if (!uId.isBlank() && !gId.isBlank()) {
                        userGroupIds.computeIfAbsent(uId, k -> new ArrayList<>()).add(gId);
                        if (!rawGroups.containsKey(gId)) {
                            extraGroupIds.add(gId);
                        }
                    }
                }
            }
            if (!extraGroupIds.isEmpty()) {
                JsonNode extraGroupsNode = getTable("sys_user_group",
                        "sys_idIN" + String.join(",", extraGroupIds),
                        "sys_id,name,description", 100);
                collectRawGroups(extraGroupsNode, rawGroups);
            }
        }

        Map<String, Set<String>> groupRoleNames = new LinkedHashMap<>();
        if (!rawGroups.isEmpty()) {
            JsonNode groupRolesNode = getTable("sys_group_has_role",
                    "groupIN" + String.join(",", rawGroups.keySet()),
                    "group,role", 500);
            if (groupRolesNode.isArray()) {
                for (JsonNode gr : groupRolesNode) {
                    String gId = extractRef(gr, "group");
                    String rName = extractDisplay(gr, "role");
                    if (!gId.isBlank() && !rName.isBlank()) {
                        groupRoleNames.computeIfAbsent(gId, k -> new LinkedHashSet<>()).add(rName);
                    }
                }
            }
        }

        Map<String, Set<String>> directUserRoles = new LinkedHashMap<>();
        if (!rawUsers.isEmpty()) {
            JsonNode userRolesNode = getTable("sys_user_has_role",
                    "userIN" + String.join(",", rawUsers.keySet()) + "^inherited=false^state=active",
                    "user,role", 500);
            if (userRolesNode.isArray()) {
                for (JsonNode ur : userRolesNode) {
                    String uId = extractRef(ur, "user");
                    String rName = extractDisplay(ur, "role");
                    if (!uId.isBlank() && !rName.isBlank() && !"snc_basic_auth_api_access".equalsIgnoreCase(rName)) {
                        directUserRoles.computeIfAbsent(uId, k -> new LinkedHashSet<>()).add(rName);
                    }
                }
            }
        }

        Map<String, SnGroupRecord> builtGroups = new LinkedHashMap<>();
        Set<String> allRoleNames = new LinkedHashSet<>();
        rawGroups.values().stream()
                .sorted(Comparator.comparing(RawGroup::name, String.CASE_INSENSITIVE_ORDER))
                .forEach(rg -> {
                    List<String> gRoles = List.copyOf(groupRoleNames.getOrDefault(rg.sysId(), Set.of()));
                    allRoleNames.addAll(gRoles);
                    boolean supportGroup = !Roles.GROUP_EMPLOYEE_ICC.equalsIgnoreCase(rg.name());
                    builtGroups.put(rg.sysId(),
                            new SnGroupRecord(rg.sysId(), rg.name(), rg.description(), gRoles, supportGroup));
                });

        List<SnUserRecord> builtUsers = new ArrayList<>();
        for (RawUser ru : rawUsers.values()) {
            List<String> gIds = userGroupIds.getOrDefault(ru.sysId(), List.of());
            List<SnGroupRecord> memberGroups = gIds.stream()
                    .map(builtGroups::get)
                    .filter(g -> g != null)
                    .toList();
            Set<String> effectiveRoles = new LinkedHashSet<>();
            for (SnGroupRecord mg : memberGroups) {
                effectiveRoles.addAll(mg.roles());
            }
            effectiveRoles.addAll(directUserRoles.getOrDefault(ru.sysId(), Set.of()));
            allRoleNames.addAll(effectiveRoles);
            builtUsers.add(new SnUserRecord(ru.sysId(), ru.userName(), ru.email(), ru.fullName(),
                    ru.active(), ru.lockedOut(), memberGroups, List.copyOf(effectiveRoles)));
        }

        List<SnRoleRecord> builtRoles = fetchRolesMetadata(allRoleNames);
        return new SnDirectorySnapshot(List.copyOf(builtUsers), List.copyOf(builtGroups.values()),
                builtRoles, Instant.now(), false);
    }

    private Optional<SnUserRecord> fetchSingleUserWithRelations(String email) {
        JsonNode usersNode = getTable("sys_user",
                "email=" + email + "^ORuser_name=" + email,
                "sys_id,user_name,email,name,active,locked_out", 1);
        if (!usersNode.isArray() || usersNode.isEmpty()) {
            return Optional.empty();
        }
        JsonNode n = usersNode.get(0);
        String sysId = extractRef(n, "sys_id");
        if (sysId.isBlank()) {
            return Optional.empty();
        }
        JsonNode membersNode = getTable("sys_user_grmember", "user=" + sysId, "group", 50);
        List<SnGroupRecord> memberGroups = new ArrayList<>();
        Set<String> roles = new LinkedHashSet<>();
        if (membersNode.isArray()) {
            for (JsonNode m : membersNode) {
                String gId = extractRef(m, "group");
                String gName = extractDisplay(m, "group");
                if (gId.isBlank() || IGNORED_SN_SYSTEM_GROUP.equalsIgnoreCase(gName)) {
                    continue;
                }
                JsonNode grNode = getTable("sys_group_has_role", "group=" + gId, "role", 100);
                List<String> gRoles = new ArrayList<>();
                if (grNode.isArray()) {
                    for (JsonNode gr : grNode) {
                        String rn = extractDisplay(gr, "role");
                        if (!rn.isBlank()) {
                            gRoles.add(rn);
                            roles.add(rn);
                        }
                    }
                }
                memberGroups.add(new SnGroupRecord(gId, gName, "", List.copyOf(gRoles),
                        !Roles.GROUP_EMPLOYEE_ICC.equalsIgnoreCase(gName)));
            }
        }
        JsonNode directRolesNode = getTable("sys_user_has_role",
                "user=" + sysId + "^inherited=false^state=active",
                "role", 100);
        if (directRolesNode.isArray()) {
            for (JsonNode ur : directRolesNode) {
                String rn = extractDisplay(ur, "role");
                if (!rn.isBlank() && !"snc_basic_auth_api_access".equalsIgnoreCase(rn)) {
                    roles.add(rn);
                }
            }
        }
        return Optional.of(new SnUserRecord(
                sysId,
                extractRef(n, "user_name"),
                extractRef(n, "email"),
                extractDisplay(n, "name"),
                isTruthyOrBlank(extractRef(n, "active")),
                isTruthy(extractRef(n, "locked_out")),
                List.copyOf(memberGroups),
                List.copyOf(roles)));
    }

    private List<SnRoleRecord> fetchRolesMetadata(Set<String> roleNames) {
        if (roleNames.isEmpty()) {
            return List.of();
        }
        JsonNode rolesNode = getTable("sys_user_role",
                "nameIN" + String.join(",", roleNames) + "^ORDERBYname",
                "sys_id,name,description", 100);
        List<SnRoleRecord> out = new ArrayList<>();
        if (rolesNode.isArray()) {
            for (JsonNode r : rolesNode) {
                out.add(new SnRoleRecord(extractRef(r, "sys_id"),
                        extractDisplay(r, "name"), extractDisplay(r, "description")));
            }
        }
        return List.copyOf(out);
    }

    private void collectRawGroups(JsonNode groupsNode, Map<String, RawGroup> out) {
        if (!groupsNode.isArray()) {
            return;
        }
        for (JsonNode g : groupsNode) {
            String sysId = extractRef(g, "sys_id");
            String name = extractDisplay(g, "name");
            if (!sysId.isBlank() && !IGNORED_SN_SYSTEM_GROUP.equalsIgnoreCase(name)) {
                out.putIfAbsent(sysId, new RawGroup(sysId, name, extractDisplay(g, "description")));
            }
        }
    }

    private JsonNode getTable(String table, String query, String fields, int limit) {
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(properties.normalizedBaseUrl() + "/api/now/table/" + table)
                .queryParam("sysparm_display_value", "all")
                .queryParam("sysparm_fields", fields)
                .queryParam("sysparm_limit", limit);
        if (query != null && !query.isBlank()) {
            builder.queryParam("sysparm_query", query);
        }
        JsonNode body = restClient.get()
                .uri(builder.build().encode().toUri())
                .header(HttpHeaders.AUTHORIZATION, basicHeader(properties.getUsername(), properties.getPassword()))
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        return body != null ? body.path("result") : restClientMissing();
    }

    private static JsonNode restClientMissing() {
        return com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
    }

    private static boolean isTruthyOrBlank(String value) {
        return value == null || value.isBlank() || isTruthy(value);
    }

    private static boolean isTruthy(String value) {
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    private static String extractRef(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isObject()) {
            return child.path("value").asText("");
        }
        return child.asText("");
    }

    private static String extractDisplay(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isObject()) {
            String d = child.path("display_value").asText("");
            return d.isBlank() ? child.path("value").asText("") : d;
        }
        return child.asText("");
    }

    private static String basicHeader(String username, String password) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    private SnDirectorySnapshot mockDirectory() {
        SnGroupRecord serviceDesk = new SnGroupRecord("d625dccec0a8016700a222a0f7900d06", "Service Desk",
                "First line service desk support", List.of("itil"), true);
        SnGroupRecord network = new SnGroupRecord("287ebd7da9fe198100f92cc8d1d2154e", "Network",
                "Network and connectivity engineering", List.of("itil"), true);
        SnGroupRecord database = new SnGroupRecord("287ee6fea9fe198100ada7950d0b1b73", "Database",
                "Database infrastructure", List.of("itil"), true);
        SnGroupRecord application = new SnGroupRecord("d6da864e83745f10f6f75529feaad32d", "Application",
                "Business applications support", List.of("itil"), true);
        SnGroupRecord employee = new SnGroupRecord("22da864e83745f10f6f75529feaad34b", "Employee_ICC",
                "ICC employee self-service users", List.of("sn_incident_read", "catalog"), false);
        SnGroupRecord admin = new SnGroupRecord("fada864e83745f10f6f75529feaad357", "Administration_ICC",
                "ICC administration, major incident and problem management",
                List.of("itil", "major_incident_manager", "problem_manager"), true);

        List<SnUserRecord> users = List.of(
                new SnUserRecord("87da864e83745f10f6f75529feaad396", "mohit.bali@icc.com", "mohit.bali@icc.com",
                        "Mohit Bali", true, false, List.of(admin), admin.roles()),
                new SnUserRecord("23da864e83745f10f6f75529feaad3bd", "priya.nair@icc.com", "priya.nair@icc.com",
                        "Priya Nair", true, false, List.of(serviceDesk), serviceDesk.roles()),
                new SnUserRecord("77da864e83745f10f6f75529feaad3e2", "sai.vivek@icc.com", "sai.vivek@icc.com",
                        "Sai Vivek", true, false, List.of(network), network.roles()),
                new SnUserRecord("08eac64e83745f10f6f75529feaad320", "sachin.suryavanshi@icc.com", "sachin.suryavanshi@icc.com",
                        "Sachin Suryavanshi", true, false, List.of(database), database.roles()),
                new SnUserRecord("5ceac64e83745f10f6f75529feaad345", "vino.kumar@icc.com", "vino.kumar@icc.com",
                        "Vino Kumar", true, false, List.of(application), application.roles()),
                new SnUserRecord("e8eac64e83745f10f6f75529feaad35e", "rohan.mehta@icc.com", "rohan.mehta@icc.com",
                        "Rohan Mehta", true, false, List.of(employee), employee.roles()),
                new SnUserRecord("b0eac64e83745f10f6f75529feaad36b", "ananya.iyer@icc.com", "ananya.iyer@icc.com",
                        "Ananya Iyer", true, false, List.of(employee), employee.roles())
        );

        List<SnRoleRecord> roles = List.of(
                new SnRoleRecord("role-itil", "itil", "ITIL technician role"),
                new SnRoleRecord("role-mim", "major_incident_manager", "Major Incident Manager"),
                new SnRoleRecord("role-pm", "problem_manager", "Problem Manager"),
                new SnRoleRecord("role-read", "sn_incident_read", "Incident read access"),
                new SnRoleRecord("role-cat", "catalog", "Service Catalog access")
        );
        return new SnDirectorySnapshot(users,
                List.of(application, administrationFirst(admin), database, employee, network, serviceDesk),
                roles, Instant.now(), true);
    }

    private static SnGroupRecord administrationFirst(SnGroupRecord admin) {
        return admin;
    }

    private record RawUser(String sysId, String userName, String email, String fullName, boolean active, boolean lockedOut) {
    }

    private record RawGroup(String sysId, String name, String description) {
    }

    public record SnGroupRecord(String sysId, String name, String description, List<String> roles, boolean supportGroup) {
        public boolean hasRoleCompliant() {
            return roles != null && !roles.isEmpty();
        }
    }

    public record SnUserRecord(String sysId, String userName, String email, String fullName,
                               boolean active, boolean lockedOut,
                               List<SnGroupRecord> groups, List<String> roles) {
        public String primaryGroupName() {
            return groups == null || groups.isEmpty() ? null : groups.get(0).name();
        }

        public String primaryGroupSysId() {
            return groups == null || groups.isEmpty() ? null : groups.get(0).sysId();
        }

        public List<String> groupNames() {
            return groups == null ? List.of() : groups.stream().map(SnGroupRecord::name).toList();
        }

        public List<String> groupSysIds() {
            return groups == null ? List.of() : groups.stream().map(SnGroupRecord::sysId).toList();
        }

        public boolean isGroupCompliant() {
            return groups != null && !groups.isEmpty() && roles != null && !roles.isEmpty();
        }
    }

    public record SnRoleRecord(String sysId, String name, String description) {
    }

    public record SnDirectorySnapshot(List<SnUserRecord> users, List<SnGroupRecord> groups,
                                      List<SnRoleRecord> roles, Instant loadedAt, boolean fromMock) {
        public Optional<SnUserRecord> findUserByEmail(String email) {
            return users.stream().filter(u -> u.email().equalsIgnoreCase(email)).findFirst();
        }

        public Optional<SnUserRecord> findUserBySysId(String sysId) {
            return users.stream().filter(u -> u.sysId().equals(sysId)).findFirst();
        }
    }
}
