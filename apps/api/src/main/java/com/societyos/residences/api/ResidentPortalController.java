package com.societyos.residences.api;

import com.societyos.residences.application.ResidentPortalService;
import com.societyos.residences.domain.ResidenceEnums.RequestStatus;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Resident Portal, Home Contexts, Notifications & Settings", description = "Aggregated resident dashboard, multi-home context switching, memberships, settings & notifications")
public class ResidentPortalController {

    private final ResidentPortalService residentPortalService;

    public ResidentPortalController(ResidentPortalService residentPortalService) {
        this.residentPortalService = residentPortalService;
    }

    @GetMapping("/residents/me")
    @Operation(summary = "Get active resident profile summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMe(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getMe(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/residents/me/units", "/me/residences"})
    @Operation(summary = "List active resident home contexts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHomeContexts(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getHomeContexts(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/me/active-residence")
    @Operation(summary = "Get current active home context")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getActiveHomeContext(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getActiveHomeContext(), ApiConstants.extractTraceId(request)));
    }

    @PutMapping("/me/active-residence")
    @Operation(summary = "Switch current active home context")
    public ResponseEntity<ApiResponse<Map<String, Object>>> switchActiveHomeContext(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.switchActiveHomeContext(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/residents/me/dashboard")
    @Operation(summary = "Get complete aggregated Resident dashboard payload")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getResidentDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getResidentDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/residents/me/notifications")
    @Operation(summary = "List notifications for signed-in resident")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMyNotifications(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.listMyNotifications(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/residents/me/notifications-summary")
    @Operation(summary = "Get unread notification summary count")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNotificationsSummary(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getNotificationsSummary(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/residents/me/notifications/{notificationId}/read")
    @Operation(summary = "Mark notification read")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markNotificationRead(
            @PathVariable String notificationId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.markNotificationRead(notificationId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/residents/me/notifications/read-all")
    @Operation(summary = "Mark all resident notifications read")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markAllNotificationsRead(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.markAllNotificationsRead(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/residents/me/settings")
    @Operation(summary = "Get user app settings (theme, localization, datetime format, privacy)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getUserSettings(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getUserSettings(), ApiConstants.extractTraceId(request)));
    }

    @PutMapping("/residents/me/settings")
    @Operation(summary = "Save user app settings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateUserSettings(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.updateUserSettings(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/residents/me/contextual-insights")
    @Operation(summary = "Get proactive non-dismissed contextual suggestions")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listContextualInsights(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.listContextualInsights(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/residents/me/contextual-insights/{suggestionId}/dismiss")
    @Operation(summary = "Dismiss a contextual insight card")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dismissInsight(
            @PathVariable String suggestionId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.dismissInsight(suggestionId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/areas/{areaId}/weather-snapshot")
    @Operation(summary = "Get campus area weather snapshot")
    public ResponseEntity<ApiResponse<Map<String, Object>>> weatherSnapshot(@PathVariable String areaId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getWeatherSnapshot(areaId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/areas/{areaId}/local-advisories")
    @Operation(summary = "Get campus area advisories")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> localAdvisories(@PathVariable String areaId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getLocalAdvisories(areaId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/memberships")
    @Operation(summary = "List memberships and onboarding requests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMemberships(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getHomeContexts(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/memberships/{membershipId}")
    @Operation(summary = "Get membership detail")
    public ResponseEntity<ApiResponse<Map<String, Object>>> membershipDetail(@PathVariable String membershipId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getMembershipDetail(membershipId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/memberships/access-requests")
    @Operation(summary = "Submit new residence membership request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMembershipRequest(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(residentPortalService.createMembershipRequest(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/resident/memberships/{id}/reminders", "/resident/memberships/{id}/onboarding/complete"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeMembershipUpdate(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.membershipLifecycleAction(id, RequestStatus.UPDATED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/memberships/{id}/withdraw")
    public ResponseEntity<ApiResponse<Map<String, Object>>> withdrawMembershipRequest(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.membershipLifecycleAction(id, RequestStatus.WITHDRAWN), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/memberships/{id}/resubmit")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resubmitMembershipRequest(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.membershipLifecycleAction(id, RequestStatus.PENDING), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/resident/memberships/{id}/timeline", "/resident/memberships/{id}/onboarding"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> membershipOnboardingInfo(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.getMembershipOnboardingInfo(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/memberships/{id}/onboarding/steps/{stepId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveMembershipOnboardingStep(
            @PathVariable String id, @PathVariable String stepId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentPortalService.saveMembershipOnboardingStep(id, stepId), ApiConstants.extractTraceId(request)));
    }
}
