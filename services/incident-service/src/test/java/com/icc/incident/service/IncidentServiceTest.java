package com.icc.incident.service;

import com.icc.common.audit.AuditService;
import com.icc.common.error.BadRequestException;
import com.icc.common.error.ConflictException;
import com.icc.common.error.ForbiddenException;
import com.icc.common.error.NotFoundException;
import com.icc.common.jwt.JwtClaims;
import com.icc.incident.client.AssignmentClient;
import com.icc.incident.client.MajorIncidentSyncClient;
import com.icc.incident.dto.AddCommentRequest;
import com.icc.incident.dto.ApproveMajorProposalRequest;
import com.icc.incident.dto.CreateIncidentRequest;
import com.icc.incident.dto.IncidentDetailResponse;
import com.icc.incident.dto.IncidentMetadataResponse.ChoiceOption;
import com.icc.incident.dto.IncidentResponse;
import com.icc.incident.dto.IncidentSubcategoriesResponse;
import com.icc.incident.dto.ProposeMajorIncidentRequest;
import com.icc.incident.dto.ReopenRequest;
import com.icc.incident.dto.RejectMajorProposalRequest;
import com.icc.incident.dto.UpdateIncidentRequest;
import com.icc.incident.entity.CommentType;
import com.icc.incident.entity.IncidentSyncMapping;
import com.icc.incident.repository.IncidentSyncMappingRepository;
import com.icc.incident.servicenow.ServiceNowClient;
import com.icc.incident.servicenow.ServiceNowDtos.PagedRemoteIncidents;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowJournalEntry;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowRemoteIncident;
import com.icc.incident.servicenow.ServiceNowSyncService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

    @Mock
    private ServiceNowClient client;
    @Mock
    private ServiceNowSyncService syncService;
    @Mock
    private IncidentSyncMappingRepository mappingRepository;
    @Mock
    private AssignmentClient assignmentClient;
    @Mock
    private MajorIncidentSyncClient majorIncidentSyncClient;
    @Mock
    private AuditService auditService;

    private IncidentService service;

    private final JwtClaims employeeRohan = new JwtClaims("sn-u-rohan", "rohan.mehta@icc.com", "Rohan Mehta",
            "Employee_ICC", "sn-g-emp", List.of("Employee_ICC"), List.of("sn-g-emp"),
            List.of("sn_incident_read", "catalog"));

    private final JwtClaims employeeAnanya = new JwtClaims("sn-u-ananya", "ananya.iyer@icc.com", "Ananya Iyer",
            "Employee_ICC", "sn-g-emp", List.of("Employee_ICC"), List.of("sn-g-emp"),
            List.of("sn_incident_read", "catalog"));

    private final JwtClaims itilSai = new JwtClaims("sn-u-sai", "sai.vivek@icc.com", "Sai Vivek",
            "Network", "sn-g-net", List.of("Network"), List.of("sn-g-net"), List.of("itil"));

    private final JwtClaims itilSachin = new JwtClaims("sn-u-sachin", "sachin.suryavanshi@icc.com", "Sachin Suryavanshi",
            "Database", "sn-g-db", List.of("Database"), List.of("sn-g-db"), List.of("itil"));

    private final JwtClaims adminMohit = new JwtClaims("sn-u-mohit", "mohit.bali@icc.com", "Mohit Bali",
            "Administration_ICC", "sn-g-admin", List.of("Administration_ICC"), List.of("sn-g-admin"),
            List.of("itil", "major_incident_manager", "problem_manager"));

    @BeforeEach
    void setUp() {
        service = new IncidentService(client, syncService, mappingRepository, assignmentClient,
                majorIncidentSyncClient, auditService);
    }

    private ServiceNowRemoteIncident remote(String groupSysId, String groupName, String callerSysId) {
        return remote(groupSysId, groupName, callerSysId, "vpn", "VPN");
    }

    private ServiceNowRemoteIncident remote(String groupSysId, String groupName, String callerSysId,
                                            String subcategory, String subcategoryLabel) {
        return remoteWithState("1", "New", groupSysId, groupName, callerSysId, subcategory, subcategoryLabel);
    }

    private ServiceNowRemoteIncident remoteWithState(String state, String stateLabel, String groupSysId,
                                                     String groupName, String callerSysId,
                                                     String subcategory, String subcategoryLabel) {
        return remoteWithMi(state, stateLabel, groupSysId, groupName, "", "", callerSysId,
                subcategory, subcategoryLabel, "", "", "", "", "", "", "", "", "");
    }

    private ServiceNowRemoteIncident remoteWithMi(String state, String stateLabel, String groupSysId,
                                                  String groupName, String assignedToSysId, String assignedToName,
                                                  String callerSysId, String subcategory, String subcategoryLabel,
                                                  String miState, String miNumber, String proposedBySysId,
                                                  String proposedByName, String proposedAt, String proposalReason,
                                                  String rejectionReason, String reviewedBySysId, String reviewedByName) {
        return new ServiceNowRemoteIncident("sn-inc-14", "INC0010014", "VPN down", "Switch down",
                state, stateLabel, "2", "2", "3", "Network", "network", subcategory, subcategoryLabel,
                groupSysId, groupName, assignedToSysId, assignedToName, callerSysId, "Rohan Mehta",
                "", "", miState, miNumber, proposedBySysId, proposedByName, proposedAt, proposalReason,
                rejectionReason, reviewedBySysId, reviewedByName, "", "", "", "INC0010014",
                "2026-11-28 09:00:00", "", "", "2026-11-28 09:00:00");
    }

    @Test
    void create_delegatesRoutingAndPriorityToServiceNowWithoutLocalAssignment() {
        ServiceNowRemoteIncident created = remote("sn-g-net", "Network", "sn-u-rohan");
        when(client.resolveCategoryValue("network")).thenReturn("network");
        when(client.fetchSubcategories("network")).thenReturn(new IncidentSubcategoriesResponse(
                "network", false, List.of(new ChoiceOption("vpn", "VPN"), new ChoiceOption("firewall", "Firewall"))));
        when(client.createIncident(any())).thenReturn(created);
        when(syncService.recordSynced(eq(created), eq("icc"), eq("sn-u-rohan"), eq("INCIDENT_CREATED")))
                .thenReturn(new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "icc",
                        LocalDateTime.now(), "2026-11-28 09:00:00", null));

        IncidentResponse resp = service.create(new CreateIncidentRequest(
                "VPN down", "Cannot connect", "network", "vpn", 2, 2), employeeRohan);

        assertEquals("INC0010014", resp.number());
        assertEquals("Network", resp.assignedGroupName());
        assertEquals("vpn", resp.subcategory());
        assertEquals("VPN", resp.subcategoryLabel());
        assertEquals(3, resp.priority());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(client).createIncident(payloadCaptor.capture());
        assertEquals("vpn", payloadCaptor.getValue().get("subcategory"));
        assertFalse(payloadCaptor.getValue().containsKey("priority"));
        assertFalse(payloadCaptor.getValue().containsKey("assignment_group"));
    }

    @Test
    void create_enforcesMandatoryAndValidSubcategoryFromServiceNow() {
        when(client.resolveCategoryValue("network")).thenReturn("network");
        when(client.fetchSubcategories("network")).thenReturn(new IncidentSubcategoriesResponse(
                "network", true, List.of(new ChoiceOption("vpn", "VPN"))));

        assertThrows(BadRequestException.class, () -> service.create(
                new CreateIncidentRequest("VPN down", "Cannot connect", "network", "", 2, 2), employeeRohan));
        assertThrows(BadRequestException.class, () -> service.create(
                new CreateIncidentRequest("VPN down", "Cannot connect", "network", "not_a_real_choice", 2, 2),
                employeeRohan));
    }

    @Test
    void update_validatesSubcategoryAndClearsStaleSubcategoryWhenCategoryChanges() {
        ServiceNowRemoteIncident existing = remote("sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        ServiceNowRemoteIncident updated = new ServiceNowRemoteIncident("sn-inc-14", "INC0010014", "DB down", "Switch down",
                "1", "New", "2", "2", "3", "Database", "database", "", "",
                "sn-g-db", "Database", "", "", "sn-u-rohan", "Rohan Mehta", "", "",
                "", "", "", "", "", "", "", "", "", "", "", "", "INC0010014",
                "2026-11-28 09:00:00", "", "", "2026-11-28 09:10:00");
        when(client.fetchIncident("INC0010014")).thenReturn(existing);
        when(client.resolveCategoryValue("network")).thenReturn("network");
        when(client.resolveCategoryValue("database")).thenReturn("database");
        when(client.fetchSubcategories("database")).thenReturn(new IncidentSubcategoriesResponse(
                "database", false, List.of(new ChoiceOption("db_connection", "DB Connection"))));
        when(client.patchIncident(eq("sn-inc-14"), any())).thenReturn(updated);
        when(syncService.recordSynced(eq(updated), eq("icc"), eq("sn-u-sai"), eq("INCIDENT_UPDATED")))
                .thenReturn(new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "icc",
                        LocalDateTime.now(), "2026-11-28 09:10:00", null));

        IncidentResponse res = service.update("INC0010014",
                new UpdateIncidentRequest("database", null, null, null, null, null, null, null, null, null),
                itilSai);

        assertEquals("Database", res.category());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> patchCaptor = ArgumentCaptor.forClass(Map.class);
        verify(client).patchIncident(eq("sn-inc-14"), patchCaptor.capture());
        assertEquals("database", patchCaptor.getValue().get("category"));
        assertEquals("", patchCaptor.getValue().get("subcategory"));
    }

    @Test
    void list_appliesCategoryAndSubcategoryFiltersToServiceNowQuery() {
        when(client.resolveCategoryValue("network")).thenReturn("network");
        when(client.queryIncidents(eq("assignment_groupINsn-g-net^ORcaller_id=sn-u-sai^ORassigned_to=sn-u-sai^category=network^subcategory=vpn^ORDERBYDESCsys_updated_on"),
                eq(0), eq(20))).thenReturn(new PagedRemoteIncidents(List.of(), 0));

        var page = service.list("team", null, "network", "vpn", null, 0, 20, itilSai);
        assertEquals(0, page.total());
    }

    @Test
    void get_employeeCannotViewAnotherEmployeesIncident_andWorkNotesFiltered() {
        ServiceNowRemoteIncident inc = remote("sn-g-net", "Network", "sn-u-rohan");
        when(client.fetchIncident("INC0010014")).thenReturn(inc);
        when(syncService.recordSynced(any(), any(), any(), any())).thenReturn(
                new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "servicenow",
                        LocalDateTime.now(), "2026-11-28 09:00:00", null));
        when(client.fetchIncidentSlas("sn-inc-14")).thenReturn(List.of());
        when(client.fetchIncidentJournalEntries("sn-inc-14")).thenReturn(List.of(
                new ServiceNowJournalEntry("j1", "sn-inc-14", "comments", "Public reply", "Sai Vivek", "2026-11-28 09:01:00"),
                new ServiceNowJournalEntry("j2", "sn-inc-14", "work_notes", "Internal secret", "Sai Vivek", "2026-11-28 09:02:00")));

        assertThrows(NotFoundException.class, () -> service.get("INC0010014", employeeAnanya));

        IncidentDetailResponse rohanDetail = service.get("INC0010014", employeeRohan);
        assertEquals(1, rohanDetail.comments().size());
        assertEquals("Public reply", rohanDetail.comments().get(0).body());
    }

    @Test
    void itilGroupIsolation_preventsOtherGroupEngineerFromViewingOrModifying() {
        ServiceNowRemoteIncident inc = remote("sn-g-net", "Network", "sn-u-rohan");
        when(client.fetchIncident("INC0010014")).thenReturn(inc);

        assertThrows(ForbiddenException.class, () -> service.get("INC0010014", itilSachin));
        assertThrows(ForbiddenException.class,
                () -> service.addComment("INC0010014", new AddCommentRequest(CommentType.COMMENT, "Hi"), itilSachin));
        assertThrows(ForbiddenException.class,
                () -> service.list("all", null, null, null, null, 0, 20, itilSai));
    }

    @Test
    void reopen_resolvedIncidentTransitionsToInProgressWithReason() {
        ServiceNowRemoteIncident resolved = remoteWithState("6", "Resolved", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        ServiceNowRemoteIncident reopened = remoteWithState("2", "In Progress", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        when(client.fetchIncident("INC0010014")).thenReturn(resolved);
        when(client.patchIncident(eq("sn-inc-14"), any())).thenReturn(reopened);
        when(syncService.recordSynced(eq(reopened), eq("icc"), eq("sn-u-sai"), eq("INCIDENT_REOPENED")))
                .thenReturn(new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "icc",
                        LocalDateTime.now(), "2026-11-28 09:30:00", null));

        IncidentResponse resp = service.reopen("INC0010014", new ReopenRequest("Tunnel dropped again"), itilSai);

        assertEquals("IN_PROGRESS", resp.state());
        assertEquals("In Progress", resp.stateLabel());
        assertFalse(resp.allowedActions().contains("REOPEN"));
        assertFalse(resp.allowedActions().contains("CLOSE"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> patchCaptor = ArgumentCaptor.forClass(Map.class);
        verify(client).patchIncident(eq("sn-inc-14"), patchCaptor.capture());
        assertEquals("2", patchCaptor.getValue().get("state"));
        assertEquals("Reopened in ICC by Sai Vivek: Tunnel dropped again", patchCaptor.getValue().get("comments"));
    }

    @Test
    void reopen_enforcesRoleGroupAndValidStateTransitions() {
        assertThrows(BadRequestException.class,
                () -> service.reopen("INC0010014", new ReopenRequest("   "), itilSai));

        ServiceNowRemoteIncident resolved = remoteWithState("6", "Resolved", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        when(client.fetchIncident("INC0010014")).thenReturn(resolved);
        assertThrows(ForbiddenException.class,
                () -> service.reopen("INC0010014", new ReopenRequest("Retry"), employeeRohan));
        assertThrows(ForbiddenException.class,
                () -> service.reopen("INC0010014", new ReopenRequest("Retry"), itilSachin));

        ServiceNowRemoteIncident closed = remoteWithState("7", "Closed", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        when(client.fetchIncident("INC0010014")).thenReturn(closed);
        assertThrows(ConflictException.class,
                () -> service.reopen("INC0010014", new ReopenRequest("Cannot reopen closed"), adminMohit));
        IncidentResponse closedView = service.toResponseWithMapping(closed);
        assertEquals("CLOSED", closedView.state());

        ServiceNowRemoteIncident inProgress = remoteWithState("2", "In Progress", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        when(client.fetchIncident("INC0010014")).thenReturn(inProgress);
        assertThrows(ConflictException.class,
                () -> service.reopen("INC0010014", new ReopenRequest("Not resolved yet"), adminMohit));

        ServiceNowRemoteIncident adminReopened = remoteWithState("2", "In Progress", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        when(client.fetchIncident("INC0010014")).thenReturn(resolved);
        when(client.patchIncident(eq("sn-inc-14"), any())).thenReturn(adminReopened);
        when(syncService.recordSynced(eq(adminReopened), eq("icc"), eq("sn-u-mohit"), eq("INCIDENT_REOPENED")))
                .thenReturn(new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "icc",
                        LocalDateTime.now(), "2026-11-28 09:35:00", null));
        IncidentResponse adminResp = service.reopen("INC0010014", new ReopenRequest("Admin override check"), adminMohit);
        assertEquals("IN_PROGRESS", adminResp.state());
    }

    @Test
    void allowedActions_exposesReopenOnlyInResolvedAndHidesActionsWhenClosed() {
        ServiceNowRemoteIncident resolved = remoteWithState("6", "Resolved", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        when(client.fetchIncident("INC0010014")).thenReturn(resolved);
        when(syncService.recordSynced(any(), any(), any(), any())).thenReturn(
                new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "servicenow",
                        LocalDateTime.now(), "2026-11-28 09:00:00", null));
        when(client.fetchIncidentSlas("sn-inc-14")).thenReturn(List.of());
        when(client.fetchIncidentJournalEntries("sn-inc-14")).thenReturn(List.of());

        IncidentDetailResponse resolvedDetail = service.get("INC0010014", itilSai);
        assertEquals(List.of("COMMENT", "UPDATE", "REASSIGN", "PULL", "REOPEN", "CLOSE"),
                resolvedDetail.incident().allowedActions());

        ServiceNowRemoteIncident closed = remoteWithState("7", "Closed", "sn-g-net", "Network", "sn-u-rohan", "vpn", "VPN");
        when(client.fetchIncident("INC0010014")).thenReturn(closed);
        IncidentDetailResponse closedDetail = service.get("INC0010014", itilSai);
        assertEquals(List.of("PULL"), closedDetail.incident().allowedActions());
    }

    @Test
    void proposeMajor_allowsAssignedItilEngineerAcrossAnyGroupAndRecordsWorkNoteAndAudit() {
        // Assign a Network-group incident to Database ITIL engineer Sachin -> Sachin must still be allowed to propose
        ServiceNowRemoteIncident inProgressCrossGroup = remoteWithMi(
                "2", "In Progress", "sn-g-net", "Network", "sn-u-sachin", "Sachin Suryavanshi",
                "sn-u-rohan", "vpn", "VPN", "", "", "", "", "", "", "", "", "");
        ServiceNowRemoteIncident proposed = remoteWithMi(
                "2", "In Progress", "sn-g-net", "Network", "sn-u-sachin", "Sachin Suryavanshi",
                "sn-u-rohan", "vpn", "VPN", "PROPOSED", "", "sn-u-sachin", "Sachin Suryavanshi",
                "2026-11-29 10:00:00", "Site-wide ERP downtime", "", "", "");

        when(client.fetchIncident("INC0010014")).thenReturn(inProgressCrossGroup);
        when(client.patchIncident(eq("sn-inc-14"), any())).thenReturn(proposed);
        when(syncService.recordSynced(eq(proposed), eq("icc"), eq("sn-u-sachin"), isNull()))
                .thenReturn(new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "icc",
                        LocalDateTime.now(), "2026-11-29 10:00:00", null));

        IncidentResponse resp = service.proposeMajor("INC0010014",
                new ProposeMajorIncidentRequest("Site-wide ERP downtime"), itilSachin);

        assertEquals("PROPOSED", resp.majorIncidentState());
        assertEquals("Site-wide ERP downtime", resp.majorProposalReason());
        assertFalse(resp.allowedActions().contains("PROPOSE_MAJOR"));
        verify(auditService).record(eq("sn-u-sachin"), eq("MAJOR_INCIDENT_PROPOSED"), eq("INCIDENT"),
                eq("INC0010014"), contains("Site-wide ERP downtime"));

        // Other ITIL engineer cannot propose incident assigned to Sachin, and employee cannot propose either
        assertThrows(ForbiddenException.class, () -> service.proposeMajor(
                "INC0010014", new ProposeMajorIncidentRequest("Me too"), itilSai));
        assertThrows(ForbiddenException.class, () -> service.proposeMajor(
                "INC0010014", new ProposeMajorIncidentRequest("Me too"), employeeRohan));
    }

    @Test
    void proposeMajor_rejectsNewOrAlreadyProposedOrAlreadyDeclared() {
        ServiceNowRemoteIncident newInc = remoteWithMi("1", "New", "sn-g-net", "Network", "sn-u-sai", "Sai Vivek",
                "sn-u-rohan", "vpn", "VPN", "", "", "", "", "", "", "", "", "");
        when(client.fetchIncident("INC0010014")).thenReturn(newInc);
        assertThrows(ConflictException.class, () -> service.proposeMajor(
                "INC0010014", new ProposeMajorIncidentRequest("Reason"), itilSai));

        ServiceNowRemoteIncident alreadyProposed = remoteWithMi("2", "In Progress", "sn-g-net", "Network",
                "sn-u-sai", "Sai Vivek", "sn-u-rohan", "vpn", "VPN",
                "PROPOSED", "", "sn-u-sai", "Sai Vivek", "2026-11-29 10:00:00", "Reason", "", "", "");
        when(client.fetchIncident("INC0010014")).thenReturn(alreadyProposed);
        assertThrows(ConflictException.class, () -> service.proposeMajor(
                "INC0010014", new ProposeMajorIncidentRequest("Another reason"), itilSai));
    }

    @Test
    void approveAndRejectMajorProposal_enforcesRoleSelfApprovalBanAndSyncs() {
        ServiceNowRemoteIncident proposedByMohit = remoteWithMi(
                "2", "In Progress", "sn-g-admin", "Administration_ICC", "sn-u-mohit", "Mohit Bali",
                "sn-u-rohan", "vpn", "VPN", "PROPOSED", "", "sn-u-mohit", "Mohit Bali",
                "2026-11-29 10:00:00", "Self-proposed", "", "", "");
        when(client.fetchIncident("INC0010014")).thenReturn(proposedByMohit);
        when(syncService.recordSynced(any(), any(), any(), any())).thenReturn(
                new IncidentSyncMapping("INC0010014", "sn-inc-14", "SYNCED", "servicenow",
                        LocalDateTime.now(), "2026-11-29 10:00:00", null));
        when(client.fetchIncidentSlas("sn-inc-14")).thenReturn(List.of());
        when(client.fetchIncidentJournalEntries("sn-inc-14")).thenReturn(List.of());

        IncidentDetailResponse mohitView = service.get("INC0010014", adminMohit);
        assertFalse(mohitView.incident().allowedActions().contains("APPROVE_MAJOR_PROPOSAL"));
        assertTrue(mohitView.incident().allowedActions().contains("REJECT_MAJOR_PROPOSAL"));
        assertThrows(ForbiddenException.class, () -> service.approveMajorProposal(
                "INC0010014", new ApproveMajorProposalRequest("Approving self", null), adminMohit));

        ServiceNowRemoteIncident proposedBySai = remoteWithMi(
                "2", "In Progress", "sn-g-net", "Network", "sn-u-sai", "Sai Vivek",
                "sn-u-rohan", "vpn", "VPN", "PROPOSED", "", "sn-u-sai", "Sai Vivek",
                "2026-11-29 10:00:00", "Core firewall outage", "", "", "");
        ServiceNowRemoteIncident declared = remoteWithMi(
                "2", "In Progress", "sn-g-net", "Network", "sn-u-sai", "Sai Vivek",
                "sn-u-rohan", "vpn", "VPN", "DECLARED", "MI-0001", "sn-u-sai", "Sai Vivek",
                "2026-11-29 10:00:00", "Core firewall outage", "", "sn-u-mohit", "Mohit Bali");

        when(client.fetchIncident("INC0010014")).thenReturn(proposedBySai);
        when(client.patchIncident(eq("sn-inc-14"), any())).thenReturn(declared);

        assertThrows(ForbiddenException.class, () -> service.approveMajorProposal(
                "INC0010014", new ApproveMajorProposalRequest("No role", null), itilSai));

        IncidentResponse approved = service.approveMajorProposal(
                "INC0010014", new ApproveMajorProposalRequest("Confirmed outage", null), adminMohit);
        assertEquals("DECLARED", approved.majorIncidentState());
        assertEquals("MI-0001", approved.majorIncidentNumber());
        verify(majorIncidentSyncClient).sync("sn-inc-14", "sn-u-mohit");
        verify(auditService).record(eq("sn-u-mohit"), eq("MAJOR_INCIDENT_PROPOSAL_APPROVED"), eq("INCIDENT"),
                eq("INC0010014"), contains("MI-0001"));

        ServiceNowRemoteIncident rejected = remoteWithMi(
                "2", "In Progress", "sn-g-net", "Network", "sn-u-sai", "Sai Vivek",
                "sn-u-rohan", "vpn", "VPN", "", "", "sn-u-sai", "Sai Vivek",
                "2026-11-29 10:00:00", "Core firewall outage", "Use redundant path", "sn-u-mohit", "Mohit Bali");
        when(client.fetchIncident("INC0010014")).thenReturn(proposedBySai);
        when(client.patchIncident(eq("sn-inc-14"), any())).thenReturn(rejected);

        assertThrows(BadRequestException.class, () -> service.rejectMajorProposal(
                "INC0010014", new RejectMajorProposalRequest("  "), adminMohit));
        IncidentResponse rejectedResp = service.rejectMajorProposal(
                "INC0010014", new RejectMajorProposalRequest("Use redundant path"), adminMohit);
        assertEquals(null, rejectedResp.majorIncidentState());
        assertEquals("IN_PROGRESS", rejectedResp.state());
        assertEquals("Use redundant path", rejectedResp.majorRejectionReason());
        verify(auditService).record(eq("sn-u-mohit"), eq("MAJOR_INCIDENT_PROPOSAL_REJECTED"), eq("INCIDENT"),
                eq("INC0010014"), contains("Use redundant path"));
    }
}
