package com.icc.assignment.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @JsonAlias("username")
        @NotBlank @Email String email,
        @NotBlank String password) {
}
