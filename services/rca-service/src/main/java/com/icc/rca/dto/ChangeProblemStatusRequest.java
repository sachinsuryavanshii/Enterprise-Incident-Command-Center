package com.icc.rca.dto;

import jakarta.validation.constraints.NotBlank;

public record ChangeProblemStatusRequest(@NotBlank String status) {
}
