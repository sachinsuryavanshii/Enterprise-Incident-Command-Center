package com.icc.common.jwt;

import java.util.List;

/**
 * Verified JWT claims sourced from ServiceNow identities, groups, and roles.
 * Represents users and groups exclusively via ServiceNow sys_ids and names.
 */
public record JwtClaims(
        String userSysId,
        String email,
        String fullName,
        String group,
        String groupSysId,
        List<String> groups,
        List<String> groupSysIds,
        List<String> roles
) {
    public JwtClaims {
        groups = groups == null ? List.of() : List.copyOf(groups);
        groupSysIds = groupSysIds == null ? List.of() : List.copyOf(groupSysIds);
        roles = roles == null ? List.of() : List.copyOf(roles);
    }

    public String userId() {
        return userSysId;
    }

    public String username() {
        return email;
    }

    public boolean hasRole(String roleName) {
        return roleName != null && roles.stream().anyMatch(r -> r.equalsIgnoreCase(roleName));
    }

    public boolean hasAnyRole(String... roleNames) {
        if (roleNames == null) {
            return false;
        }
        for (String roleName : roleNames) {
            if (hasRole(roleName)) {
                return true;
            }
        }
        return false;
    }

    public boolean inGroup(String groupName) {
        if (groupName == null) {
            return false;
        }
        if (group != null && group.equalsIgnoreCase(groupName)) {
            return true;
        }
        return groups.stream().anyMatch(g -> g.equalsIgnoreCase(groupName));
    }

    public boolean belongsToGroupSysId(String snGroupSysId) {
        if (snGroupSysId == null || snGroupSysId.isBlank()) {
            return false;
        }
        if (groupSysId != null && groupSysId.equalsIgnoreCase(snGroupSysId)) {
            return true;
        }
        return groupSysIds.stream().anyMatch(id -> id.equalsIgnoreCase(snGroupSysId));
    }

    public boolean belongsToGroup(String groupSysIdOrName) {
        return belongsToGroupSysId(groupSysIdOrName) || inGroup(groupSysIdOrName);
    }

    public boolean isAdmin() {
        return inGroup(Roles.GROUP_ADMINISTRATION_ICC)
                || (hasRole(Roles.ITIL)
                && hasRole(Roles.MAJOR_INCIDENT_MANAGER)
                && hasRole(Roles.PROBLEM_MANAGER));
    }

    public boolean isItilEngineer() {
        return hasRole(Roles.ITIL) && !isAdmin();
    }

    public boolean isEmployee() {
        return !hasRole(Roles.ITIL);
    }
}
