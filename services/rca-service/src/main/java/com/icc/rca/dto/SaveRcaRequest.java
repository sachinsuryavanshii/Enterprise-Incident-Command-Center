package com.icc.rca.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveRcaRequest(
        @NotBlank @Size(max = 4000) String rootCause,
        @NotBlank @Size(max = 120) String rootCauseCategory,
        @Size(max = 4000) String workaround) {
}
