package com.icc.rca.service;

import com.icc.common.audit.AuditService;
import com.icc.common.error.ConflictException;
import com.icc.common.jwt.JwtClaims;
import com.icc.rca.client.IncidentClient;
import com.icc.rca.client.IncidentClient.IncidentDto;
import com.icc.rca.client.MajorIncidentClient;
import com.icc.rca.dto.ActionResponse;
import com.icc.rca.dto.AddActionRequest;
import com.icc.rca.dto.CreateProblemRequest;
import com.icc.rca.dto.ProblemCommentRequest;
import com.icc.rca.dto.ProblemCommentResponse;
import com.icc.rca.dto.ProblemMetadataResponse;
import com.icc.rca.dto.ProblemResponse;
import com.icc.rca.dto.ProblemResponse.StatusChoice;
import com.icc.rca.dto.SaveRcaRequest;
import com.icc.rca.entity.ProblemSyncMapping;
import com.icc.rca.repository.ProblemSyncMappingRepository;
import com.icc.rca.servicenow.ServiceNowProblemClient;
import com.icc.rca.servicenow.ServiceNowProblemClient.PagedProblems;
import com.icc.rca.servicenow.ServiceNowProblemClient.SnProblemRecord;
import com.icc.rca.servicenow.ServiceNowProblemClient.SnProblemTaskRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProblemServiceTest {

    @Mock
    private ServiceNowProblemClient snClient;
    @Mock
    private ProblemSyncMappingRepository mappingRepository;
    @Mock
    private IncidentClient incidentClient;
    @Mock
    private MajorIncidentClient majorIncidentClient;
    @Mock
    private AuditService auditService;

    private ProblemService service;
    private final JwtClaims problemManager = new JwtClaims("sn-u-mohit", "mohit.bali@icc.com", "Mohit Bali",
            "Administration_ICC", "sn-g-adm", List.of("Administration_ICC"), List.of("sn-g-adm"),
            List.of("itil", "major_incident_manager", "problem_manager"));

    @BeforeEach
    void setUp() {
        service = new ProblemService(snClient, mappingRepository, incidentClient, majorIncidentClient, auditService);
    }

    private SnProblemRecord snProblem(String stateCode, String label) {
        return new SnProblemRecord("sn-prb-1", "PRB0010001", "Recurring SAN outage",
                "Storage latency", stateCode, label, "Faulty firmware", "Updated firmware",
                "Failover path", "Infrastructure", "sn-inc-1", "INC0010001", "MI-0001", false,
                "sn-u-mohit", "Mohit Bali", "2026-11-28 08:00:00", "2026-11-28 09:00:00", "");
    }

    @Test
    void create_createsInServiceNowLinksIncidentsAndRecordsMapping() {
        when(incidentClient.get("INC0010001")).thenReturn(new IncidentDto(
                "sn-inc-1", "INC0010001", "SAN slow", 1, "RESOLVED", "Resolved",
                "u6", "g3", "u4", "", ""));
        SnProblemRecord created = snProblem("101", "New");
        when(snClient.createProblem(any())).thenReturn(created);
        when(snClient.metadata()).thenReturn(new ProblemMetadataResponse(
                List.of(new StatusChoice("101", "New"), new StatusChoice("102", "Assess"),
                        new StatusChoice("103", "Root Cause Analysis")),
                List.of(),
                List.of(new StatusChoice("Network", "Network"))));
        when(mappingRepository.findBySnSysId("sn-prb-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ProblemResponse resp = service.create(new CreateProblemRequest(
                "Recurring SAN outage", "Storage latency", List.of("INC0010001"), null), problemManager);

        assertEquals("PRB0010001", resp.number());
        assertEquals(List.of("102", "103"), resp.nextStates().stream().map(StatusChoice::value).toList());
        verify(snClient).linkIncidentToProblem("sn-inc-1", "sn-prb-1");
    }

    @Test
    void saveRcaAndAddAction_delegateDirectlyToServiceNow() {
        SnProblemRecord prb = snProblem("103", "Root Cause Analysis");
        when(snClient.fetchProblem("PRB0010001")).thenReturn(prb);
        when(snClient.patchProblem(any(), any())).thenReturn(prb);
        when(snClient.metadata()).thenReturn(new ProblemMetadataResponse(List.of(), List.of(), List.of()));
        when(mappingRepository.findBySnSysId("sn-prb-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ProblemResponse rca = service.saveRca("PRB0010001",
                new SaveRcaRequest("Faulty firmware", "Infrastructure", "Failover path"), problemManager);
        assertEquals("Infrastructure", rca.rootCauseCategory());

        when(snClient.createTask(any())).thenReturn(new SnProblemTaskRecord(
                "sn-ptask-1", "PTASK0010001", "sn-prb-1", "Upgrade firmware",
                "sn-u-mohit", "Mohit Bali", "2026-12-01", "151", "New"));
        ActionResponse act = service.addAction("PRB0010001",
                new AddActionRequest("Upgrade firmware", "sn-u-mohit", LocalDate.now().plusDays(1)), problemManager);
        assertEquals("PTASK0010001", act.number());
    }

    @Test
    void changeStatus_forwardsTargetStateToServiceNowWithoutLocalStateMachine() {
        when(snClient.fetchProblem("PRB0010001")).thenReturn(snProblem("106", "Resolved"));
        when(snClient.transitionProblem(eq("sn-prb-1"), eq("107"), eq("sn-u-mohit"), any()))
                .thenReturn(snProblem("107", "Closed"));
        when(snClient.metadata()).thenReturn(new ProblemMetadataResponse(
                List.of(new StatusChoice("101", "New"), new StatusChoice("106", "Resolved"),
                        new StatusChoice("107", "Closed")),
                List.of(), List.of()));
        when(mappingRepository.findBySnSysId("sn-prb-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ProblemResponse closed = service.changeStatus("PRB0010001", "CLOSED", problemManager);
        assertEquals("107", closed.stateCode());
        assertTrue(closed.nextStates().isEmpty());
    }

    @Test
    void addCommentAndRejectClosedEdits_enforcesServiceNowWorkflow() {
        SnProblemRecord openPrb = snProblem("103", "Root Cause Analysis");
        when(snClient.fetchProblem("PRB0010001")).thenReturn(openPrb);
        when(mappingRepository.findBySnSysId("sn-prb-1")).thenReturn(Optional.empty());
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ProblemCommentResponse c = service.addComment("PRB0010001",
                new ProblemCommentRequest("Checking BGP logs", "COMMENT"), problemManager);
        assertEquals("COMMENT", c.type());
        verify(snClient).addComment("sn-prb-1", "COMMENT", "[Mohit Bali] Checking BGP logs");
        verify(auditService).record(eq("sn-u-mohit"), eq("PROBLEM_COMMENT_ADDED"), eq("PROBLEM"),
                eq("PRB0010001"), contains("Checking BGP logs"));

        SnProblemRecord closedPrb = snProblem("107", "Closed");
        when(snClient.fetchProblem("PRB0010001")).thenReturn(closedPrb);
        assertThrows(ConflictException.class, () -> service.saveRca(
                "PRB0010001", new SaveRcaRequest("Edit closed", "Network", ""), problemManager));
    }

    @Test
    void stats_aggregatesLiveFromServiceNow() {
        when(snClient.queryProblems("ORDERBYDESCsys_updated_on", 0, 200))
                .thenReturn(new PagedProblems(List.of(snProblem("103", "Root Cause Analysis"), snProblem("107", "Closed")), 2));
        when(snClient.countOpenTasks()).thenReturn(3L);

        var stats = service.stats();

        assertEquals(2, stats.total());
        assertEquals(1, stats.open());
        assertEquals(3, stats.openActions());
    }

    @Test
    void pollUpdatesFromServiceNow_updatesOnlyChangedSyncMappings() {
        SnProblemRecord changed = snProblem("103", "Root Cause Analysis");
        ProblemSyncMapping stale = new ProblemSyncMapping("PRB0010001", "sn-prb-1", "icc", "2026-11-28 08:30:00");
        when(snClient.queryProblems("ORDERBYDESCsys_updated_on", 0, 50))
                .thenReturn(new PagedProblems(List.of(changed), 1));
        when(mappingRepository.findBySnSysIdIn(List.of("sn-prb-1"))).thenReturn(List.of(stale));
        when(mappingRepository.findBySnSysId("sn-prb-1")).thenReturn(Optional.of(stale));
        when(mappingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.pollUpdatesFromServiceNow();

        verify(mappingRepository).save(stale);
        assertEquals("servicenow", stale.getSyncSource());
        assertEquals("2026-11-28 09:00:00", stale.getSnUpdatedOn());
    }
}
