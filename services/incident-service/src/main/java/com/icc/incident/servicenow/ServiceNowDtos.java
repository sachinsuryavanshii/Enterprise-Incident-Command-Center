package com.icc.incident.servicenow;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.util.List;

public final class ServiceNowDtos {

    private ServiceNowDtos() {
    }

    public record ServiceNowStatusResponse(
            boolean enabled,
            boolean mockMode,
            String instanceUrl,
            String authMode,
            boolean credentialsConfigured) {
    }

    public record ServiceNowConnectionTestResponse(
            boolean connected,
            boolean mockMode,
            String instanceUrl,
            String authMode,
            long latencyMs,
            int sampleCount,
            String message) {
    }

    public record ServiceNowRemoteIncident(
            String sysId,
            String number,
            String shortDescription,
            String description,
            String state,
            String stateLabel,
            String impact,
            String urgency,
            String priority,
            String category,
            String categoryValue,
            String subcategory,
            String subcategoryLabel,
            String assignmentGroupSysId,
            String assignmentGroupName,
            String assignedToSysId,
            String assignedToName,
            String callerSysId,
            String callerName,
            String closeCode,
            String closeNotes,
            String majorIncidentState,
            String majorIncidentNumber,
            String majorProposedBySysId,
            String majorProposedByName,
            String majorProposedAt,
            String majorProposalReason,
            String majorRejectionReason,
            String majorReviewedBySysId,
            String majorReviewedByName,
            String majorReviewedAt,
            String linkedProblemSysId,
            String linkedProblemNumber,
            String correlationId,
            String createdOn,
            String resolvedAt,
            String closedAt,
            String updatedOn) {
    }

    public record PagedRemoteIncidents(
            List<ServiceNowRemoteIncident> items,
            long totalCount) {
    }

    public record ServiceNowSlaRecord(
            String sysId,
            String slaName,
            String stage,
            String percentage,
            String plannedEndTime,
            boolean breached) {
    }

    public record ServiceNowJournalEntry(
            String sysId,
            String elementId,
            String element,
            String value,
            String createdBy,
            String createdOn) {
    }

    public record ServiceNowSyncResult(
            String sysId,
            String number,
            String state,
            String updatedOn) {
    }

    public record ServiceNowWebhookPayload(
            @JsonAlias("sys_id") String sysId,
            String number,
            @JsonAlias("short_description") String shortDescription,
            String description,
            String state,
            String impact,
            String urgency,
            String priority,
            String category,
            String subcategory,
            @JsonAlias("assignment_group") String assignmentGroup,
            @JsonAlias("assigned_to") String assignedTo,
            @JsonAlias("caller_id") String callerId,
            @JsonAlias("close_code") String closeCode,
            @JsonAlias("close_notes") String closeNotes,
            @JsonAlias("correlation_id") String correlationId,
            @JsonAlias("sys_updated_on") String sysUpdatedOn,
            String comments,
            @JsonAlias("work_notes") String workNotes,
            @JsonAlias("comment_sys_id") String commentSysId,
            @JsonAlias("comment_author") String commentAuthor) {
    }

    public record ServiceNowSyncCycleResponse(
            int polledCount,
            int updatedCount,
            int createdCount,
            int retriedCount,
            List<String> syncedNumbers) {
    }
}
