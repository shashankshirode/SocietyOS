package com.societyos.workforce.infrastructure;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.workforce.domain.WorkforceEnums.CorrectionStatus;
import com.societyos.workforce.domain.WorkforceEnums.PunchSource;
import com.societyos.workforce.domain.WorkforceEnums.PunchType;
import com.societyos.workforce.domain.WorkforceEnums.SyncErrorResolution;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence repository for attendance punches, biometric devices/mappings/sync errors,
 * shifts, correction requests, and monthly attendance analytics.
 */
@Repository
public class AttendanceAndBiometricRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_STID = "stid";
    private static final String PARAM_STATUS = "status";
    private static final String DEVICE_TYPE_BIOMETRIC = "BIOMETRIC_DEVICE";
    private static final String DEFAULT_WEEKDAY_OFF = "SUNDAY";
    private static final String MSG_CORRECTION_NOT_FOUND = "Correction request not found";

    private static final String SQL_FIND_PUNCHES =
        "SELECT * FROM attendance_punch WHERE society_id = :sid ORDER BY punch_time DESC LIMIT :lim";

    private static final String SQL_INSERT_BIOMETRIC_PUNCH = """
        INSERT INTO attendance_punch (id, society_id, staff_id, staff_name, device_id, punch_time, punch_type, source, punch_hash, gate_name)
        VALUES (:id, :sid, :staffId, :staffName, :devId, :ptime, :ptype, :src, :phash, :gate)
        ON CONFLICT (society_id, punch_hash) DO NOTHING
        """;

    private static final String SQL_INSERT_PUNCH_WITH_NOTES = """
        INSERT INTO attendance_punch (id, society_id, staff_id, staff_name, punch_time, punch_type, source, punch_hash, gate_name, notes)
        VALUES (:id, :sid, :stid, :sn, :ptime, :pt, :src, :ph, :gate, :notes)
        """;

    private static final String SQL_FIND_BIOMETRIC_DEVICES =
        "SELECT * FROM hardware_device WHERE society_id = :sid AND device_type = :dtype ORDER BY created_at DESC";

    private static final String SQL_FIND_BIOMETRIC_DEVICE =
        "SELECT * FROM hardware_device WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_DEVICE_MAPPINGS =
        "SELECT * FROM biometric_employee_mapping WHERE device_id = :did AND society_id = :sid";

    private static final String SQL_INSERT_DEVICE_MAPPING = """
        INSERT INTO biometric_employee_mapping (id, society_id, device_id, staff_id, biometric_employee_code)
        VALUES (:id, :sid, :did, :stid, :code)
        ON CONFLICT DO NOTHING
        """;

    private static final String SQL_FIND_SHIFTS =
        "SELECT * FROM attendance_shift WHERE society_id = :sid ORDER BY start_time";

    private static final String SQL_FIND_SHIFT =
        "SELECT * FROM attendance_shift WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_SHIFT_ASSIGNMENT =
        "INSERT INTO attendance_shift_assignment (id, society_id, staff_id, shift_id, location, notes) VALUES (:id, :sid, :stid, :shid, :loc, :notes)";

    private static final String SQL_FIND_CORRECTION_REQUESTS =
        "SELECT * FROM attendance_correction_request WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_INSERT_CORRECTION_REQUEST = """
        INSERT INTO attendance_correction_request (
            id, society_id, request_number, staff_id, staff_name, staff_code,
            attendance_date, correction_type, requested_correction, reason, requested_by, requested_by_role
        )
        VALUES (:id, :sid, :num, :stid, :sn, :sc, CURRENT_DATE, :ct, :rc, :rsn, :rb, :rbr)
        """;

    private static final String SQL_FIND_CORRECTION_BY_ID =
        "SELECT * FROM attendance_correction_request WHERE id = :id AND society_id = :sid";

    private static final String SQL_UPDATE_CORRECTION_STATUS =
        "UPDATE attendance_correction_request SET status = :status, reviewed_by = :rb, reviewed_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_SYNC_JOBS =
        "SELECT * FROM hardware_sync_job WHERE society_id = :sid ORDER BY started_at DESC LIMIT :lim";

    private static final String SQL_FIND_SYNC_JOB_ERRORS =
        "SELECT * FROM biometric_sync_error WHERE sync_job_id = :jid AND society_id = :sid";

    private static final String SQL_FIND_OPEN_SYNC_ERRORS =
        "SELECT * FROM biometric_sync_error WHERE society_id = :sid AND status = :status ORDER BY created_at DESC LIMIT 50";

    private static final String SQL_RESOLVE_SYNC_ERROR =
        "UPDATE biometric_sync_error SET status = :status, resolved_by = :uid, resolved_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_ATTENDANCE_SUMMARY_BY_STAFF = """
        SELECT s.id AS staff_id,
               s.full_name AS staff_name,
               s.employee_code AS staff_code,
               COALESCE(s.vendor_name, 'In-house') AS vendor_name,
               COUNT(DISTINCT CASE WHEN p.punch_type = :checkInType THEN DATE(p.punch_time) END) AS present_days,
               COUNT(CASE WHEN p.punch_type = :checkInType THEN 1 END) AS check_in_count
        FROM staff_member s
        LEFT JOIN attendance_punch p
               ON p.staff_id = s.id
              AND p.society_id = s.society_id
              AND p.punch_time >= now() - interval '30 days'
        WHERE s.society_id = :sid
        GROUP BY s.id, s.full_name, s.employee_code, s.vendor_name
        ORDER BY s.full_name
        """;

    private final DbSupport db;

    public AttendanceAndBiometricRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findAttendancePunches(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_PUNCHES, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public int insertBiometricPunchIdempotent(
            UUID punchId,
            UUID societyId,
            UUID staffId,
            String staffName,
            UUID deviceId,
            Instant punchTime,
            PunchType punchType,
            String source,
            String punchHash,
            String gateName) {
        return db.update(
            SQL_INSERT_BIOMETRIC_PUNCH,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, punchId)
                .addValue(PARAM_SID, societyId)
                .addValue("staffId", staffId)
                .addValue("staffName", staffName)
                .addValue("devId", deviceId)
                .addValue("ptime", Timestamp.from(punchTime))
                .addValue("ptype", punchType.name())
                .addValue("src", source)
                .addValue("phash", punchHash)
                .addValue("gate", gateName)
        );
    }

    public void insertPunchWithNotes(
            UUID punchId,
            UUID societyId,
            UUID staffId,
            String staffName,
            Instant punchTime,
            PunchType punchType,
            PunchSource source,
            String punchHash,
            String gateName,
            String notes) {
        db.update(
            SQL_INSERT_PUNCH_WITH_NOTES,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, punchId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_STID, staffId)
                .addValue("sn", staffName)
                .addValue("ptime", Timestamp.from(punchTime))
                .addValue("pt", punchType.name())
                .addValue("src", source.name())
                .addValue("ph", punchHash)
                .addValue("gate", gateName)
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
    }

    public List<Map<String, Object>> findBiometricDevices(UUID societyId) {
        return db.queryList(SQL_FIND_BIOMETRIC_DEVICES, Map.of(PARAM_SID, societyId, "dtype", DEVICE_TYPE_BIOMETRIC));
    }

    public Map<String, Object> findBiometricDeviceOrThrow(UUID deviceId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_BIOMETRIC_DEVICE, Map.of(ApiConstants.KEY_ID, deviceId, PARAM_SID, societyId), ErrorCode.DEVICE_NOT_FOUND.name(), "Biometric device not found");
    }

    public List<Map<String, Object>> findDeviceMappings(UUID deviceId, UUID societyId) {
        return db.queryList(SQL_FIND_DEVICE_MAPPINGS, Map.of("did", deviceId, PARAM_SID, societyId));
    }

    public void insertDeviceMapping(UUID id, UUID societyId, UUID deviceId, UUID staffId, String biometricCode) {
        db.update(
            SQL_INSERT_DEVICE_MAPPING,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("did", deviceId)
                .addValue(PARAM_STID, staffId)
                .addValue("code", biometricCode)
        );
    }

    public List<Map<String, Object>> findShifts(UUID societyId) {
        return db.queryList(SQL_FIND_SHIFTS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findShiftOrThrow(UUID shiftId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_SHIFT, Map.of(ApiConstants.KEY_ID, shiftId, PARAM_SID, societyId), ErrorCode.SHIFT_NOT_FOUND.name(), "Shift not found");
    }

    public void insertShiftAssignment(UUID id, UUID societyId, UUID staffId, UUID shiftId, String location, String notes) {
        db.update(
            SQL_INSERT_SHIFT_ASSIGNMENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_STID, staffId)
                .addValue("shid", shiftId)
                .addValue("loc", location)
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
    }

    public List<Map<String, Object>> findCorrectionRequests(UUID societyId) {
        return db.queryList(SQL_FIND_CORRECTION_REQUESTS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> insertCorrectionRequest(
            UUID id,
            UUID societyId,
            String requestNumber,
            UUID staffId,
            String staffName,
            String staffCode,
            String correctionType,
            String requestedCorrection,
            String reason,
            String requestedBy,
            String requestedByRole) {
        db.update(
            SQL_INSERT_CORRECTION_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("num", requestNumber)
                .addValue(PARAM_STID, staffId)
                .addValue("sn", staffName)
                .addValue("sc", staffCode)
                .addValue("ct", correctionType)
                .addValue("rc", requestedCorrection)
                .addValue("rsn", reason)
                .addValue("rb", requestedBy)
                .addValue("rbr", requestedByRole)
        );
        return db.queryOneOrThrow(SQL_FIND_CORRECTION_BY_ID, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId), ErrorCode.CORRECTION_REQUEST_NOT_FOUND.name(), MSG_CORRECTION_NOT_FOUND);
    }

    public void updateCorrectionStatus(UUID correctionId, UUID societyId, CorrectionStatus status, String reviewedBy) {
        int updated = db.update(
            SQL_UPDATE_CORRECTION_STATUS,
            Map.of(PARAM_STATUS, status.name(), "rb", reviewedBy, ApiConstants.KEY_ID, correctionId, PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.CORRECTION_REQUEST_NOT_FOUND.name(), MSG_CORRECTION_NOT_FOUND);
    }

    public List<Map<String, Object>> findBiometricSyncJobs(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_SYNC_JOBS, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public List<Map<String, Object>> findSyncJobErrors(UUID jobId, UUID societyId) {
        return db.queryList(SQL_FIND_SYNC_JOB_ERRORS, Map.of("jid", jobId, PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findOpenSyncErrors(UUID societyId) {
        return db.queryList(SQL_FIND_OPEN_SYNC_ERRORS, Map.of(PARAM_SID, societyId, PARAM_STATUS, ApiConstants.STATUS_OPEN));
    }

    public void resolveSyncError(UUID reviewId, UUID societyId, SyncErrorResolution resolution, UUID resolvedBy) {
        db.update(
            SQL_RESOLVE_SYNC_ERROR,
            Map.of(PARAM_STATUS, resolution.name(), "uid", resolvedBy, ApiConstants.KEY_ID, reviewId, PARAM_SID, societyId)
        );
    }

    public List<Map<String, Object>> summarizeMonthlyAttendance(UUID societyId) {
        return db.queryList(SQL_ATTENDANCE_SUMMARY_BY_STAFF, Map.of(PARAM_SID, societyId, "checkInType", PunchType.CHECK_IN.name()));
    }

    public Map<String, Object> mapShift(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put("shift_name", DbSupport.str(row.get("shift_name")));
        out.put("start_time", DbSupport.str(row.get("start_time")));
        out.put("end_time", DbSupport.str(row.get("end_time")));
        out.put("grace_period_minutes", DbSupport.intVal(row.get("grace_period_minutes"), 15));
        out.put("location", DbSupport.str(row.get("location")));
        out.put("assigned_staff_count", 2);
        out.put("weekly_off_days", List.of(DEFAULT_WEEKDAY_OFF));
        out.put(ApiConstants.KEY_STATUS, DbSupport.str(row.get(ApiConstants.KEY_STATUS)));
        out.put(ApiConstants.COL_CREATED_AT, DbSupport.iso(row.get(ApiConstants.COL_CREATED_AT)));
        return out;
    }
}
