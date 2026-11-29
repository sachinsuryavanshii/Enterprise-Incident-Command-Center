package com.icc.assignment.service;

import com.icc.assignment.dto.DirectoryComplianceResponse;
import com.icc.assignment.servicenow.ServiceNowIdentityClient;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnDirectorySnapshot;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnGroupRecord;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnUserRecord;
import com.icc.common.audit.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Guideline 7 enforcement: validates that every ServiceNow user belongs to at least
 * one group and every group has at least one role. Runs at startup and powers /actuator/health.
 */
@Service
public class DirectoryComplianceService {

    private static final Logger log = LoggerFactory.getLogger(DirectoryComplianceService.class);

    private final ServiceNowIdentityClient identityClient;
    private final AuditService auditService;
    private volatile DirectoryComplianceResponse lastReport;

    public DirectoryComplianceService(ServiceNowIdentityClient identityClient, AuditService auditService) {
        this.identityClient = identityClient;
        this.auditService = auditService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void verifyOnStartup() {
        try {
            DirectoryComplianceResponse report = evaluate(true);
            if (report.compliant()) {
                log.info("Guideline 7 RBAC compliance check PASSED ({} users, {} groups verified in ServiceNow)",
                        report.checkedUsers(), report.checkedGroups());
            } else {
                log.error("Guideline 7 RBAC compliance VIOLATIONS detected: usersWithoutGroup={}, groupsWithoutRole={}",
                        report.usersWithoutGroup(), report.groupsWithoutRole());
            }
        } catch (Exception ex) {
            log.warn("Unable to run ServiceNow RBAC compliance check at startup: {}", ex.getMessage());
        }
    }

    public DirectoryComplianceResponse evaluate(boolean forceRefresh) {
        SnDirectorySnapshot snapshot = identityClient.getDirectory(forceRefresh);
        List<String> usersWithoutGroup = snapshot.users().stream()
                .filter(u -> u.groups() == null || u.groups().isEmpty())
                .map(SnUserRecord::email)
                .toList();
        List<String> groupsWithoutRole = snapshot.groups().stream()
                .filter(g -> g.roles() == null || g.roles().isEmpty())
                .map(SnGroupRecord::name)
                .toList();
        boolean compliant = !snapshot.users().isEmpty()
                && !snapshot.groups().isEmpty()
                && usersWithoutGroup.isEmpty()
                && groupsWithoutRole.isEmpty();

        if (!compliant) {
            log.warn("ServiceNow RBAC compliance violations: usersWithoutGroup={} groupsWithoutRole={}",
                    usersWithoutGroup, groupsWithoutRole);
            auditService.record(null, "RBAC_COMPLIANCE_VIOLATION", "DIRECTORY", "SERVICENOW",
                    "usersWithoutGroup=" + usersWithoutGroup + "; groupsWithoutRole=" + groupsWithoutRole);
        }

        DirectoryComplianceResponse report = new DirectoryComplianceResponse(
                compliant,
                snapshot.users().size(),
                snapshot.groups().size(),
                usersWithoutGroup,
                groupsWithoutRole,
                snapshot.fromMock() ? "MOCK" : "SERVICENOW",
                Instant.now());
        this.lastReport = report;
        return report;
    }

    public DirectoryComplianceResponse getLastReport() {
        return lastReport;
    }
}
