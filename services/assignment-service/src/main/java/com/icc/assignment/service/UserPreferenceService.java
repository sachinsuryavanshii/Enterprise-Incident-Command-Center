package com.icc.assignment.service;

import com.icc.assignment.dto.UserPreferenceResponse;
import com.icc.assignment.dto.UserPreferenceResponse.UpdatePreferenceRequest;
import com.icc.assignment.entity.UserPreference;
import com.icc.assignment.repository.UserPreferenceRepository;
import com.icc.common.jwt.JwtClaims;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserPreferenceService {

    private final UserPreferenceRepository repository;

    public UserPreferenceService(UserPreferenceRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public UserPreferenceResponse getForUser(JwtClaims caller) {
        return repository.findById(caller.userSysId())
                .map(UserPreferenceService::toResponse)
                .orElseGet(() -> new UserPreferenceResponse(caller.userSysId(), null, 10, false, null));
    }

    @Transactional
    public UserPreferenceResponse updateForUser(JwtClaims caller, UpdatePreferenceRequest request) {
        UserPreference pref = repository.findById(caller.userSysId())
                .orElseGet(() -> new UserPreference(caller.userSysId(), null, 10, false));
        String dash = request.defaultDashboard() != null ? request.defaultDashboard().trim() : pref.getDefaultDashboard();
        int refresh = request.refreshIntervalSeconds() != null
                ? request.refreshIntervalSeconds() : pref.getRefreshIntervalSeconds();
        boolean compact = request.compactMode() != null ? request.compactMode() : pref.isCompactMode();
        pref.update(dash, refresh, compact);
        return toResponse(repository.save(pref));
    }

    private static UserPreferenceResponse toResponse(UserPreference pref) {
        return new UserPreferenceResponse(pref.getUserSysId(), pref.getDefaultDashboard(),
                pref.getRefreshIntervalSeconds(), pref.isCompactMode(), pref.getUpdatedAt());
    }
}
