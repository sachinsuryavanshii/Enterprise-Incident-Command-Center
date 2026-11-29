package com.icc.incident.controller;

import com.icc.common.audit.AuditEventResponse;
import com.icc.common.audit.AuditService;
import com.icc.common.jwt.JwtClaims;
import com.icc.common.page.PageResponse;
import com.icc.incident.dto.AddCommentRequest;
import com.icc.incident.dto.ApproveMajorProposalRequest;
import com.icc.incident.dto.CallerSummaryResponse;
import com.icc.incident.dto.CommentResponse;
import com.icc.incident.dto.CreateIncidentRequest;
import com.icc.incident.dto.IncidentDetailResponse;
import com.icc.incident.dto.IncidentMetadataResponse;
import com.icc.incident.dto.IncidentResponse;
import com.icc.incident.dto.IncidentSubcategoriesResponse;
import com.icc.incident.dto.ProposeMajorIncidentRequest;
import com.icc.incident.dto.ReassignRequest;
import com.icc.incident.dto.ReopenRequest;
import com.icc.incident.dto.RejectMajorProposalRequest;
import com.icc.incident.dto.ResolveRequest;
import com.icc.incident.dto.UpdateIncidentRequest;
import com.icc.incident.service.IncidentService;
import com.icc.incident.service.IncidentStatsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    private static final String ITIL = "hasRole('itil')";
    private static final String CAN_CREATE = "hasAnyRole('itil', 'catalog')";
    private static final String CAN_READ = "hasAnyRole('itil', 'sn_incident_read')";
    private static final String ADMIN = "hasAuthority('GROUP_Administration_ICC')";
    private static final String MIM = "hasRole('major_incident_manager')";

    private final IncidentService incidentService;
    private final IncidentStatsService statsService;
    private final AuditService auditService;

    public IncidentController(IncidentService incidentService,
                              IncidentStatsService statsService,
                              AuditService auditService) {
        this.incidentService = incidentService;
        this.statsService = statsService;
        this.auditService = auditService;
    }

    @PostMapping
    @PreAuthorize(CAN_CREATE)
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentResponse create(@Valid @RequestBody CreateIncidentRequest request,
                                   @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.create(request, caller);
    }

    @GetMapping
    @PreAuthorize(CAN_READ)
    public PageResponse<IncidentResponse> list(
            @RequestParam(defaultValue = "mine") String scope,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String subcategory,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.list(scope, state, category, subcategory, q, page, size, caller);
    }

    @GetMapping("/metadata")
    @PreAuthorize("hasAnyRole('itil', 'sn_incident_read', 'catalog')")
    public IncidentMetadataResponse metadata() {
        return incidentService.metadata();
    }

    @GetMapping("/subcategories")
    @PreAuthorize("hasAnyRole('itil', 'sn_incident_read', 'catalog')")
    public IncidentSubcategoriesResponse subcategories(@RequestParam(required = false) String category) {
        return incidentService.subcategories(category);
    }

    @GetMapping("/summary")
    @PreAuthorize(CAN_READ)
    public CallerSummaryResponse summary(
            @RequestParam(defaultValue = "mine") String scope,
            @AuthenticationPrincipal JwtClaims caller) {
        return statsService.summaryForCaller(scope, caller);
    }

    @GetMapping("/audit")
    @PreAuthorize(ADMIN)
    public PageResponse<AuditEventResponse> audit(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return auditService.list(page, size);
    }

    @GetMapping("/major-proposals")
    @PreAuthorize(MIM)
    public PageResponse<IncidentResponse> majorProposals(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                         @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size,
                                                         @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.listMajorProposals(page, size, caller);
    }

    @GetMapping("/{id}")
    @PreAuthorize(CAN_READ)
    public IncidentDetailResponse get(@PathVariable String id, @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.get(id, caller);
    }

    @PatchMapping("/{id}")
    @PreAuthorize(ITIL)
    public IncidentResponse update(@PathVariable String id, @Valid @RequestBody UpdateIncidentRequest request,
                                   @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.update(id, request, caller);
    }

    @PostMapping("/{id}/comments")
    @PreAuthorize(ITIL)
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse addComment(@PathVariable String id, @Valid @RequestBody AddCommentRequest request,
                                      @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.addComment(id, request, caller);
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize(ITIL)
    public IncidentResponse accept(@PathVariable String id, @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.accept(id, caller);
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize(ITIL)
    public IncidentResponse resolve(@PathVariable String id, @Valid @RequestBody ResolveRequest request,
                                    @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.resolve(id, request, caller);
    }

    @PutMapping("/{number}/reopen")
    @PreAuthorize("hasRole('itil') or hasAuthority('GROUP_Administration_ICC')")
    public IncidentResponse reopen(@PathVariable String number, @Valid @RequestBody ReopenRequest request,
                                   @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.reopen(number, request, caller);
    }

    @PostMapping("/{id}/close")
    @PreAuthorize(ITIL)
    public IncidentResponse close(@PathVariable String id, @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.close(id, caller);
    }

    @PostMapping("/{id}/reassign")
    @PreAuthorize(ITIL)
    public IncidentResponse reassign(@PathVariable String id, @Valid @RequestBody ReassignRequest request,
                                     @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.reassign(id, request.groupSysId(), caller);
    }

    @PostMapping("/{id}/pull")
    @PreAuthorize(ITIL)
    public IncidentResponse pull(@PathVariable String id, @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.pullFromServiceNow(id, caller);
    }

    @PostMapping("/{number}/propose-major")
    @PreAuthorize(ITIL)
    public IncidentResponse proposeMajor(@PathVariable String number,
                                         @Valid @RequestBody ProposeMajorIncidentRequest request,
                                         @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.proposeMajor(number, request, caller);
    }

    @PostMapping("/{number}/major-proposal/approve")
    @PreAuthorize(MIM)
    public IncidentResponse approveMajorProposal(@PathVariable String number,
                                                 @Valid @RequestBody(required = false) ApproveMajorProposalRequest request,
                                                 @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.approveMajorProposal(number, request, caller);
    }

    @PostMapping("/{number}/major-proposal/reject")
    @PreAuthorize(MIM)
    public IncidentResponse rejectMajorProposal(@PathVariable String number,
                                                @Valid @RequestBody RejectMajorProposalRequest request,
                                                @AuthenticationPrincipal JwtClaims caller) {
        return incidentService.rejectMajorProposal(number, request, caller);
    }
}
