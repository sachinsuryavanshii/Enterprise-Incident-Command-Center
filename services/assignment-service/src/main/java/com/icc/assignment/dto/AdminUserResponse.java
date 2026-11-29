package com.icc.assignment.dto;

import java.util.List;

public record AdminUserResponse(
        String id,
        String fullName,
        String email,
        String groupSysId,
        String group,
        List<String> groups,
        List<String> groupSysIds,
        List<String> roles,
        String snUserSysId,
        boolean active,
        boolean groupCompliant) {
}
