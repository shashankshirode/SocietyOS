package com.societyos.admin.api;

import com.societyos.admin.application.SocietyAdminService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Society Admin & Setup", description = "Society admin office dashboard, approvals, hierarchy setup, units, residents, feature flags & audit logs")
public class SocietyAdminController {

    private final SocietyAdminService adminService;

    public SocietyAdminController(SocietyAdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/admin/dashboard")
    @Operation(summary = "Get Society Admin operational KPI dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/admin/units", "/societies/{societyId}/units", "/society-setup/units", "/units"})
    @Operation(summary = "List units in society")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listUnits(
            @PathVariable(required = false) String societyId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.listUnits(societyId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/admin/units/{unitId}", "/society-setup/units/{unitId}"})
    @Operation(summary = "Get single unit details")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getUnitDetail(
            @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getUnitDetail(unitId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/society-setup/units", "/admin/units"})
    @Operation(summary = "Create unit in society hierarchy")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createUnit(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(adminService.createUnit(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/admin/residents")
    @Operation(summary = "List society residents for Admin management")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listResidents(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.listResidents(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/residents")
    @Operation(summary = "Generate a resident, owner, tenant, family, or staff user account in the active society")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createResident(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(adminService.createResident(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/admin/residents/{residentId}")
    @Operation(summary = "Get society resident detail including their unit and document verification statuses")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getResidentDetail(
            @PathVariable String residentId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getResidentDetail(residentId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/residents/{residentId}/documents")
    @Operation(summary = "Add an encrypted document on behalf of a society member and trigger background verification")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadMemberDocument(
            @PathVariable String residentId,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(adminService.uploadMemberDocument(residentId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/admin/approvals")
    @Operation(summary = "List pending and historical admin approval items")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listApprovals(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.listApprovals(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/approvals/{approvalId}/approve")
    @Operation(summary = "Approve an admin approval item and propagate side effects")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveItem(
            @PathVariable String approvalId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        adminService.approveItem(approvalId, body);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(ApiConstants.KEY_SUCCESS, true), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/approvals/{approvalId}/reject")
    @Operation(summary = "Reject an admin approval item")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectItem(
            @PathVariable String approvalId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        adminService.rejectItem(approvalId, body);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(ApiConstants.KEY_SUCCESS, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/admin/approvals/{approvalId}")
    @Operation(summary = "Get single admin approval item detail")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getApprovalDetail(
            @PathVariable String approvalId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getApprovalDetail(approvalId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/admin/approvals/{approvalId}/request-info", "/admin/approvals/{approvalId}/request-more-info"})
    @Operation(summary = "Request more info on an admin approval item")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestMoreInfo(
            @PathVariable String approvalId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        adminService.requestMoreInfo(approvalId, body);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(ApiConstants.KEY_SUCCESS, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/admin/audit-logs")
    @Operation(summary = "List immutable society audit log entries")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAuditLogs(
            @RequestParam(defaultValue = "50") int limit, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.listAuditLogs(limit), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/societies/{societyId}/features", "/admin/features"})
    @Operation(summary = "List society feature flags")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFeatures(
            @PathVariable(required = false) String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.listFeatures(societyId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/features/my", "/societies/{societyId}/entitlements", "/admin/features/entitlements"})
    @Operation(summary = "Get canonical feature entitlements (enabled vs missing) for the active or specified society")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEntitlements(
            @PathVariable(required = false) String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getEntitlements(societyId), ApiConstants.extractTraceId(request)));
    }

    @PutMapping({"/societies/{societyId}/features", "/admin/features"})
    @Operation(summary = "Update society feature flag (Admin)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateFeature(
            @PathVariable(required = false) String societyId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.updateFeature(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/society-setup/hierarchy", "/societies/{societyId}/hierarchy"})
    @Operation(summary = "Get society physical node tree (Towers, Wings, Floors, Zones)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHierarchy(
            @PathVariable(required = false) String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getHierarchy(societyId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/society-setup/hierarchy", "/societies/{societyId}/hierarchy"})
    @Operation(summary = "Add tower, building, wing, floor, block, or zone node to society hierarchy")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addHierarchyNode(
            @PathVariable(required = false) String societyId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(adminService.addHierarchyNode(societyId, body), ApiConstants.extractTraceId(request)));
    }

    @PutMapping({"/society-setup/hierarchy/{nodeId}", "/societies/{societyId}/hierarchy/{nodeId}"})
    @Operation(summary = "Rename or update a building, tower, wing, block, or phase node")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateHierarchyNode(
            @PathVariable(required = false) String societyId,
            @PathVariable String nodeId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.updateHierarchyNode(societyId, nodeId, body), ApiConstants.extractTraceId(request)));
    }

    @DeleteMapping({"/society-setup/hierarchy/{nodeId}", "/societies/{societyId}/hierarchy/{nodeId}"})
    @Operation(summary = "Remove a building or hierarchy node")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteHierarchyNode(
            @PathVariable(required = false) String societyId,
            @PathVariable String nodeId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.deleteHierarchyNode(societyId, nodeId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/societies/{societyId}/settings", "/society-setup/settings"})
    @Operation(summary = "Get society operational settings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSettings(
            @PathVariable(required = false) String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getSettings(societyId), ApiConstants.extractTraceId(request)));
    }

    @PutMapping({"/societies/{societyId}/settings", "/society-setup/settings"})
    @Operation(summary = "Save society operational setting")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveSetting(
            @PathVariable(required = false) String societyId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.saveSetting(societyId, body), ApiConstants.extractTraceId(request)));
    }
}
