package com.societyos.workforce.api;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import com.societyos.workforce.application.AttendanceAndBiometricService;
import com.societyos.workforce.application.StaffAndHelpService;
import com.societyos.workforce.domain.WorkforceEnums.CorrectionStatus;
import com.societyos.workforce.domain.WorkforceEnums.SyncErrorResolution;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for extended Staff Profiles, Domestic Help Controls, Shifts, Corrections, and Biometric Mappings.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Workforce, Shifts, Domestic Help & Biometric Extensions", description = "Staff/domestic help details, shifts, correction requests, attendance reports & biometric mappings")
public class WorkforceBiometricExtensionController {

    private final StaffAndHelpService staffService;
    private final AttendanceAndBiometricService attendanceService;

    public WorkforceBiometricExtensionController(
            StaffAndHelpService staffService,
            AttendanceAndBiometricService attendanceService) {
        this.staffService = staffService;
        this.attendanceService = attendanceService;
    }

    @GetMapping("/staff/{staffId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStaffDetail(
            @PathVariable String staffId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.getStaffProfile(staffId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/staff/{staffId}/mark-inactive")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markStaffInactive(
            @PathVariable String staffId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.markStaffInactive(staffId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/units/{unitId}/domestic-help")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> unitDomesticHelp(
            @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.listUnitDomesticHelp(unitId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/domestic-help/{helpId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDomesticHelp(
            @PathVariable String helpId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.getDomesticHelp(helpId), ApiConstants.extractTraceId(request)));
    }

    @RequestMapping(value = "/domestic-help/{helpId}", method = {RequestMethod.PATCH, RequestMethod.PUT})
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateDomesticHelp(
            @PathVariable String helpId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.updateDomesticHelp(helpId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/domestic-help/{helpId}/verify")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyDomesticHelp(
            @PathVariable String helpId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.transitionDomesticHelp(helpId, false), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/domestic-help/{helpId}/block-access")
    public ResponseEntity<ApiResponse<Map<String, Object>>> blockDomesticHelp(
            @PathVariable String helpId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.transitionDomesticHelp(helpId, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/attendance/shifts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listShifts(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.listShifts(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/attendance/shift-assignments")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignShift(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(attendanceService.assignShift(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/attendance/punches/manual")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createManualPunch(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(attendanceService.createManualPunch(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/attendance/correction-requests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCorrectionRequests(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.listCorrectionRequests(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/attendance/correction-requests")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createCorrectionRequest(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(attendanceService.createCorrectionRequest(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/attendance/correction-requests/{id}/approve")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveCorrection(
            @PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.decideCorrection(id, CorrectionStatus.APPROVED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/attendance/correction-requests/{id}/reject")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectCorrection(
            @PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.decideCorrection(id, CorrectionStatus.REJECTED), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/attendance/reports/monthly", "/attendance/reports/vendor-wise"})
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> attendanceReports(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.attendanceReports(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/biometric/devices/{deviceId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getBiometricDevice(
            @PathVariable String deviceId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.getBiometricDevice(deviceId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/biometric/devices/{deviceId}/mappings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDeviceMappings(
            @PathVariable String deviceId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.getDeviceMappings(deviceId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/biometric/devices/{deviceId}/mappings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createDeviceMapping(
            @PathVariable String deviceId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(attendanceService.createDeviceMapping(deviceId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/biometric/sync-jobs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBiometricSyncJobs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.listBiometricSyncJobs(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/biometric/sync-jobs/{jobId}/errors")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSyncJobErrors(
            @PathVariable String jobId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.listSyncJobErrors(jobId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({
        "/biometric/sync-errors/{id}/resolve",
        "/attendance/review/duplicates/{id}/resolve",
        "/attendance/review/missing-checkout/{id}/create-correction"
    })
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolveBiometricSyncError(
            @PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.resolveBiometricReview(id, SyncErrorResolution.RESOLVED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/biometric/sync-errors/{id}/ignore")
    public ResponseEntity<ApiResponse<Map<String, Object>>> ignoreBiometricSyncError(
            @PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.resolveBiometricReview(id, SyncErrorResolution.IGNORED), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/attendance/review/duplicates", "/attendance/review/missing-checkout"})
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAttendanceReviews(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.listAttendanceReviews(), ApiConstants.extractTraceId(request)));
    }
}
