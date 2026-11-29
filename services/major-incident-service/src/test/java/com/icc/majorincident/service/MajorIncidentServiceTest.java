package com.icc.majorincident.service;

import com.icc.common.audit.AuditService;
import com.icc.common.error.ConflictException;
import com.icc.common.jwt.JwtClaims;
import com.icc.majorincident.client.IncidentClient;
import com.icc.majorincident.client.IncidentClient.IncidentDto;
import com.icc.majorincident.dto.DeclareMajorIncidentRequest;
import com.icc.majorincident.dto.MajorIncidentResponse;
import com.icc.majorincident.dto.TimelineEntryResponse;
import com.icc.majorincident.entity.MajorIncidentSyncMapping;
import com.icc.majorincident.repository.MajorIncidentSyncMappingRepository;
import com.icc.majorincident.servicenow.ServiceNowMajorIncidentClient;
import com.icc.majorincident.servicenow.ServiceNowMajorIncidentClient.PagedMajorIncidents;
import com.icc.majorincident.servicenow.ServiceNowMajorIncidentClient.SnMajorIncident;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MajorIncidentServiceTest {

    @Mock
    private ServiceNowMajorIncidentClient snClient;
    @Mock
    private MajorIncidentSyncMappingRepository mappingRepository;
    @Mock
    private IncidentClient incidentClient;
    @Mock
    private AuditService auditService;

    private MajorIncidentService service;
    private final JwtClaims mim = new JwtClaims("sn-u-mohit", "mohit.bali@icc.com", "Mohit Bali",
            "Administration_ICC", "sn-g-adm", List.of("Administration_ICC"), List.of("sn-g-adm"),
            List.of("itil", "major_incident_manager", "problem_manager"));

    @BeforeEach
    void setUp() {
        service = new MajorIncidentService(snClient, mappingRepository, incidentClient, auditService);
    }

    private SnMajorIncident snMi(String status) {
        return new SnMajorIncident("sn-inc-1", "INC0010001", "MI-0001", "Core outage", "All offices offline",
                "1", "In Progress", "sn-u-mohit", "Mohit Bali", status,
                "sn-u-sai", "Sai Vivek", "2026-11-28 08:50:00", "WAN outage",
                "sn-u-mohit", "Mohit Bali", "2026-11-28 09:00:00", "", "", "2026-11-28 09:00:00");
    }

    @Test
    void declare_patchesServiceNowWithCommanderDefaultAndRecordsSyncMapping() {
        when(incidentClient.get("INC0010001")).thenReturn(new IncidentDto(
                "sn-inc-1", "INC0010001", "Core outage", 1, "IN_PROGRESS", "In Progress",
                "sn-u-rohan", "sn-g-net", "sn-u-sai", "", ""));
        when(snClient.patch(eq("sn-inc-1"), any())).thenReturn(snMi("DECLARED"));
        when(mappingRepository.findBySnSysId("sn-inc-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MajorIncidentResponse response = service.declare(
                new DeclareMajorIncidentRequest("INC0010001", "Core outage", "All offices offline", null), mim);

        assertEquals("INC0010001", response.incidentNumber());
        assertEquals("DECLARED", response.status());
        assertEquals("sn-u-mohit", response.commanderSysId());
        assertEquals(List.of("MITIGATING"), response.allowedNextStatuses());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> patchCaptor = ArgumentCaptor.forClass(Map.class);
        verify(snClient).patch(eq("sn-inc-1"), patchCaptor.capture());
        assertEquals("DECLARED", patchCaptor.getValue().get("u_major_incident_state"));
        assertEquals("sn-u-mohit", patchCaptor.getValue().get("u_major_commander"));
    }

    @Test
    void addTimelineEntry_writesWorkNoteToServiceNow() {
        when(snClient.fetch("INC0010001")).thenReturn(snMi("DECLARED"));
        when(mappingRepository.findBySnSysId("sn-inc-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TimelineEntryResponse entry = service.addTimelineEntry("INC0010001", "Failover started", mim);

        assertEquals("UPDATE", entry.entryType());
        assertEquals("Failover started", entry.text());
        verify(snClient).patch("sn-inc-1", Map.of("work_notes", "[MI-TIMELINE][UPDATE] Failover started"));
    }

    @Test
    void changeStatus_delegatesTransitionToServiceNow() {
        when(snClient.fetch("INC0010001")).thenReturn(snMi("DECLARED"));
        when(snClient.patch("sn-inc-1", Map.of("u_major_incident_state", "MITIGATING"))).thenReturn(snMi("MITIGATING"));
        when(mappingRepository.findBySnSysId("sn-inc-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MajorIncidentResponse updated = service.changeStatus("INC0010001", "MITIGATING", mim);

        assertEquals("MITIGATING", updated.status());
        assertEquals(List.of("RESOLVED"), updated.allowedNextStatuses());
    }

    @Test
    void declare_blocksWhenServiceNowIncidentAlreadyMajor() {
        when(incidentClient.get("INC0010001")).thenReturn(new IncidentDto(
                "sn-inc-1", "INC0010001", "Core outage", 1, "IN_PROGRESS", "In Progress",
                "sn-u-rohan", "sn-g-net", "sn-u-sai", "DECLARED", ""));

        assertThrows(ConflictException.class, () -> service.declare(
                new DeclareMajorIncidentRequest("INC0010001", "Core outage", "Impact", null), mim));
    }

    @Test
    void stats_aggregatesFromServiceNowMajorIncidents() {
        when(snClient.query("u_major_incident_stateINDECLARED,MITIGATING,RESOLVED,CLOSED", 0, 200))
                .thenReturn(new PagedMajorIncidents(List.of(snMi("DECLARED"), snMi("CLOSED")), 2));

        var stats = service.stats();

        assertEquals(2, stats.total());
        assertEquals(1, stats.active());
    }

    @Test
    void list_excludesPendingProposalsFromDeclaredMajorIncidents() {
        var page = service.list("PROPOSED", 0, 20);
        assertEquals(0, page.total());
        assertEquals(List.of(), page.items());
    }

    @Test
    void syncFromServiceNow_recordsMappingAndAuditForApprovedMajorIncident() {
        when(snClient.fetch("sn-inc-1")).thenReturn(snMi("DECLARED"));
        when(mappingRepository.findBySnSysId("sn-inc-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MajorIncidentResponse synced = service.syncFromServiceNow("sn-inc-1", "sn-u-mohit");

        assertEquals("MI-0001", synced.majorIncidentNumber());
        assertEquals("DECLARED", synced.status());
        verify(mappingRepository).save(any());
        verify(auditService).record("sn-u-mohit", "MAJOR_INCIDENT_DECLARED", "MAJOR_INCIDENT",
                "INC0010001", "Major Incident MI-0001 approved & synced");
    }

    @Test
    void syncFromServiceNow_rejectsPendingProposal() {
        when(snClient.fetch("sn-inc-1")).thenReturn(snMi("PROPOSED"));
        assertThrows(ConflictException.class, () -> service.syncFromServiceNow("sn-inc-1", "sn-u-mohit"));
    }
}
