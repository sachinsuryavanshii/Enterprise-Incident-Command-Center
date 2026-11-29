package com.icc.assignment.service;

import com.icc.assignment.dto.LoginRequest;
import com.icc.assignment.dto.LoginResponse;
import com.icc.assignment.exception.InvalidCredentialsException;
import com.icc.assignment.servicenow.ServiceNowIdentityClient;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnGroupRecord;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnUserRecord;
import com.icc.common.audit.AuditService;
import com.icc.common.error.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private ServiceNowIdentityClient identityClient;
    @Mock
    private TokenService tokenService;
    @Mock
    private AuditService auditService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(identityClient, tokenService, auditService);
    }

    @Test
    void login_validCredentialsAgainstServiceNow_issuesJwtAndAudits() {
        SnGroupRecord net = new SnGroupRecord("sn-g-2", "Network", "Network team", List.of("itil"), true);
        SnUserRecord user = new SnUserRecord("sn-u-3", "sai.vivek@icc.com", "sai.vivek@icc.com",
                "Sai Vivek", true, false, List.of(net), List.of("itil"));
        when(identityClient.authenticateAndFetchUser("sai.vivek@icc.com", "iccDemo@2026"))
                .thenReturn(Optional.of(user));
        when(tokenService.createToken(user)).thenReturn("jwt-abc");
        when(tokenService.expirySeconds()).thenReturn(3600L);

        LoginResponse response = authService.login(new LoginRequest("sai.vivek@icc.com", "iccDemo@2026"));

        assertEquals("jwt-abc", response.token());
        assertEquals("Network", response.user().group());
        assertEquals(List.of("itil"), response.user().roles());
        verify(auditService).record("sn-u-3", "LOGIN_SUCCESS", "USER", "sn-u-3",
                "Authenticated against ServiceNow; groups=[Network]");
    }

    @Test
    void login_wrongPassword_throws401AndAuditsFailure() {
        when(identityClient.authenticateAndFetchUser("sai.vivek@icc.com", "bad"))
                .thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("sai.vivek@icc.com", "bad")));
        verify(auditService).record(null, "LOGIN_FAILED", "USER", "sai.vivek@icc.com",
                "Invalid ServiceNow credentials or inactive account");
    }

    @Test
    void login_userWithoutGroup_isRejectedByGuideline7() {
        SnUserRecord orphan = new SnUserRecord("sn-u-9", "orphan@icc.com", "orphan@icc.com",
                "Orphan User", true, false, List.of(), List.of("itil"));
        when(identityClient.authenticateAndFetchUser("orphan@icc.com", "iccDemo@2026"))
                .thenReturn(Optional.of(orphan));

        assertThrows(ForbiddenException.class,
                () -> authService.login(new LoginRequest("orphan@icc.com", "iccDemo@2026")));
        verify(auditService).record("sn-u-9", "LOGIN_REJECTED_NO_GROUP", "USER", "sn-u-9",
                "User orphan@icc.com has no group in ServiceNow");
    }

    @Test
    void login_userWhoseGroupHasNoRoles_isRejectedByGuideline7() {
        SnGroupRecord emptyRoleGroup = new SnGroupRecord("sn-g-9", "Empty_Group", "No roles", List.of(), true);
        SnUserRecord user = new SnUserRecord("sn-u-10", "norole@icc.com", "norole@icc.com",
                "No Role", true, false, List.of(emptyRoleGroup), List.of());
        when(identityClient.authenticateAndFetchUser("norole@icc.com", "iccDemo@2026"))
                .thenReturn(Optional.of(user));

        assertThrows(ForbiddenException.class,
                () -> authService.login(new LoginRequest("norole@icc.com", "iccDemo@2026")));
        verify(auditService).record("sn-u-10", "LOGIN_REJECTED_NO_ROLE", "USER", "sn-u-10",
                "Groups without roles in ServiceNow: [Empty_Group]");
    }
}
