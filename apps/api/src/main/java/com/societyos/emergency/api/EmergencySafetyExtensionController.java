package com.societyos.emergency.api;

import com.societyos.emergency.application.EmergencyIncidentService;
import com.societyos.emergency.application.SafetyAndSeniorCareService;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for extended Emergency Console, Senior Care, Volunteers, Drills, and Audit Logs.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Emergency Console & Safety Extensions", description = "SOS console workflows, senior care check-ins, volunteers, drills & safety instructions")
public class EmergencySafetyExtensionController {

    private final EmergencyIncidentService incidentService;
    private final SafetyAndSeniorCareService safetyService;

    public EmergencySafetyExtensionController(
            EmergencyIncidentService incidentService,
            SafetyAndSeniorCareService safetyService) {
        this.incidentService = incidentService;
        this.safetyService = safetyService;
    }

    @GetMapping("/emergency/dashboard")
    @Operation(summary = "Get emergency dashboard summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEmergencyHome(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.getEmergencyDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/emergencies/active", "/guard/emergency-console", "/facility/emergency-console"})
    @Operation(summary = "List active emergency incidents for responders")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listActiveEmergencies(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.listActiveEmergencies(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/sos")
    @Operation(summary = "Trigger immediate SOS incident")
    public ResponseEntity<ApiResponse<Map<String, Object>>> triggerSos(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(incidentService.triggerSos(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/incidents/{id}")
    @Operation(summary = "Get emergency incident detail")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getIncident(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.getIncidentDetail(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/incidents/{id}/timeline")
    @Operation(summary = "List emergency incident timeline")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getTimeline(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.getTimeline(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/incidents/{id}/timeline")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addTimeline(
            @PathVariable String id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(incidentService.addTimeline(id, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/incidents/{id}/mark-reached")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markIncidentReached(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.markIncidentStep(id, false), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/incidents/{id}/mark-safe")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markIncidentSafe(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.markIncidentStep(id, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/my-history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> myHistory(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.myHistory(), ApiConstants.extractTraceId(request)));
    }

    @PatchMapping("/emergency/contacts/{contactId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateContact(
            @PathVariable String contactId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.updateContact(contactId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/emergency/family-connect", "/safety/senior-care/profile"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSeniorCareProfile(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.getSeniorCareProfile(), ApiConstants.extractTraceId(request)));
    }

    @PatchMapping({"/emergency/family-connect", "/safety/senior-care/profile"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSeniorCareProfile(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.updateSeniorCareProfile(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/safety/senior-care/check-in")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitSeniorCheckIn(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.submitSeniorCheckIn(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/safety/senior-care/check-ins")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSeniorCheckIns(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.listSeniorCheckIns(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/safety/senior-care/inactivity-alerts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listInactivityAlerts(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.listInactivityAlerts(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/safety/senior-care/inactivity-alerts/{id}/acknowledge", "/emergency/escalations/{id}/acknowledge"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> acknowledgeSubAction(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.acknowledgeSubAction(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/volunteers")
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerVolunteer(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(safetyService.registerVolunteer(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/volunteer-alerts/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getVolunteerAlert(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.getVolunteerAlert(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/safety/instructions")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getSafetyInstructions(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.getSafetyInstructions(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/safety/drills")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSafetyDrill(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(safetyService.createSafetyDrill(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/post-incident-reviews")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPostIncidentReview(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(incidentService.createPostIncidentReview(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/settings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEmergencySettings(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.getEmergencySettings(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/audit-logs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getEmergencyAuditLogs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.getEmergencyAuditLogs(), ApiConstants.extractTraceId(request)));
    }
}
