package com.icc.incident.servicenow;

import com.icc.common.audit.AuditService;
import com.icc.incident.entity.IncidentSyncMapping;
import com.icc.incident.entity.SyncCursor;
import com.icc.incident.entity.SyncErrorLog;
import com.icc.incident.repository.IncidentSyncMappingRepository;
import com.icc.incident.repository.SyncCursorRepository;
import com.icc.incident.repository.SyncErrorLogRepository;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowRemoteIncident;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowWebhookPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceNowSyncServiceTest {

    @Mock
    private ServiceNowClient client;
    @Mock
    private AuditService auditService;
    @Mock
    private IncidentSyncMappingRepository mappingRepository;
    @Mock
    private SyncCursorRepository cursorRepository;
    @Mock
    private SyncErrorLogRepository errorLogRepository;

    private ServiceNowProperties properties;
    private ServiceNowSyncService syncService;

    @BeforeEach
    void setUp() {
        properties = new ServiceNowProperties();
        properties.setEnabled(true);
        properties.setMockMode(false);
        syncService = new ServiceNowSyncService(properties, client, auditService,
                mappingRepository, cursorRepository, errorLogRepository);
    }

    private ServiceNowRemoteIncident remote(String sysId, String number, String updatedOn) {
        return new ServiceNowRemoteIncident(sysId, number, "Network down", "Fiber cut", "2", "In Progress",
                "1", "1", "1", "Network", "network", "vpn", "VPN", "g2", "Network", "u3", "Sai Vivek", "u6", "Rohan Mehta",
                "", "", "", "", "", "", "", "", "", "", "", "", "", "",
                number, "2026-11-28 09:00:00", "", "", updatedOn);
    }

    @Test
    void processWebhook_storesMappingAndPreventsOutboundEcho() {
        ServiceNowRemoteIncident inc = remote("sn-inc-1", "INC0010015", "2026-11-28 10:00:00");
        when(client.fetchIncident("sn-inc-1")).thenReturn(inc);
        when(mappingRepository.findBySnSysId("sn-inc-1")).thenReturn(Optional.empty());
        when(mappingRepository.findByIncidentNumber("INC0010015")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ServiceNowRemoteIncident res = syncService.processWebhook(
                new ServiceNowWebhookPayload("sn-inc-1", "INC0010015", null, null, null, null,
                        null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));

        assertEquals("INC0010015", res.number());
        assertEquals("vpn", res.subcategory());
        ArgumentCaptor<IncidentSyncMapping> captor = ArgumentCaptor.forClass(IncidentSyncMapping.class);
        verify(mappingRepository).save(captor.capture());
        assertEquals("servicenow", captor.getValue().getSyncSource());
        assertEquals("SYNCED", captor.getValue().getSyncStatus());
    }

    @Test
    void pollUpdatesAndRetry_retriesFailedPayloads() {
        SyncCursor cursor = new SyncCursor("incident_sys_updated_on", "2026-11-28 09:00:00");
        when(cursorRepository.findById("incident_sys_updated_on")).thenReturn(Optional.of(cursor));
        when(client.fetchUpdatedIncidentsSince("2026-11-28 09:00:00", 50)).thenReturn(List.of());

        SyncErrorLog err = new SyncErrorLog("INCIDENT", "INC0010015", "sn-inc-1", "UPDATE",
                "{\"state\":\"2\"}", "timeout");
        when(errorLogRepository.findByResolvedFalseAndRetryCountLessThanOrderByIdAsc(5)).thenReturn(List.of(err));
        ServiceNowRemoteIncident inc = remote("sn-inc-1", "INC0010015", "2026-11-28 09:05:00");
        when(client.patchIncident(eq("sn-inc-1"), eq(Map.of("state", "2")))).thenReturn(inc);
        when(mappingRepository.findBySnSysId("sn-inc-1")).thenReturn(Optional.of(
                new IncidentSyncMapping("INC0010015", "sn-inc-1", "FAILED", "icc",
                        LocalDateTime.now().minusMinutes(1), "2026-11-28 09:00:00", null)));
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var cycle = syncService.pollUpdatesAndRetry();

        assertEquals(1, cycle.retriedCount());
        assertEquals(true, err.isResolved());
    }
}
