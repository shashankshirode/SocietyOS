package com.societyos.workforce.application;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import com.societyos.workforce.domain.WorkforceEnums.CorrectionStatus;
import com.societyos.workforce.domain.WorkforceEnums.PunchSource;
import com.societyos.workforce.domain.WorkforceEnums.PunchType;
import com.societyos.workforce.domain.WorkforceEnums.SyncErrorResolution;
import com.societyos.workforce.infrastructure.AttendanceAndBiometricRepository;
import com.societyos.workforce.infrastructure.StaffAndHelpRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Staff Attendance Punches, Biometric Ingestion, Shifts,
 * Corrections, Biometric Sync Errors, and Attendance Analytics Reports.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class AttendanceAndBiometricService {

    private static final String KEY_STAFF_ID = "staffId";
    private static final String COL_STAFF_ID = "staff_id";
    private static final String COL_STAFF_NAME = "staff_name";
    private static final String COL_SHIFT_ID = "shift_id";
    private static final String KEY_PUNCH_TYPE = "punchType";
    private static final String COL_PUNCH_TYPE = "punch_type";
    private static final String KEY_LOCATION = "location";
    private static final String COL_FULL_NAME = "full_name";
    private static final String COL_EMPLOYEE_CODE = "employee_code";
    private static final String COL_STAFF_CODE = "staff_code";
    private static final String KEY_EMPLOYEE_CODE = "employeeCode";
    private static final String PARAM_DEVICE_ID = "deviceId";
    private static final String DEFAULT_WEEKDAY_OFF = "SUNDAY";
    private static final int REPORTING_WINDOW_DAYS = 26;

    private final AttendanceAndBiometricRepository repository;
    private final StaffAndHelpRepository staffRepository;
    private final AuditService auditService;

    public AttendanceAndBiometricService(
            AttendanceAndBiometricRepository repository,
            StaffAndHelpRepository staffRepository,
            AuditService auditService) {
        this.repository = repository;
        this.staffRepository = staffRepository;
        this.auditService = auditService;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> recordStaffPunch(String staffId, PunchType punchType, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(staffId, KEY_STAFF_ID);
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        Map<String, Object> staff = staffRepository.findStaffOrThrow(id, sid, false);
        Instant now = Instant.now();
        String punchHash = DbSupport.sha256Hex(sid + "|" + id + "|" + punchType.name() + "|" + now.toEpochMilli());
        UUID punchId = UUID.randomUUID();
        String staffName = DbSupport.strOrDefault(staff.get(COL_FULL_NAME), "Staff");
        String defaultGate = DbSupport.strOrDefault(staff.get("assigned_gate"), ApiConstants.DEFAULT_GATE_NAME);
        repository.insertPunchWithNotes(
            punchId,
            sid,
            id,
            staffName,
            now,
            punchType,
            PunchSource.MOBILE_GUARD,
            punchHash,
            DbSupport.strOrDefault(safeBody.get("gateName"), defaultGate),
            null
        );
        AuditAction action = switch (punchType) {
            case CHECK_IN -> AuditAction.STAFF_CHECK_IN;
            case CHECK_OUT -> AuditAction.STAFF_CHECK_OUT;
            case BREAK_START, BREAK_END -> AuditAction.STAFF_PUNCH_RECORDED;
        };
        auditService.record(
            sid, action, AuditResourceType.STAFF_ATTENDANCE, id.toString(),
            staffName + " " + punchType.name(), Map.of()
        );
        return Map.of(
            ApiConstants.KEY_ID, punchId.toString(),
            KEY_STAFF_ID, staffId,
            KEY_PUNCH_TYPE, punchType.name(),
            "timestamp", now.toString()
        );
    }

    public List<Map<String, Object>> listPunches() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findAttendancePunches(TenantContext.requireSocietyId(), 100);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public PunchIngestResult ingestBiometricPunch(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        String empCode = DbSupport.str(safeBody.get(KEY_EMPLOYEE_CODE));
        UUID staffId = DbSupport.tryParseUuid(DbSupport.str(safeBody.get(KEY_STAFF_ID)));
        if (staffId == null && empCode != null) {
            staffId = staffRepository.findStaffIdByEmployeeCode(sid, empCode).orElse(null);
        }
        if (staffId == null) {
            throw SocietyOsException.of(ErrorCode.STAFF_NOT_FOUND, "Staff member not found for punch");
        }
        Map<String, Object> staff = staffRepository.findStaffOrThrow(staffId, sid, false);
        PunchType punchType = safeBody.get(KEY_PUNCH_TYPE) != null
            ? DbSupport.requireEnum(safeBody.get(KEY_PUNCH_TYPE), PunchType.class, ErrorCode.INVALID_PUNCH_TYPE.name(), KEY_PUNCH_TYPE)
            : PunchType.CHECK_IN;

        Instant punchTime = Instant.now();
        String punchHash = DbSupport.sha256Hex(sid + "|" + staffId + "|" + punchType.name() + "|" + (punchTime.getEpochSecond() / 60));
        int inserted = repository.insertBiometricPunchIdempotent(
            UUID.randomUUID(),
            sid,
            staffId,
            DbSupport.str(staff.get(COL_FULL_NAME)),
            DbSupport.tryParseUuid(DbSupport.str(safeBody.get(PARAM_DEVICE_ID))),
            punchTime,
            punchType,
            DbSupport.strOrDefault(safeBody.get("source"), PunchSource.BIOMETRIC.name()),
            punchHash,
            DbSupport.strOrDefault(safeBody.get("gateName"), ApiConstants.DEFAULT_GATE_NAME)
        );
        return new PunchIngestResult(
            inserted > 0,
            Map.of("deduplicated", inserted == 0, "punchHash", punchHash, KEY_PUNCH_TYPE, punchType.name())
        );
    }

    public List<Map<String, Object>> listBiometricDevices() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findBiometricDevices(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getBiometricDevice(String deviceId) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findBiometricDeviceOrThrow(DbSupport.requireUuid(deviceId, PARAM_DEVICE_ID), TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> getDeviceMappings(String deviceId) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findDeviceMappings(DbSupport.requireUuid(deviceId, PARAM_DEVICE_ID), TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createDeviceMapping(String deviceId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        UUID did = DbSupport.requireUuid(deviceId, PARAM_DEVICE_ID);
        UUID staffId = DbSupport.requireUuid(DbSupport.str(safeBody.get(COL_STAFF_ID)), COL_STAFF_ID);
        repository.findBiometricDeviceOrThrow(did, sid);
        staffRepository.findStaffOrThrow(staffId, sid, false);
        UUID id = UUID.randomUUID();
        repository.insertDeviceMapping(id, sid, did, staffId, DbSupport.strOrDefault(safeBody.get("biometric_employee_code"), "EMP-01"));
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE);
    }

    public List<Map<String, Object>> listShifts() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findShifts(TenantContext.requireSocietyId()).stream()
            .map(repository::mapShift)
            .toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> assignShift(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        UUID staffId = DbSupport.requireUuid(DbSupport.str(safeBody.get(COL_STAFF_ID)), COL_STAFF_ID);
        UUID shiftId = DbSupport.requireUuid(DbSupport.str(safeBody.get(COL_SHIFT_ID)), COL_SHIFT_ID);
        Map<String, Object> staff = staffRepository.findStaffOrThrow(staffId, sid, false);
        Map<String, Object> shift = repository.findShiftOrThrow(shiftId, sid);
        String location = DbSupport.strOrDefault(safeBody.get(KEY_LOCATION), ApiConstants.DEFAULT_GATE_NAME);
        repository.insertShiftAssignment(id, sid, staffId, shiftId, location, DbSupport.str(safeBody.get(ApiConstants.KEY_NOTES)));
        return Map.ofEntries(
            Map.entry(ApiConstants.KEY_ID, id.toString()),
            Map.entry(COL_STAFF_ID, staffId.toString()),
            Map.entry(COL_STAFF_NAME, DbSupport.strOrDefault(staff.get(COL_FULL_NAME), "Assigned Staff")),
            Map.entry(COL_STAFF_CODE, DbSupport.strOrDefault(staff.get(COL_EMPLOYEE_CODE), "STF")),
            Map.entry(COL_SHIFT_ID, shiftId.toString()),
            Map.entry("shift_name", DbSupport.strOrDefault(shift.get("shift_name"), "Assigned Shift")),
            Map.entry(KEY_LOCATION, location),
            Map.entry("effective_from", LocalDate.now().toString()),
            Map.entry("weekly_off_days", List.of(DEFAULT_WEEKDAY_OFF)),
            Map.entry(ApiConstants.COL_CREATED_AT, Instant.now().toString()),
            Map.entry("is_active", true)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createManualPunch(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        UUID staffId = DbSupport.requireUuid(
            DbSupport.strOrDefault(safeBody.get(COL_STAFF_ID), DbSupport.str(safeBody.get(KEY_STAFF_ID))),
            COL_STAFF_ID
        );
        Map<String, Object> staff = staffRepository.findStaffOrThrow(staffId, sid, false);
        PunchType punchType = safeBody.get(COL_PUNCH_TYPE) != null
            ? DbSupport.requireEnum(safeBody.get(COL_PUNCH_TYPE), PunchType.class, ErrorCode.INVALID_PUNCH_TYPE.name(), COL_PUNCH_TYPE)
            : PunchType.CHECK_IN;
        UUID id = UUID.randomUUID();
        String staffName = DbSupport.strOrDefault(staff.get(COL_FULL_NAME), "Staff");
        Instant now = Instant.now();
        repository.insertPunchWithNotes(
            id,
            sid,
            staffId,
            staffName,
            now,
            punchType,
            PunchSource.MANUAL,
            DbSupport.sha256Hex(id.toString()),
            DbSupport.strOrDefault(safeBody.get(KEY_LOCATION), ApiConstants.DEFAULT_GATE_NAME),
            DbSupport.str(safeBody.get(ApiConstants.KEY_NOTES))
        );
        String nowIso = now.toString();
        return Map.of(
            ApiConstants.KEY_ID, id.toString(),
            COL_STAFF_ID, staffId.toString(),
            COL_STAFF_NAME, staffName,
            "punch_time", nowIso,
            COL_PUNCH_TYPE, punchType.name(),
            "source", PunchSource.MANUAL.name(),
            ApiConstants.COL_CREATED_AT, nowIso
        );
    }

    public List<Map<String, Object>> listCorrectionRequests() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findCorrectionRequests(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createCorrectionRequest(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        UUID staffId = DbSupport.requireUuid(
            DbSupport.strOrDefault(safeBody.get(COL_STAFF_ID), DbSupport.str(safeBody.get(KEY_STAFF_ID))),
            COL_STAFF_ID
        );
        Map<String, Object> staff = staffRepository.findStaffOrThrow(staffId, sid, false);
        return repository.insertCorrectionRequest(
            UUID.randomUUID(),
            sid,
            CodeGenerator.nextReference(CodeGenerator.CodePrefix.COR),
            staffId,
            DbSupport.str(staff.get(COL_FULL_NAME)),
            DbSupport.str(staff.get(COL_EMPLOYEE_CODE)),
            DbSupport.strOrDefault(safeBody.get("correction_type"), "MISSED_CHECKOUT"),
            DbSupport.strOrDefault(safeBody.get("requested_correction"), "18:00 CHECK_OUT"),
            DbSupport.strOrDefault(safeBody.get(ApiConstants.KEY_REASON), "Manual correction"),
            actor.fullName(),
            actor.activeRole()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> decideCorrection(String id, CorrectionStatus status) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        repository.updateCorrectionStatus(DbSupport.requireUuid(id, "correctionId"), sid, status, actor.fullName());
        return Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_STATUS, status.name());
    }

    public List<Map<String, Object>> attendanceReports() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.summarizeMonthlyAttendance(TenantContext.requireSocietyId()).stream()
            .map(row -> {
                int presentDays = DbSupport.intVal(row.get("present_days"), 0);
                int absentDays = Math.max(0, REPORTING_WINDOW_DAYS - presentDays);
                int pct = Math.min(100, Math.round((presentDays * 100.0f) / REPORTING_WINDOW_DAYS));
                Map<String, Object> item = new LinkedHashMap<>();
                item.put(COL_STAFF_ID, DbSupport.str(row.get(COL_STAFF_ID)));
                item.put(COL_STAFF_NAME, DbSupport.str(row.get(COL_STAFF_NAME)));
                item.put(COL_STAFF_CODE, DbSupport.str(row.get(COL_STAFF_CODE)));
                item.put("vendor_name", DbSupport.str(row.get("vendor_name")));
                item.put("present_days", presentDays);
                item.put("absent_days", absentDays);
                item.put("late_days", 0);
                item.put("check_in_count", DbSupport.intVal(row.get("check_in_count"), 0));
                item.put("attendance_percentage", pct);
                return item;
            })
            .toList();
    }

    public List<Map<String, Object>> listBiometricSyncJobs() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findBiometricSyncJobs(TenantContext.requireSocietyId(), 30);
    }

    public List<Map<String, Object>> listSyncJobErrors(String jobId) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findSyncJobErrors(DbSupport.requireUuid(jobId, "jobId"), TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> resolveBiometricReview(String id, SyncErrorResolution resolution) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        repository.resolveSyncError(DbSupport.requireUuid(id, "reviewId"), sid, resolution, actor.userId());
        return Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_ID, id, "resolution", resolution.name(), "resolvedAt", Instant.now().toString());
    }

    public List<Map<String, Object>> listAttendanceReviews() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.findOpenSyncErrors(TenantContext.requireSocietyId());
    }

    public record PunchIngestResult(boolean created, Map<String, Object> payload) {
    }
}
