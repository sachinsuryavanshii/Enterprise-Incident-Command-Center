package com.icc.incident.servicenow;

import com.icc.common.error.ForbiddenException;
import com.icc.incident.dto.IncidentResponse;
import com.icc.incident.entity.SyncErrorLog;
import com.icc.incident.service.IncidentService;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowConnectionTestResponse;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowRemoteIncident;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowStatusResponse;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowSyncCycleResponse;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowWebhookPayload;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
@RequestMapping("/api/incidents/servicenow")
public class ServiceNowController {

    private final ServiceNowProperties properties;
    private final ServiceNowClient client;
    private final ServiceNowSyncService syncService;
    private final IncidentService incidentService;

    public ServiceNowController(ServiceNowProperties properties,
                                ServiceNowClient client,
                                ServiceNowSyncService syncService,
                                IncidentService incidentService) {
        this.properties = properties;
        this.client = client;
        this.syncService = syncService;
        this.incidentService = incidentService;
    }

    @GetMapping("/status")
    @PreAuthorize("hasRole('itil')")
    public ServiceNowStatusResponse status() {
        return new ServiceNowStatusResponse(
                properties.isEnabled(),
                properties.isMockMode(),
                properties.normalizedBaseUrl(),
                properties.getAuthMode(),
                properties.isCredentialsConfigured());
    }

    @PostMapping("/test")
    @PreAuthorize("hasRole('itil')")
    public ServiceNowConnectionTestResponse testConnection() {
        return client.testConnection();
    }

    @GetMapping("/recent")
    @PreAuthorize("hasRole('itil')")
    public List<ServiceNowRemoteIncident> recent(@RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return client.listRecentIncidents(limit);
    }

    @GetMapping("/errors")
    @PreAuthorize("hasRole('itil')")
    public List<SyncErrorLog> errors() {
        return syncService.listOpenErrors();
    }

    @PostMapping("/poll")
    @PreAuthorize("hasRole('itil')")
    public ServiceNowSyncCycleResponse pollNow() {
        return syncService.pollUpdatesAndRetry();
    }

    @PostMapping("/webhook")
    public IncidentResponse webhook(
            @RequestBody ServiceNowWebhookPayload payload,
            @RequestHeader(value = "X-ICC-Webhook-Secret", required = false) String providedSecret) {
        String configuredSecret = properties.getWebhookSecret();
        if (configuredSecret != null && !configuredSecret.isBlank()) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            boolean authenticatedItil = auth != null && auth.isAuthenticated()
                    && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_itil"));
            boolean secretMatches = providedSecret != null && MessageDigest.isEqual(
                    configuredSecret.getBytes(StandardCharsets.UTF_8),
                    providedSecret.getBytes(StandardCharsets.UTF_8));
            if (!authenticatedItil && !secretMatches) {
                throw new ForbiddenException("Invalid ServiceNow webhook secret");
            }
        }
        ServiceNowRemoteIncident updated = syncService.processWebhook(payload);
        return incidentService.toResponseWithMapping(updated);
    }
}
