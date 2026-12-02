package com.societyos.gate.api;

import com.societyos.gate.application.GateConsoleService;
import com.societyos.gate.domain.GateEnums.ExitAlertAction;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Gate Console & Visitor Exit Extensions", description = "Guard gate passes today/search/activity/offline queue, manual entry, staff check-in feed & visitor exit alerts")
public class GateExtensionsController {

    private final GateConsoleService gateConsoleService;

    public GateExtensionsController(GateConsoleService gateConsoleService) {
        this.gateConsoleService = gateConsoleService;
    }

    @GetMapping("/gate/passes/today")
    @Operation(summary = "List today's visitor gate passes")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> passesToday(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.passesToday(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/gate/passes/search")
    @Operation(summary = "Search visitor pass by pass code, QR token, or visitor name")
    public ResponseEntity<ApiResponse<Map<String, Object>>> searchPass(
            @RequestParam(defaultValue = "") String q, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.searchPass(q), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/gate/activity")
    @Operation(summary = "List recent gate entry and exit activity logs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> gateActivity(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.gateActivity(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/gate/offline-queue")
    @Operation(summary = "List queued offline gate events")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listOfflineQueue(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.listOfflineQueue(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/gate/entries/manual")
    @Operation(summary = "Record walk-in manual gate entry")
    public ResponseEntity<ApiResponse<Map<String, Object>>> manualGateEntry(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(gateConsoleService.manualGateEntry(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/gate/shift-handover")
    @Operation(summary = "Get active gate shift summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getShiftHandoverSummary(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.getShiftHandoverSummary(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/gate/emergency-alerts")
    @Operation(summary = "Raise guard emergency alert from gate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createGuardEmergencyAlert(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(gateConsoleService.createGuardEmergencyAlert(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/staff/today")
    @Operation(summary = "List staff today check-in roster for Guard console")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> staffToday(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.staffToday(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/visitors/{id}/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateVisitorStatus(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.updateVisitorStatus(id, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/visitor-exit-alerts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVisitorExitAlerts(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.listVisitorExitAlerts(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/visitor-exit-alerts/{id}/confirm-left")
    public ResponseEntity<ApiResponse<Map<String, Object>>> confirmVisitorLeft(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.handleExitAlert(id, ExitAlertAction.CONFIRM_LEFT), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/visitor-exit-alerts/{id}/confirm-still-inside")
    public ResponseEntity<ApiResponse<Map<String, Object>>> confirmVisitorStillInside(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.handleExitAlert(id, ExitAlertAction.CONFIRM_STILL_INSIDE), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/visitor-exit-alerts/{id}/extend")
    public ResponseEntity<ApiResponse<Map<String, Object>>> extendVisitorPass(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.handleExitAlert(id, ExitAlertAction.EXTEND), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/visitor-exit-alerts/{id}/contact-security")
    public ResponseEntity<ApiResponse<Map<String, Object>>> contactSecurityForExitAlert(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateConsoleService.handleExitAlert(id, ExitAlertAction.CONTACT_SECURITY), ApiConstants.extractTraceId(request)));
    }
}
