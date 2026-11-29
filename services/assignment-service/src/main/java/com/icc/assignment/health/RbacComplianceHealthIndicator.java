package com.icc.assignment.health;

import com.icc.assignment.dto.DirectoryComplianceResponse;
import com.icc.assignment.service.DirectoryComplianceService;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("rbacCompliance")
public class RbacComplianceHealthIndicator implements HealthIndicator {

    private final DirectoryComplianceService complianceService;

    public RbacComplianceHealthIndicator(DirectoryComplianceService complianceService) {
        this.complianceService = complianceService;
    }

    @Override
    public Health health() {
        try {
            DirectoryComplianceResponse report = complianceService.evaluate(false);
            Health.Builder builder = report.compliant() ? Health.up() : Health.down();
            return builder
                    .withDetail("source", report.source())
                    .withDetail("checkedUsers", report.checkedUsers())
                    .withDetail("checkedGroups", report.checkedGroups())
                    .withDetail("usersWithoutGroup", report.usersWithoutGroup())
                    .withDetail("groupsWithoutRole", report.groupsWithoutRole())
                    .withDetail("checkedAt", report.checkedAt().toString())
                    .build();
        } catch (Exception ex) {
            return Health.down(ex)
                    .withDetail("source", "SERVICENOW")
                    .withDetail("error", ex.getMessage())
                    .build();
        }
    }
}
