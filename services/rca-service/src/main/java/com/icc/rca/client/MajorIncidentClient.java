package com.icc.rca.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "major-incident-service")
public interface MajorIncidentClient {

    @GetMapping("/internal/major-incidents/{id}")
    MajorIncidentDto get(@PathVariable("id") String id);

    record MajorIncidentDto(String snSysId, String incidentNumber, String majorIncidentNumber, String summary, String status) {
    }
}
