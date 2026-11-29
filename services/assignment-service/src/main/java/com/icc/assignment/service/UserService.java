package com.icc.assignment.service;

import com.icc.assignment.dto.AdminUserResponse;
import com.icc.assignment.dto.InternalDirectoryResponse;
import com.icc.assignment.dto.InternalDirectoryResponse.InternalGroupDto;
import com.icc.assignment.dto.InternalDirectoryResponse.InternalUserDto;
import com.icc.assignment.dto.RoleResponse;
import com.icc.assignment.dto.UserResponse;
import com.icc.assignment.dto.UserSummaryResponse;
import com.icc.assignment.servicenow.ServiceNowIdentityClient;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnDirectorySnapshot;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnUserRecord;
import com.icc.common.error.NotFoundException;
import com.icc.common.jwt.JwtClaims;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final ServiceNowIdentityClient identityClient;

    public UserService(ServiceNowIdentityClient identityClient) {
        this.identityClient = identityClient;
    }

    public UserResponse getMe(JwtClaims claims) {
        SnUserRecord user = identityClient.getDirectory(false).findUserBySysId(claims.userSysId())
                .orElseThrow(() -> new NotFoundException("User", claims.userSysId()));
        return AuthService.toUserResponse(user);
    }

    public List<UserSummaryResponse> listUsers() {
        return identityClient.getDirectory(false).users().stream()
                .map(u -> new UserSummaryResponse(
                        u.sysId(),
                        u.fullName(),
                        u.email(),
                        u.primaryGroupSysId(),
                        u.primaryGroupName(),
                        u.groupNames()))
                .toList();
    }

    public List<AdminUserResponse> listAdminUsers(boolean refresh) {
        return identityClient.getDirectory(refresh).users().stream()
                .map(u -> new AdminUserResponse(
                        u.sysId(),
                        u.fullName(),
                        u.email(),
                        u.primaryGroupSysId(),
                        u.primaryGroupName(),
                        u.groupNames(),
                        u.groupSysIds(),
                        u.roles(),
                        u.sysId(),
                        u.active(),
                        u.isGroupCompliant()))
                .toList();
    }

    public List<RoleResponse> listRoles(boolean refresh) {
        return identityClient.getDirectory(refresh).roles().stream()
                .map(r -> new RoleResponse(r.sysId(), r.name(), r.description()))
                .toList();
    }

    public InternalDirectoryResponse directory() {
        SnDirectorySnapshot snapshot = identityClient.getDirectory(false);
        List<InternalUserDto> users = snapshot.users().stream()
                .map(u -> new InternalUserDto(
                        u.sysId(), u.fullName(), u.email(), u.primaryGroupSysId(),
                        u.primaryGroupName(), u.groupNames(), u.groupSysIds(), u.roles()))
                .toList();
        List<InternalGroupDto> groups = snapshot.groups().stream()
                .map(g -> new InternalGroupDto(g.sysId(), g.name(), g.roles(), g.supportGroup()))
                .toList();
        return new InternalDirectoryResponse(users, groups, snapshot.loadedAt());
    }
}
