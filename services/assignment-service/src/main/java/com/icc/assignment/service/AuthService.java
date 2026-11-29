package com.icc.assignment.service;

import com.icc.assignment.dto.LoginRequest;
import com.icc.assignment.dto.LoginResponse;
import com.icc.assignment.dto.UserResponse;
import com.icc.assignment.exception.InvalidCredentialsException;
import com.icc.assignment.servicenow.ServiceNowIdentityClient;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnGroupRecord;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnUserRecord;
import com.icc.common.audit.AuditService;
import com.icc.common.error.ForbiddenException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Verifies Email + Password directly against ServiceNow REST API (no local password hashes,
 * no SSO/OAuth) and enforces Guideline 7 user-group-role compliance before issuing a JWT.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final ServiceNowIdentityClient identityClient;
    private final TokenService tokenService;
    private final AuditService auditService;

    public AuthService(ServiceNowIdentityClient identityClient,
                       TokenService tokenService,
                       AuditService auditService) {
        this.identityClient = identityClient;
        this.tokenService = tokenService;
        this.auditService = auditService;
    }

    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim();
        SnUserRecord user = identityClient.authenticateAndFetchUser(email, request.password())
                .orElse(null);

        if (user == null) {
            auditService.record(null, "LOGIN_FAILED", "USER", email,
                    "Invalid ServiceNow credentials or inactive account");
            throw new InvalidCredentialsException();
        }

        // Guideline 7: every user must belong to >= 1 group, and every group must have >= 1 role.
        if (user.groups() == null || user.groups().isEmpty()) {
            log.warn("Guideline 7 violation at login: user {} has no ServiceNow group", email);
            auditService.record(user.sysId(), "LOGIN_REJECTED_NO_GROUP", "USER", user.sysId(),
                    "User " + email + " has no group in ServiceNow");
            throw new ForbiddenException("Access denied: user has no assigned group in ServiceNow");
        }

        List<String> groupsWithoutRoles = user.groups().stream()
                .filter(g -> g.roles() == null || g.roles().isEmpty())
                .map(SnGroupRecord::name)
                .toList();
        if (!groupsWithoutRoles.isEmpty() || user.roles() == null || user.roles().isEmpty()) {
            log.warn("Guideline 7 violation at login: user {} group(s) without roles {}", email, groupsWithoutRoles);
            auditService.record(user.sysId(), "LOGIN_REJECTED_NO_ROLE", "USER", user.sysId(),
                    "Groups without roles in ServiceNow: " + groupsWithoutRoles);
            throw new ForbiddenException("Access denied: assigned group " + groupsWithoutRoles + " has no role in ServiceNow");
        }

        auditService.record(user.sysId(), "LOGIN_SUCCESS", "USER", user.sysId(),
                "Authenticated against ServiceNow; groups=" + user.groupNames());
        return new LoginResponse(tokenService.createToken(user), "Bearer",
                tokenService.expirySeconds(), toUserResponse(user));
    }

    static UserResponse toUserResponse(SnUserRecord user) {
        return new UserResponse(
                user.sysId(),
                user.email(),
                user.fullName(),
                user.email(),
                user.primaryGroupSysId(),
                user.primaryGroupName(),
                user.groupNames(),
                user.groupSysIds(),
                user.roles(),
                user.sysId(),
                user.primaryGroupSysId(),
                user.active());
    }
}
