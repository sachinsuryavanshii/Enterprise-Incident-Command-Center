package com.icc.incident.service;

import com.icc.common.error.ForbiddenException;
import com.icc.common.jwt.JwtClaims;
import com.icc.incident.dto.CallerSummaryResponse;
import com.icc.incident.dto.IncidentStatsResponse;
import com.icc.incident.dto.IncidentStatsResponse.DailyCount;
import com.icc.incident.servicenow.ServiceNowClient;
import com.icc.incident.servicenow.ServiceNowDtos.PagedRemoteIncidents;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowRemoteIncident;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Computes dashboard KPIs directly from live ServiceNow incident data. */
@Service
public class IncidentStatsService {

    private static final DateTimeFormatter SN_LOCAL_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ServiceNowClient client;

    public IncidentStatsService(ServiceNowClient client) {
        this.client = client;
    }

    public CallerSummaryResponse summaryForCaller(String scopeText, JwtClaims caller) {
        String scope = scopeText == null ? "mine" : scopeText.trim().toLowerCase();
        if (caller.isEmployee() && !"mine".equals(scope)) {
            throw new ForbiddenException("Employees can only view summary of their own incidents");
        }
        String query;
        if (caller.isEmployee() || "mine".equals(scope)) {
            query = caller.isEmployee()
                    ? "caller_id=" + caller.userSysId() + "^ORDERBYDESCsys_updated_on"
                    : "caller_id=" + caller.userSysId() + "^ORassigned_to=" + caller.userSysId() + "^ORDERBYDESCsys_updated_on";
        } else {
            String groupsCsv = String.join(",", caller.groupSysIds());
            query = (!groupsCsv.isBlank()
                    ? "assignment_groupIN" + groupsCsv + "^ORcaller_id=" + caller.userSysId()
                    : "caller_id=" + caller.userSysId()) + "^ORDERBYDESCsys_updated_on";
        }
        PagedRemoteIncidents page = client.queryIncidents(query, 0, 200);
        long openCount = 0;
        long newCount = 0;
        long myActiveCount = 0;
        long resolvedCount = 0;
        long highPriorityCount = 0;
        Map<String, Long> byState = new LinkedHashMap<>();
        Map<Integer, Long> byPriority = new TreeMap<>();

        for (ServiceNowRemoteIncident r : page.items()) {
            String state = ServiceNowClient.toNormalizedStateName(r.state());
            byState.merge(state, 1L, Long::sum);
            int prio = parseInt(r.priority(), 4);
            byPriority.merge(prio, 1L, Long::sum);

            boolean closed = "RESOLVED".equals(state) || "CLOSED".equals(state) || "CANCELLED".equals(state);
            if (!closed) {
                openCount++;
                if (prio <= 2) {
                    highPriorityCount++;
                }
            }
            if ("NEW".equals(state)) {
                newCount++;
            }
            if ("IN_PROGRESS".equals(state) && Objects.equals(r.assignedToSysId(), caller.userSysId())) {
                myActiveCount++;
            }
            if ("RESOLVED".equals(state) || "CLOSED".equals(state)) {
                resolvedCount++;
            }
        }
        return new CallerSummaryResponse(page.totalCount(), openCount, newCount, myActiveCount,
                resolvedCount, highPriorityCount, byState, byPriority, LocalDateTime.now());
    }

    public IncidentStatsResponse stats(int days) {
        return stats(days, LocalDate.now());
    }

    public IncidentStatsResponse stats(int days, LocalDate today) {
        PagedRemoteIncidents page = client.queryIncidents("ORDERBYDESCsys_updated_on", 0, 200);
        List<ServiceNowRemoteIncident> items = page.items();

        long open = 0;
        long criticalOpen = 0;
        long resolvedToday = 0;
        Map<String, Long> byState = new LinkedHashMap<>();
        Map<Integer, Long> byPriority = new TreeMap<>();
        Map<LocalDate, Long> created = new TreeMap<>();
        Map<LocalDate, Long> resolved = new TreeMap<>();

        LocalDate first = today.minusDays(days - 1L);

        for (ServiceNowRemoteIncident r : items) {
            String state = ServiceNowClient.toNormalizedStateName(r.state());
            byState.merge(state, 1L, Long::sum);

            int prio = parseInt(r.priority(), 4);
            byPriority.merge(prio, 1L, Long::sum);

            boolean isOpen = "NEW".equals(state) || "IN_PROGRESS".equals(state) || "ON_HOLD".equals(state);
            if (isOpen) {
                open++;
                if (prio == 1) {
                    criticalOpen++;
                }
            }

            LocalDate createdDate = parseDate(r.createdOn());
            if (createdDate != null && !createdDate.isBefore(first)) {
                created.merge(createdDate, 1L, Long::sum);
            }
            LocalDate resolvedDate = parseDate(r.resolvedAt());
            if (resolvedDate != null) {
                if (resolvedDate.equals(today)) {
                    resolvedToday++;
                }
                if (!resolvedDate.isBefore(first)) {
                    resolved.merge(resolvedDate, 1L, Long::sum);
                }
            }
        }

        List<DailyCount> daily = new ArrayList<>();
        for (LocalDate d = first; !d.isAfter(today); d = d.plusDays(1)) {
            daily.add(new DailyCount(d, created.getOrDefault(d, 0L), resolved.getOrDefault(d, 0L)));
        }
        return new IncidentStatsResponse(page.totalCount(), open, criticalOpen, resolvedToday,
                byState, byPriority, daily, LocalDateTime.now());
    }

    private static LocalDate parseDate(String snUtc) {
        if (snUtc == null || snUtc.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(snUtc.trim(), SN_LOCAL_UTC)
                    .atOffset(ZoneOffset.UTC)
                    .atZoneSameInstant(ZoneId.systemDefault())
                    .toLocalDate();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static int parseInt(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
