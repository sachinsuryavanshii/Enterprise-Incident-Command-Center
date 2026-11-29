package com.icc.assignment.controller;

import com.icc.assignment.dto.UserPreferenceResponse;
import com.icc.assignment.dto.UserPreferenceResponse.UpdatePreferenceRequest;
import com.icc.assignment.service.UserPreferenceService;
import com.icc.common.jwt.JwtClaims;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/preferences")
public class UserPreferenceController {

    private final UserPreferenceService preferenceService;

    public UserPreferenceController(UserPreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @GetMapping
    public UserPreferenceResponse get(@AuthenticationPrincipal JwtClaims caller) {
        return preferenceService.getForUser(caller);
    }

    @PutMapping
    public UserPreferenceResponse update(@AuthenticationPrincipal JwtClaims caller,
                                         @Valid @RequestBody UpdatePreferenceRequest request) {
        return preferenceService.updateForUser(caller, request);
    }
}
