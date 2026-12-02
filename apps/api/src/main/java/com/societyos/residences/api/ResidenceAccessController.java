package com.societyos.residences.api;

import com.societyos.residences.application.ResidenceAccessService;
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

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Residences & Onboarding", description = "Multi-home residences, onboarding links, verification, and switching")
public class ResidenceAccessController {

    private final ResidenceAccessService residenceAccessService;

    public ResidenceAccessController(ResidenceAccessService residenceAccessService) {
        this.residenceAccessService = residenceAccessService;
    }

    @GetMapping({"/resident/residences", "/residence-access/requests", "/resident/onboarding/requests"})
    @Operation(summary = "List resident units and pending/approved residence access requests")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listResidences(
            @RequestParam(required = false) String status,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residenceAccessService.listResidences(status), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/residences/{id}")
    @Operation(summary = "Get detail for a specific residence membership or access request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getResidenceDetail(
            @PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residenceAccessService.getResidenceDetail(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/resident/residences/link", "/residence-access/requests", "/resident/onboarding/requests"})
    @Operation(summary = "Submit a new residence onboarding/link request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitLinkRequest(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(residenceAccessService.submitLinkRequest(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/resident/residences/{id}/activate", "/residence-access/switch-active-home"})
    @Operation(summary = "Switch active home / residence context")
    public ResponseEntity<ApiResponse<Map<String, Object>>> activateResidence(
            @PathVariable(required = false) String id,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residenceAccessService.activateResidence(id, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/residence-access/requests/{id}/approve")
    @Operation(summary = "Approve pending residence access request (Admin)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveRequest(
            @PathVariable String id, HttpServletRequest request) {
        residenceAccessService.approveRequest(id);
        return ResponseEntity.ok(ApiResponse.ok(
            Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_STATUS, ApiConstants.STATUS_APPROVED),
            ApiConstants.extractTraceId(request)
        ));
    }

    @PostMapping("/residence-access/requests/{id}/reject")
    @Operation(summary = "Reject pending residence access request (Admin)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectRequest(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        residenceAccessService.rejectRequest(id, body);
        return ResponseEntity.ok(ApiResponse.ok(
            Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_STATUS, ApiConstants.STATUS_REJECTED),
            ApiConstants.extractTraceId(request)
        ));
    }

    @PostMapping("/resident/residences/{id}/withdraw")
    @Operation(summary = "Withdraw a pending residence link request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> withdraw(
            @PathVariable String id, HttpServletRequest request) {
        residenceAccessService.withdraw(id);
        return ResponseEntity.ok(ApiResponse.ok(
            Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_STATUS, ApiConstants.STATUS_CANCELLED),
            ApiConstants.extractTraceId(request)
        ));
    }
}
