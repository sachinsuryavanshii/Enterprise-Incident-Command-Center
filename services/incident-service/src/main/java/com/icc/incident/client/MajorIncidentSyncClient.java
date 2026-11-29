package com.icc.incident.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "major-incident-service")
public interface MajorIncidentSyncClient {

    @PostMapping("/internal/major-incidents/sync/{sysId}")
    void sync(@PathVariable("sysId") String sysId,
              @RequestParam(value = "actorSysId", required = false) String actorSysId);
}
