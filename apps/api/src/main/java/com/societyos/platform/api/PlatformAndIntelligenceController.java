package com.societyos.platform.api;

import com.societyos.platform.application.PlatformIntelligenceService;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for SuperAdmin Platform Operations, Support Cases, Backups, Search, Migration, and Deterministic Automation.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Platform SuperAdmin, Global Search, Data Migration & Smart Automation", description = "SuperAdmin onboarding, feature flags, support ticketing & escalation, DR backups, RBAC search, CSV bulk migration & zero-paid-AI automation")
public class PlatformAndIntelligenceController {

    private final PlatformIntelligenceService service;

    public PlatformAndIntelligenceController(PlatformIntelligenceService service) {
        this.service = service;
    }

    @GetMapping("/platform/dashboard")
    @Operation(summary = "Get Super Admin platform telemetry & operations dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPlatformDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPlatformDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/societies")
    @Operation(summary = "List all platform societies with status and unit counts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPlatformSocieties(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPlatformSocieties(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/public/societies/register-request")
    @Operation(summary = "Submit a public society onboarding request for Product Owner review")
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerSocietyRequest(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.createPublicOnboardingRequest(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/platform/societies/{societyId}", "/societies/{societyId}"})
    @Operation(summary = "Get society details, admins, and active feature flags")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPlatformSocietyDetail(
            @PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSocietyDetail(societyId), ApiConstants.extractTraceId(request)));
    }

    @PutMapping({"/platform/societies/{societyId}", "/societies/{societyId}"})
    @Operation(summary = "Update society profile metadata and plan configuration")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updatePlatformSociety(
            @PathVariable String societyId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateSociety(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/societies/{societyId}/status")
    @Operation(summary = "Activate or suspend society tenant")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSocietyStatus(
            @PathVariable String societyId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateSocietyStatus(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/societies/{societyId}/admins")
    @Operation(summary = "List committee admins and treasurers for a society")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSocietyAdmins(
            @PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listSocietyAdmins(societyId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/societies/{societyId}/admins")
    @Operation(summary = "Assign or invite a society administrator or treasurer")
    public ResponseEntity<ApiResponse<Map<String, Object>>> inviteSocietyAdmin(
            @PathVariable String societyId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.inviteSocietyAdmin(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/societies/{societyId}/admins/{userId}/status")
    @Operation(summary = "Update society administrator membership status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSocietyAdminStatus(
            @PathVariable String societyId,
            @PathVariable String userId,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateSocietyAdminStatus(societyId, userId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/societies/{societyId}/features")
    @Operation(summary = "List effective feature flags for a specific society")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSocietyFeatures(
            @PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listSocietyFeatures(societyId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/societies/{societyId}/entitlements")
    @Operation(summary = "Get canonical feature entitlements (enabled vs missing) for a society")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSocietyEntitlements(
            @PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSocietyEntitlements(societyId), ApiConstants.extractTraceId(request)));
    }

    @PutMapping("/platform/societies/{societyId}/features")
    @Operation(summary = "Toggle module feature or apply a package template for a society")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSocietyFeatures(
            @PathVariable String societyId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateSocietyFeatures(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/societies/{societyId}/subscription")
    @Operation(summary = "Get society subscription plan, billing terms, cancelled services, and event history")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSocietySubscription(
            @PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSocietySubscription(societyId), ApiConstants.extractTraceId(request)));
    }

    @PutMapping("/platform/societies/{societyId}/subscription")
    @Operation(summary = "Update society subscription billing cycle, fee, quota, renewal, and service SLA tier")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSocietySubscription(
            @PathVariable String societyId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateSocietySubscription(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/societies/{societyId}/subscription/partial-cancel")
    @Operation(summary = "Partially cancel selected services or downgrade package for a society")
    public ResponseEntity<ApiResponse<Map<String, Object>>> partialCancelSubscription(
            @PathVariable String societyId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.partialCancelSubscription(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/societies/{societyId}/subscription/cancel")
    @Operation(summary = "Cancel society subscription immediately or schedule cancellation at end of period")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelSubscription(
            @PathVariable String societyId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancelSubscription(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/societies/{societyId}/subscription/reactivate")
    @Operation(summary = "Reactivate cancelled or partially cancelled society subscription and restore services")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reactivateSubscription(
            @PathVariable String societyId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.reactivateSubscription(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/onboarding-drafts")
    @Operation(summary = "List new society onboarding drafts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listOnboardingDrafts(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listOnboardingDrafts(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/onboarding-drafts/{draftId}")
    @Operation(summary = "Get single society onboarding draft details")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getOnboardingDraft(
            @PathVariable String draftId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.getOnboardingDraft(draftId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/onboarding-drafts")
    @Operation(summary = "Create a new society onboarding draft")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createOnboardingDraft(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.createOnboardingDraft(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/onboarding-drafts/{draftId}/activate")
    @Operation(summary = "Provision live society tenant, initial admin, towers, and accounts from draft")
    public ResponseEntity<ApiResponse<Map<String, Object>>> activateDraft(
            @PathVariable String draftId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.activateDraft(draftId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/onboarding-drafts/{draftId}/reject")
    @Operation(summary = "Reject a pending society onboarding request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectDraft(
            @PathVariable String draftId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.rejectDraft(draftId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/platform/feature-flags", "/platform/commercial-controls"})
    @Operation(summary = "List platform global feature flags and hidden commercial controls")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPlatformFlags(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPlatformFlags(), ApiConstants.extractTraceId(request)));
    }

    @PutMapping({"/platform/feature-flags", "/platform/commercial-controls"})
    @Operation(summary = "Toggle global feature flag or hidden commercial control")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updatePlatformFlag(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.updatePlatformFlag(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/feature-catalog")
    @Operation(summary = "List product feature catalog with package tier assignments")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFeatureCatalog(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listFeatureCatalog(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/feature-catalog")
    @Operation(summary = "Introduce a new product feature and assign it to a minimum package tier")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createFeatureCatalogItem(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.saveFeatureCatalogItem(null, body), ApiConstants.extractTraceId(request)));
    }

    @PutMapping("/platform/feature-catalog/{flagKey}")
    @Operation(summary = "Update feature metadata and package assignment")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateFeatureCatalogItem(
            @PathVariable String flagKey, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.saveFeatureCatalogItem(flagKey, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/support-tickets")
    @Operation(summary = "List platform support cases across societies")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSupportTickets(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listSupportTickets(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/support-tickets/{ticketId}")
    @Operation(summary = "Get Jira-style ticket detail with description, evidences, and discussion thread")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSupportTicket(
            @PathVariable String ticketId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSupportTicket(ticketId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/support-tickets")
    @Operation(summary = "Raise a Jira-style bug, escalation, or support ticket with description and evidences")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSupportTicket(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.createSupportTicket(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/support-tickets/{ticketId}/comments")
    @Operation(summary = "Add discussion comment between Society Admin and Product Owner")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addSupportTicketComment(
            @PathVariable String ticketId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.addSupportTicketComment(ticketId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/support-tickets/{ticketId}/evidences")
    @Operation(summary = "Attach screenshot or document evidence to an existing support ticket")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addSupportTicketEvidences(
            @PathVariable String ticketId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.addSupportTicketEvidences(ticketId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/support-tickets/{ticketId}/escalate")
    @Operation(summary = "Escalate platform support ticket to L2/Engineering")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalateSupportTicket(
            @PathVariable String ticketId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.escalateSupportTicket(ticketId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/support-tickets/{ticketId}/resolve")
    @Operation(summary = "Resolve platform support ticket")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolveSupportTicket(
            @PathVariable String ticketId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.resolveSupportTicket(ticketId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/alerts")
    @Operation(summary = "List platform operational alerts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPlatformAlerts(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPlatformAlerts(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/backups")
    @Operation(summary = "List DR backup snapshots and restore verification tests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBackups(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listBackups(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/backups/verify")
    @Operation(summary = "Trigger snapshot backup checksum & DR restore verification check")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAndVerifyBackup(HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.createAndVerifyBackup(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/platform/data-exports")
    @Operation(summary = "List audit/compliance data exports")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDataExports(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listDataExports(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/platform/data-exports")
    @Operation(summary = "Request platform compliance data export")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createDataExport(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.createDataExport(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/search")
    @Operation(summary = "Global tenant-scoped, RBAC and privacy-filtered search across notices, complaints, bills, visitors, units & rules")
    public ResponseEntity<ApiResponse<Map<String, Object>>> globalSearch(
            @RequestParam String query, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.globalSearch(query), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/migration/batches")
    @Operation(summary = "Validate and commit bulk CSV data migration batch with rollback support")
    public ResponseEntity<ApiResponse<Map<String, Object>>> importMigrationBatch(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(service.importMigrationBatch(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/migration/batches/{batchId}/rollback")
    @Operation(summary = "Rollback a committed migration batch")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rollbackMigration(
            @PathVariable String batchId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.rollbackMigration(batchId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/automation/triage-complaint", "/ai/triage-complaint"})
    @Operation(summary = "Deterministic zero-paid-AI complaint classifier and priority routing suggestion")
    public ResponseEntity<ApiResponse<Map<String, Object>>> triageComplaint(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.triageComplaint(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/automation/draft-notice", "/ai/draft-notice"})
    @Operation(summary = "Deterministic notice & meeting-minutes formatter (zero external paid LLM)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> draftNotice(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.draftNotice(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/automation/rules", "/smart-automation/rules"})
    @Operation(summary = "List smart automation workflow rules")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAutomationRules(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.listAutomationRules(), ApiConstants.extractTraceId(request)));
    }
}
