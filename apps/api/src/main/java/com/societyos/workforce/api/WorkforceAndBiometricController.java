package com.societyos.workforce.api;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import com.societyos.workforce.application.AttendanceAndBiometricService;
import com.societyos.workforce.application.AttendanceAndBiometricService.PunchIngestResult;
import com.societyos.workforce.application.StaffAndHelpService;
import com.societyos.workforce.domain.WorkforceEnums.PunchType;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Staff, Domestic Help & Biometrics", description = "Staff roster, check-in/out, domestic help registry, biometric device config & deduplicated attendance punches")
public class WorkforceAndBiometricController {

    private final StaffAndHelpService staffService;
    private final AttendanceAndBiometricService attendanceService;

    public WorkforceAndBiometricController(
            StaffAndHelpService staffService,
            AttendanceAndBiometricService attendanceService) {
        this.staffService = staffService;
        this.attendanceService = attendanceService;
    }

    @GetMapping("/staff")
    @Operation(summary = "List society staff roster")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listStaff(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(staffService.listStaff(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/staff")
    @Operation(summary = "Add new staff member")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createStaff(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(staffService.createStaff(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/staff/{staffId}/check-in")
    @Operation(summary = "Check in staff member at gate or supervisor terminal")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkInStaff(
            @PathVariable String staffId, @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                attendanceService.recordStaffPunch(staffId, PunchType.CHECK_IN, body),
                ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/staff/{staffId}/check-out")
    @Operation(summary = "Check out staff member")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkOutStaff(
            @PathVariable String staffId, @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                attendanceService.recordStaffPunch(staffId, PunchType.CHECK_OUT, body),
                ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/domestic-help")
    @Operation(summary = "List domestic help registry")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDomesticHelp(HttpServletRequest request) {
        return ResponseEntity
                .ok(ApiResponse.ok(staffService.listDomesticHelp(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/domestic-help")
    @Operation(summary = "Register domestic help helper")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addDomesticHelp(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(staffService.addDomesticHelp(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({ "/attendance/punches", "/biometric/punches" })
    @Operation(summary = "List deduplicated staff attendance punch logs (no biometric raw templates)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPunches(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.listPunches(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({ "/attendance/punches", "/biometric/punches/ingest" })
    @Operation(summary = "Ingest biometric or mobile attendance punch log with cryptographic punch_hash deduplication")
    public ResponseEntity<ApiResponse<Map<String, Object>>> ingestPunch(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        PunchIngestResult result = attendanceService.ingestBiometricPunch(body);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ApiResponse.ok(result.payload(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/biometric/devices")
    @Operation(summary = "List biometric attendance terminals configured for the society")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBiometricDevices(HttpServletRequest request) {
        return ResponseEntity
                .ok(ApiResponse.ok(attendanceService.listBiometricDevices(), ApiConstants.extractTraceId(request)));
    }
}
