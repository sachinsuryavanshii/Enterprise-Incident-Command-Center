package com.icc.majorincident.controller;

import com.icc.majorincident.dto.InternalMajorIncidentResponse;
import com.icc.majorincident.dto.MajorIncidentResponse;
import com.icc.majorincident.dto.MajorIncidentStatsResponse;
import com.icc.majorincident.service.MajorIncidentService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Service-to-service endpoints. The gateway has no route for /internal. */
@RestController
@RequestMapping("/internal/major-incidents")
public class InternalMajorIncidentController {

    private final MajorIncidentService service;

    public InternalMajorIncidentController(MajorIncidentService service) {
        this.service = service;
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('GROUP_Administration_ICC')")
    public MajorIncidentStatsResponse stats() {
        return service.stats();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('major_incident_manager', 'problem_manager')")
    public InternalMajorIncidentResponse get(@PathVariable String id) {
        return service.getInternal(id);
    }

    @PostMapping("/sync/{sysId}")
    @PreAuthorize("hasRole('major_incident_manager')")
    public MajorIncidentResponse sync(@PathVariable String sysId,
                                      @RequestParam(required = false) String actorSysId) {
        return service.syncFromServiceNow(sysId, actorSysId);
    }
}
