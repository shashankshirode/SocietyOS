package com.societyos.household.api;

import com.societyos.household.application.HouseholdService;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Household, Occupancy & Resident Directory", description = "Family members, vehicles, household privacy settings, occupancy & directory")
public class HouseholdController {

    private final HouseholdService householdService;

    public HouseholdController(HouseholdService householdService) {
        this.householdService = householdService;
    }

    @GetMapping("/resident/household")
    @Operation(summary = "Get active unit household summary, family members, vehicles and privacy")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getHouseholdSummary(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(householdService.getHouseholdSummary(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/household/family-members")
    @Operation(summary = "List household family members")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFamilyMembers(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(householdService.listFamilyMembers(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/household/family-members")
    @Operation(summary = "Add household family member with scoped permissions")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addFamilyMember(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(householdService.addFamilyMember(body), ApiConstants.extractTraceId(request)));
    }

    @PatchMapping("/resident/household/family-members/{memberId}")
    @Operation(summary = "Update family member permissions or status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateFamilyMember(
            @PathVariable String memberId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(householdService.updateFamilyMember(memberId, body), ApiConstants.extractTraceId(request)));
    }

    @DeleteMapping("/resident/household/family-members/{memberId}")
    @Operation(summary = "Revoke household family member")
    public ResponseEntity<ApiResponse<Map<String, Object>>> removeFamilyMember(
            @PathVariable String memberId, HttpServletRequest request) {
        householdService.removeFamilyMember(memberId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("removed", true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/household/vehicles")
    @Operation(summary = "List household registered vehicles")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVehicles(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(householdService.listVehicles(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/household/vehicles")
    @Operation(summary = "Register household vehicle")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addVehicle(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(householdService.addVehicle(body), ApiConstants.extractTraceId(request)));
    }

    @PutMapping({"/resident/household/privacy", "/resident-directory/privacy"})
    @Operation(summary = "Update resident directory privacy preferences")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updatePrivacy(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(householdService.updatePrivacy(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/resident-directory", "/resident-directory/flats", "/residents"})
    @Operation(summary = "List privacy-filtered resident directory and flat contacts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDirectory(
            @RequestParam(required = false) String query,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(householdService.listDirectory(query), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident-directory/flats/{unitId}")
    @Operation(summary = "Get flat details without exposing previous occupant private KYC")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFlatDetail(
            @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(householdService.getFlatDetail(unitId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident/household/documents")
    @Operation(summary = "Upload encrypted household/tenant KYC document for the flat and trigger background verification")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadHouseholdDocument(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(householdService.uploadHouseholdDocument(body), ApiConstants.extractTraceId(request)));
    }
}
