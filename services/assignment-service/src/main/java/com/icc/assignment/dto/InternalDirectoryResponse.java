package com.icc.assignment.dto;

import java.time.Instant;
import java.util.List;

public record InternalDirectoryResponse(
        List<InternalUserDto> users,
        List<InternalGroupDto> groups,
        Instant syncedAt) {

    public record InternalUserDto(
            String snUserSysId,
            String fullName,
            String email,
            String primaryGroupSysId,
            String primaryGroupName,
            List<String> groups,
            List<String> groupSysIds,
            List<String> roles) {
    }

    public record InternalGroupDto(
            String snGroupSysId,
            String name,
            List<String> roles,
            boolean supportGroup) {
    }
}
