package com.societyos.hardware.api;

import com.societyos.hardware.application.HardwareManagementService;
import com.societyos.hardware.application.HardwareTelemetryService;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for Configurable Physical Hardware, Vendor Templates, Webhooks, RFID, ANPR, Barriers, CCTV, Smart Meters &amp; EV Chargers.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Configurable Physical Hardware & IoT Adapters", description = "Society Admin configurable vendor/make/model device drivers, boom barriers, ANPR, RFID, CCTV, smart meters, EV chargers & webhook ingestion")
public class HardwareController {

    private final HardwareManagementService hardwareService;
    private final HardwareTelemetryService telemetryService;

    public HardwareController(
            HardwareManagementService hardwareService,
            HardwareTelemetryService telemetryService) {
        this.hardwareService = hardwareService;
        this.telemetryService = telemetryService;
    }

    @GetMapping("/hardware/vendor-templates")
    @Operation(summary = "List all supported physical hardware vendor & protocol templates (plus custom society templates)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVendorTemplates(
            @RequestParam(required = false) String deviceType, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.listVendorTemplates(deviceType), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/hardware/vendor-templates")
    @Operation(summary = "Create custom hardware vendor/model protocol template for any manufacturer")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVendorTemplate(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(hardwareService.createVendorTemplate(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/dashboard")
    @Operation(summary = "Get hardware integration dashboard overview")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.getDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/devices")
    @Operation(summary = "List configured hardware devices for the active society (secrets strictly masked)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDevices(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.listDevices(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/devices/{deviceId}")
    @Operation(summary = "Get configured device details with masked credentials")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDevice(
            @PathVariable String deviceId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.getDevice(deviceId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/hardware/devices")
    @Operation(summary = "Register a physical hardware device from any vendor/make/model with Society Admin custom protocol & payload mapping")
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerDevice(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(hardwareService.registerDevice(body), ApiConstants.extractTraceId(request)));
    }

    @PatchMapping("/hardware/devices/{deviceId}")
    @Operation(summary = "Update hardware device vendor configuration, protocol, endpoint, payload mappings or enabled state")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateDevice(
            @PathVariable String deviceId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.updateDevice(deviceId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/hardware/devices/{deviceId}/test", "/hardware/devices/{deviceId}/command", "/hardware/boom-barriers/{deviceId}/command"})
    @Operation(summary = "Test connection or execute outbound command on configured device adapter")
    public ResponseEntity<ApiResponse<Map<String, Object>>> executeCommand(
            @PathVariable String deviceId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
            hardwareService.executeCommand(deviceId, body),
            ApiConstants.extractTraceId(request)
        ));
    }

    @PostMapping("/hardware/webhooks/{deviceCode}")
    @Operation(summary = "Universal vendor-agnostic hardware webhook receiver applying device payload mapping rules")
    public ResponseEntity<ApiResponse<Map<String, Object>>> receiveWebhook(
            @PathVariable String deviceCode,
            @RequestHeader(value = "X-Hardware-Signature", required = false) String signature,
            @RequestHeader(value = "X-Hardware-Api-Key", required = false) String apiKey,
            @RequestBody Map<String, Object> payload,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
            hardwareService.receiveWebhook(deviceCode, signature, apiKey, payload),
            ApiConstants.extractTraceId(request)
        ));
    }

    @GetMapping("/hardware/rfid/tags")
    @Operation(summary = "List RFID windshield/access tags")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listRfidTags(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(telemetryService.listRfidTags(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/hardware/rfid/tags")
    @Operation(summary = "Issue RFID windshield or resident access tag")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createRfidTag(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(telemetryService.createRfidTag(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/anpr/detections")
    @Operation(summary = "List ANPR license plate detections")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAnprDetections(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(telemetryService.listAnprDetections(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/boom-barriers")
    @Operation(summary = "List boom barriers and recent gate trigger commands")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listBoomBarriers(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(telemetryService.listBoomBarriers(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/cctv/access-requests")
    @Operation(summary = "List audited CCTV NVR stream access logs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCctvAccess(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(telemetryService.listCctvAccess(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/hardware/cctv/access-requests")
    @Operation(summary = "Issue audited short-lived CCTV playback token")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestCctvAccess(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(telemetryService.requestCctvAccess(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/smart-meters")
    @Operation(summary = "List smart utility meter readings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSmartMeters(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(telemetryService.listSmartMeters(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/hardware/smart-meters/import")
    @Operation(summary = "Import smart electricity/water/gas meter readings batch")
    public ResponseEntity<ApiResponse<Map<String, Object>>> importMeterReadings(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(telemetryService.importMeterReadings(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/ev-chargers/sessions")
    @Operation(summary = "List OCPP EV charging sessions")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listEvSessions(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(telemetryService.listEvSessions(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/hardware/ev-chargers/sessions/start")
    @Operation(summary = "Start an OCPP EV charging session for a resident vehicle/unit")
    public ResponseEntity<ApiResponse<Map<String, Object>>> startEvSession(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(telemetryService.startEvSession(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/events")
    @Operation(summary = "List all hardware event logs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listHardwareEvents(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.listHardwareEvents(false, false), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/errors")
    @Operation(summary = "List hardware adapter errors")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listHardwareErrors(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.listHardwareEvents(false, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/dead-letters")
    @Operation(summary = "List hardware dead-letter queue events")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listHardwareDeadLetters(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.listHardwareEvents(true, false), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/hardware/dead-letters/{eventId}/replay")
    @Operation(summary = "Replay failed dead-letter hardware webhook event")
    public ResponseEntity<ApiResponse<Map<String, Object>>> replayDeadLetter(
            @PathVariable String eventId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.replayDeadLetter(eventId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/hardware/sync-jobs")
    @Operation(summary = "List hardware synchronization job runs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSyncJobs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(hardwareService.listSyncJobs(), ApiConstants.extractTraceId(request)));
    }
}
