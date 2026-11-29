package com.icc.incident.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;

public record ReassignRequest(
        @NotBlank @JsonAlias({"teamId", "snGroupSysId"}) String groupSysId) {
}
