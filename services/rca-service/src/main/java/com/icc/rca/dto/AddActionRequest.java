package com.icc.rca.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record AddActionRequest(
        @NotBlank @Size(max = 4000) String description,
        @NotBlank String ownerSysId,
        @NotNull @FutureOrPresent LocalDate dueDate) {
}
