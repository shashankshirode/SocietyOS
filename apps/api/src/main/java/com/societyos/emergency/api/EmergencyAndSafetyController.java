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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Emergency, SOS & Safety", description = "Real-time SOS triggers, responder timelines, ICE contacts, senior citizen daily check-ins, volunteers & safety drills")
public class EmergencyAndSafetyController {

    private final EmergencyIncidentService incidentService;
    private final SafetyAndSeniorCareService safetyService;

    public EmergencyAndSafetyController(
            EmergencyIncidentService incidentService,
            SafetyAndSeniorCareService safetyService) {
        this.incidentService = incidentService;
        this.safetyService = safetyService;
    }

    @GetMapping("/emergency/incidents")
    @Operation(summary = "List emergency incidents with responder timeline")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listIncidents(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.listIncidents(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/emergency/trigger", "/emergency/incidents"})
    @Operation(summary = "Trigger real-time SOS / emergency incident")
    public ResponseEntity<ApiResponse<Map<String, Object>>> triggerEmergency(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(incidentService.triggerEmergency(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/incidents/{incidentId}/acknowledge")
    @Operation(summary = "Acknowledge emergency incident (Responder)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acknowledge(
            @PathVariable String incidentId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.acknowledgeIncident(incidentId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/incidents/{incidentId}/escalate")
    @Operation(summary = "Escalate emergency incident")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalate(
            @PathVariable String incidentId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.escalateIncident(incidentId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/incidents/{incidentId}/resolve")
    @Operation(summary = "Resolve emergency incident or mark false alarm")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolve(
            @PathVariable String incidentId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(incidentService.resolveIncident(incidentId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/contacts")
    @Operation(summary = "List user ICE contacts and society helplines")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listContacts(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.listContacts(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/emergency/contacts")
    @Operation(summary = "Add ICE contact")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addContact(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(safetyService.addContact(body), ApiConstants.extractTraceId(request)));
    }

    @DeleteMapping("/emergency/contacts/{contactId}")
    @Operation(summary = "Remove ICE contact")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteContact(
            @PathVariable String contactId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.deleteContact(contactId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/safety/senior-care")
    @Operation(summary = "List senior care wellness check-in profiles")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSeniorCare(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.listSeniorCare(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/safety/senior-care/{profileId}/check-in")
    @Operation(summary = "Submit senior citizen wellness check-in")
    public ResponseEntity<ApiResponse<Map<String, Object>>> seniorCheckIn(
            @PathVariable String profileId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.seniorCheckInByProfile(profileId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/safety/drills")
    @Operation(summary = "List emergency safety drills")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDrills(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.listDrills(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/emergency/volunteers")
    @Operation(summary = "List registered community emergency volunteers")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVolunteers(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(safetyService.listVolunteers(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/emergency/broadcast")
    @Operation(summary = "Broadcast urgent emergency alert to entire society")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendBroadcast(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(incidentService.sendBroadcast(body), ApiConstants.extractTraceId(request)));
    }
}
