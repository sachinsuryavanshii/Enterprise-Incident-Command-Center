package com.icc.incident.servicenow;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polling fallback and retry worker keeping ICC's MySQL sync mappings and cursors up to date
 * with ServiceNow sys_updated_on changes.
 */
@Component
public class ServiceNowSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(ServiceNowSyncScheduler.class);

    private final ServiceNowProperties properties;
    private final ServiceNowSyncService syncService;

    public ServiceNowSyncScheduler(ServiceNowProperties properties, ServiceNowSyncService syncService) {
        this.properties = properties;
        this.syncService = syncService;
    }

    @Scheduled(fixedDelayString = "${servicenow.poll-interval-ms:15000}", initialDelay = 12000)
    public void pollChanges() {
        if (!properties.isSchedulerEnabled() || !properties.isEnabled() || properties.isMockMode()) {
            return;
        }
        try {
            var cycle = syncService.pollUpdatesAndRetry();
            if (cycle.updatedCount() > 0 || cycle.createdCount() > 0 || cycle.retriedCount() > 0) {
                log.info("ServiceNow sync cycle: polled={}, updated={}, created={}, retried={}",
                        cycle.polledCount(), cycle.updatedCount(), cycle.createdCount(), cycle.retriedCount());
            }
        } catch (Exception ex) {
            log.warn("Scheduled ServiceNow poll failed: {}", ex.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "${servicenow.retry-interval-ms:30000}", initialDelay = 20000)
    public void retryFailed() {
        if (!properties.isSchedulerEnabled() || !properties.isEnabled() || properties.isMockMode()) {
            return;
        }
        try {
            int retried = syncService.retryFailedSyncs();
            if (retried > 0) {
                log.info("Retried {} failed ServiceNow sync record(s)", retried);
            }
        } catch (Exception ex) {
            log.warn("Scheduled ServiceNow retry failed: {}", ex.getMessage());
        }
    }
}
