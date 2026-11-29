package com.icc.assignment.dto;

import java.time.Instant;
import java.util.List;

public record DirectoryComplianceResponse(
        boolean compliant,
        int checkedUsers,
        int checkedGroups,
        List<String> usersWithoutGroup,
        List<String> groupsWithoutRole,
        String source,
        Instant checkedAt) {
}
