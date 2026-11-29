package com.icc.rca.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateActionRequest(@NotBlank String status) {
}
