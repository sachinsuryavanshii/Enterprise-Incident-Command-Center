package com.icc.assignment.service;

import com.icc.assignment.dto.AdminUserResponse;
import com.icc.assignment.dto.DirectoryComplianceResponse;
import com.icc.assignment.servicenow.ServiceNowIdentityClient;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnDirectorySnapshot;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnGroupRecord;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnRoleRecord;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnUserRecord;
import com.icc.common.audit.AuditService;
import com.icc.common.jwt.JwtClaims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private ServiceNowIdentityClient identityClient;
    @Mock
    private AuditService auditService;

    private UserService userService;
    private DirectoryComplianceService complianceService;

    @BeforeEach
    void setUp() {
        userService = new UserService(identityClient);
        complianceService = new DirectoryComplianceService(identityClient, auditService);
    }

    @Test
    void getMeAndDirectory_readFromServiceNowSnapshot() {
        SnGroupRecord net = new SnGroupRecord("sn-g-2", "Network", "Network", List.of("itil"), true);
        SnUserRecord sai = new SnUserRecord("sn-u-3", "sai.vivek@icc.com", "sai.vivek@icc.com",
                "Sai Vivek", true, false, List.of(net), List.of("itil"));
        when(identityClient.getDirectory(false)).thenReturn(new SnDirectorySnapshot(
                List.of(sai), List.of(net), List.of(new SnRoleRecord("r1", "itil", "ITIL")),
                Instant.now(), true));

        JwtClaims claims = new JwtClaims("sn-u-3", "sai.vivek@icc.com", "Sai Vivek",
                "Network", "sn-g-2", List.of("Network"), List.of("sn-g-2"), List.of("itil"));

        assertEquals("Sai Vivek", userService.getMe(claims).fullName());
        List<AdminUserResponse> adminUsers = userService.listAdminUsers(false);
        assertEquals(1, adminUsers.size());
        assertTrue(adminUsers.get(0).groupCompliant());
    }

    @Test
    void complianceCheck_flagsUsersWithoutGroupAndGroupsWithoutRoles() {
        SnGroupRecord badGroup = new SnGroupRecord("sn-g-99", "Broken_Group", "", List.of(), true);
        SnUserRecord orphan = new SnUserRecord("sn-u-99", "orphan@icc.com", "orphan@icc.com",
                "Orphan", true, false, List.of(), List.of());
        when(identityClient.getDirectory(true)).thenReturn(new SnDirectorySnapshot(
                List.of(orphan), List.of(badGroup), List.of(), Instant.now(), false));

        DirectoryComplianceResponse report = complianceService.evaluate(true);

        assertFalse(report.compliant());
        assertEquals(List.of("orphan@icc.com"), report.usersWithoutGroup());
        assertEquals(List.of("Broken_Group"), report.groupsWithoutRole());
    }
}
