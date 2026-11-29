package com.icc.assignment.dto;

import java.util.List;

public record UserResponse(
        String id,
        String username,
        String fullName,
        String email,
        String groupSysId,
        String group,
        List<String> groups,
        List<String> groupSysIds,
        List<String> roles,
        String snUserSysId,
        String snGroupSysId,
        boolean active) {
}
