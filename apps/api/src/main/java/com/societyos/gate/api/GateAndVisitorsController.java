package com.societyos.gate.api;

import com.societyos.gate.application.GateVisitorService;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Gate, Visitors, Offline Sync & Parcels", description = "Visitor passes, gate check-in/exit, offline guard sync batch, watchlist, parcels & shift handovers")
public class GateAndVisitorsController {

    private final GateVisitorService gateVisitorService;

    public GateAndVisitorsController(GateVisitorService gateVisitorService) {
        this.gateVisitorService = gateVisitorService;
    }

    @GetMapping({"/visitors", "/gate/passes"})
    @Operation(summary = "List visitor passes (resident sees own unit passes; guard/admin see society passes)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVisitorPasses(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String unitId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.listVisitorPasses(status, unitId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/visitors/{passId}", "/gate/passes/{passId}"})
    @Operation(summary = "Get visitor pass detail")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPass(
            @PathVariable String passId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.getPass(passId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/visitors", "/visitors/preapprove"})
    @Operation(summary = "Create pre-approved visitor pass with 6-digit OTP and QR token")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVisitorPass(
            @RequestHeader(value = ApiConstants.HEADER_IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        var outcome = gateVisitorService.createVisitorPass(idempotencyKey, body);
        return ResponseEntity.status(outcome.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
            .body(ApiResponse.ok(outcome.payload(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/visitors/{passId}/cancel")
    @Operation(summary = "Cancel a visitor pass")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelPass(
            @PathVariable String passId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.cancelPass(passId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/gate/dashboard")
    @Operation(summary = "Get Guard gate console dashboard (profile, activity logs, offline queue)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> gateDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.gateDashboard(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/gate/verify-pass", "/gate/passes/verify"})
    @Operation(summary = "Verify visitor pass by QR token or 6-digit pass code and check watchlist")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyPass(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.verifyPass(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/gate/entries", "/gate/check-in"})
    @Operation(summary = "Record visitor or staff gate entry (admit visitor pass or log walk-in)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordGateEntry(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(gateVisitorService.recordGateEntry(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/gate/entries/{entryId}/exit", "/gate/passes/{passId}/exit", "/visitors/{passId}/exit"})
    @Operation(summary = "Mark visitor exit at gate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordExit(
            @PathVariable(required = false) String entryId,
            @PathVariable(required = false) String passId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.recordExit(entryId, passId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/gate/offline-queue/sync", "/gate/sync-batch"})
    @Operation(summary = "Synchronize buffered offline guard gate events with deterministic conflict detection")
    public ResponseEntity<ApiResponse<Map<String, Object>>> syncOfflineBatch(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.syncOfflineBatch(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/gate/offline-queue/{itemId}/resolve")
    @Operation(summary = "Resolve an offline gate sync conflict")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolveOfflineConflict(
            @PathVariable String itemId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.resolveOfflineConflict(itemId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/gate/watchlist")
    @Operation(summary = "List gate watchlist alerts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listWatchlist(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.listWatchlist(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/gate/watchlist")
    @Operation(summary = "Add person or vehicle to gate watchlist")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addWatchlist(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(gateVisitorService.addWatchlist(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/parcel-handovers", "/parcels"})
    @Operation(summary = "List parcel handovers (scoped to unit for residents, full society for guards)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listParcels(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.listParcels(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/parcel-handovers", "/parcels"})
    @Operation(summary = "Log incoming parcel at gate and generate resident collection OTP")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createParcel(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(gateVisitorService.createParcel(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/parcel-handovers/{parcelId}/collect", "/parcels/{parcelId}/handover"})
    @Operation(summary = "Complete parcel handover using resident collection OTP")
    public ResponseEntity<ApiResponse<Map<String, Object>>> handoverParcel(
            @PathVariable String parcelId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(gateVisitorService.handoverParcel(parcelId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/gate/shift-handover")
    @Operation(summary = "Log and acknowledge guard shift handover")
    public ResponseEntity<ApiResponse<Map<String, Object>>> shiftHandover(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(gateVisitorService.shiftHandover(body), ApiConstants.extractTraceId(request)));
    }
}
