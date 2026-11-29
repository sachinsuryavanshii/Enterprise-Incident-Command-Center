package com.icc.majorincident.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "incident-service")
public interface IncidentClient {

    @GetMapping("/internal/incidents/{id}")
    IncidentDto get(@PathVariable("id") String id);

    record IncidentDto(
            String snSysId,
            String number,
            String shortDescription,
            int priority,
            String state,
            String stateLabel,
            String reporterSysId,
            String assignedGroupSysId,
            String assignedToSysId,
            String majorIncidentState,
            String linkedProblemSysId) {
    }
}
