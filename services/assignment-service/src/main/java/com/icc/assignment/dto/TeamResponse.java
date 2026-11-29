package com.icc.assignment.dto;

import java.util.List;

public record TeamResponse(
        String id,
        String name,
        String description,
        String snGroupSysId,
        List<String> roles,
        boolean supportGroup,
        boolean roleCompliant) {
}
