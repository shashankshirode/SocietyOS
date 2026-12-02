package com.societyos.hardware.infrastructure;

import com.societyos.hardware.domain.HardwareEnums.UtilityType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.workforce.domain.WorkforceEnums.PunchSource;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for hardware event logs, DLQ, ANPR detections, RFID tags,
 * boom barriers, CCTV access logs, smart meters, EV charging sessions, and sync jobs.
 */
@Repository
public class HardwareTelemetryRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_ID = ApiConstants.KEY_ID;
    private static final String PARAM_ULABEL = "ulabel";
    private static final String DEAD_LETTER_STATUS = "DEAD_LETTER";

    private static final String SQL_COUNT_DEAD_LETTERS =
        "SELECT COUNT(*) FROM hardware_event_log WHERE society_id = :sid AND is_dead_letter = TRUE";

    private static final String SQL_INSERT_HARDWARE_EVENT = """
        INSERT INTO hardware_event_log (
            id, society_id, device_id, device_type, event_type, direction,
            status, raw_payload, normalized_payload, error_message, is_dead_letter
        )
        VALUES (:id, :sid, :did, :dtype, :etype, :dir, :st, :raw, :norm, :err, :dlq)
        """;

    private static final String SQL_INSERT_BARRIER_COMMAND = """
        INSERT INTO boom_barrier_command (id, society_id, device_id, gate_name, command, reason, triggered_by, status, latency_ms, response_payload)
        VALUES (:id, :sid, :did, :gate, :cmd, :reason, :by, :st, :lat, :res)
        """;

    private static final String SQL_FIND_MATCHING_VEHICLE_ANPR = """
        SELECT v.id, u.unit_number
        FROM vehicle v
        JOIN unit u ON u.id = v.unit_id
        WHERE v.society_id = :sid AND upper(v.registration_number) = :plate
        LIMIT 1
        """;

    private static final String SQL_INSERT_ANPR_DETECTION = """
        INSERT INTO anpr_detection (
            id, society_id, device_id, camera_name, gate_name, plate_number, confidence,
            matched_vehicle_id, matched_unit_label, barrier_triggered, raw_payload
        )
        VALUES (:id, :sid, :did, :cam, :gate, :plate, :conf, :vid, :ulabel, :trig, :raw)
        """;

    private static final String SQL_FIND_RFID_BY_UID =
        "SELECT assigned_label, unit_label, vehicle_number, status FROM rfid_tag WHERE society_id = :sid AND tag_uid = :uid";

    private static final String SQL_FIND_STAFF_BY_CODE =
        "SELECT id, full_name FROM staff_member WHERE society_id = :sid AND employee_code = :code";

    private static final String SQL_INSERT_BIOMETRIC_PUNCH = """
        INSERT INTO attendance_punch (id, society_id, staff_id, staff_name, device_id, punch_time, punch_type, source, punch_hash, gate_name)
        VALUES (:id, :sid, :stId, :stName, :devId, :pt, :ptype, :src, :phash, :gate)
        ON CONFLICT (society_id, punch_hash) DO NOTHING
        """;

    private static final String SQL_INSERT_SMART_METER_READING = """
        INSERT INTO smart_meter_reading (
            id, society_id, device_id, unit_id, unit_label, utility_type, meter_serial,
            reading_value, unit_of_measure, source, raw_payload
        )
        VALUES (:id, :sid, :did, :uid, :ulabel, :utype, :ser, :val, :uom, :src, :raw)
        """;

    private static final String SQL_INSERT_SMART_METER_IMPORT = """
        INSERT INTO smart_meter_reading (id, society_id, unit_id, unit_label, utility_type, meter_serial, reading_value, unit_of_measure, source)
        VALUES (:id, :sid, :uid, :ulabel, :utype, :ser, :val, :uom, 'CSV_IMPORT')
        """;

    private static final String SQL_INSERT_EV_SESSION = """
        INSERT INTO ev_charging_session (
            id, society_id, device_id, charger_name, unit_id, unit_label, user_id,
            connector_id, transaction_id, status, energy_kwh, cost_amount, raw_payload
        )
        VALUES (:id, :sid, :did, :cname, :uid, :ulabel, :userId, :cid, :tx, :st, :kwh, :cost, :raw)
        """;

    private static final String SQL_FIND_EV_SESSION_BY_ID =
        "SELECT * FROM ev_charging_session WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_RFID_ALL =
        "SELECT * FROM rfid_tag WHERE society_id = :sid ORDER BY issued_at DESC";

    private static final String SQL_FIND_RFID_BY_UNIT =
        "SELECT * FROM rfid_tag WHERE society_id = :sid AND unit_label = :ulabel ORDER BY issued_at DESC";

    private static final String SQL_INSERT_RFID_TAG = """
        INSERT INTO rfid_tag (id, society_id, tag_uid, tag_type, assigned_label, unit_label, vehicle_number)
        VALUES (:id, :sid, :uid, :ttype, :label, :ulabel, :veh)
        """;

    private static final String SQL_FIND_RFID_BY_ID =
        "SELECT * FROM rfid_tag WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_ANPR_DETECTIONS =
        "SELECT * FROM anpr_detection WHERE society_id = :sid ORDER BY detected_at DESC LIMIT :lim";

    private static final String SQL_FIND_RECENT_BARRIER_COMMANDS =
        "SELECT * FROM boom_barrier_command WHERE society_id = :sid ORDER BY created_at DESC LIMIT :lim";

    private static final String SQL_FIND_CCTV_ACCESS_LOGS =
        "SELECT * FROM cctv_access_log WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_INSERT_CCTV_ACCESS = """
        INSERT INTO cctv_access_log (id, society_id, device_id, camera_name, requested_by, purpose, stream_token_masked, approved_by)
        VALUES (:id, :sid, :did, :cam, :by, :purpose, :tok, :app)
        """;

    private static final String SQL_FIND_CCTV_ACCESS_BY_ID =
        "SELECT * FROM cctv_access_log WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_SMART_METERS =
        "SELECT * FROM smart_meter_reading WHERE society_id = :sid ORDER BY reading_at DESC LIMIT :lim";

    private static final String SQL_FIND_EV_SESSIONS_ALL =
        "SELECT * FROM ev_charging_session WHERE society_id = :sid ORDER BY started_at DESC LIMIT :lim";

    private static final String SQL_FIND_EV_SESSIONS_USER =
        "SELECT * FROM ev_charging_session WHERE society_id = :sid AND user_id = :uid ORDER BY started_at DESC LIMIT :lim";

    private static final String SQL_FIND_HARDWARE_EVENTS = """
        SELECT * FROM hardware_event_log
        WHERE society_id = :sid
          AND (:dlq = FALSE OR is_dead_letter = TRUE)
          AND (:err = FALSE OR status IN (:failedStatus, :dlqStatus))
        ORDER BY created_at DESC LIMIT :lim
        """;

    private static final String SQL_MARK_EVENT_REPLAYED =
        "UPDATE hardware_event_log SET status = 'REPLAYED', is_dead_letter = FALSE, retry_count = retry_count + 1 WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_SYNC_JOBS =
        "SELECT * FROM hardware_sync_job WHERE society_id = :sid ORDER BY started_at DESC LIMIT :lim";

    private final DbSupport db;

    public HardwareTelemetryRepository(DbSupport db) {
        this.db = db;
    }

    public int countDeadLetters(UUID societyId) {
        return DbSupport.intVal(db.queryObject(SQL_COUNT_DEAD_LETTERS, Map.of(PARAM_SID, societyId), Integer.class), 0);
    }

    public void logHardwareEvent(
            UUID societyId, UUID deviceId, String deviceType, String eventType, String direction,
            String status, Object raw, Object normalized, String errorMsg) {
        db.update(
            SQL_INSERT_HARDWARE_EVENT,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("did", deviceId)
                .addValue("dtype", deviceType)
                .addValue("etype", eventType)
                .addValue("dir", direction)
                .addValue("st", status)
                .addValue("raw", db.toJsonb(raw))
                .addValue("norm", db.toJsonb(normalized))
                .addValue("err", errorMsg)
                .addValue("dlq", DEAD_LETTER_STATUS.equals(status))
        );
    }

    public void insertBoomBarrierCommand(
            UUID societyId, UUID deviceId, String gateName, String command, String reason,
            String triggeredBy, String status, int latencyMs, Map<String, Object> responsePayload) {
        db.update(
            SQL_INSERT_BARRIER_COMMAND,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("did", deviceId)
                .addValue("gate", gateName)
                .addValue("cmd", command)
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue("by", triggeredBy)
                .addValue("st", status)
                .addValue("lat", latencyMs)
                .addValue("res", db.toJsonb(responsePayload))
        );
    }

    public Optional<Map<String, Object>> findMatchingVehicleForAnpr(UUID societyId, String plateUpper) {
        return db.queryOptional(SQL_FIND_MATCHING_VEHICLE_ANPR, Map.of(PARAM_SID, societyId, "plate", plateUpper));
    }

    public void insertAnprDetection(
            UUID societyId, UUID deviceId, String cameraName, String gateName, String plateNumber,
            BigDecimal confidence, UUID matchedVehicleId, String matchedUnitLabel, boolean barrierTriggered, Map<String, Object> raw) {
        db.update(
            SQL_INSERT_ANPR_DETECTION,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("did", deviceId)
                .addValue("cam", cameraName)
                .addValue("gate", gateName)
                .addValue("plate", plateNumber)
                .addValue("conf", confidence)
                .addValue("vid", matchedVehicleId)
                .addValue(PARAM_ULABEL, matchedUnitLabel)
                .addValue("trig", barrierTriggered)
                .addValue("raw", db.toJsonb(raw))
        );
    }

    public Optional<Map<String, Object>> findRfidTagByUid(UUID societyId, String tagUid) {
        return db.queryOptional(SQL_FIND_RFID_BY_UID, Map.of(PARAM_SID, societyId, "uid", tagUid));
    }

    public Optional<Map<String, Object>> findStaffByEmployeeCode(UUID societyId, String empCode) {
        return db.queryOptional(SQL_FIND_STAFF_BY_CODE, Map.of(PARAM_SID, societyId, "code", empCode));
    }

    public void insertBiometricAttendancePunch(
            UUID societyId, UUID staffId, String staffName, UUID deviceId, Instant punchTime,
            String punchType, String punchHash, String gateName) {
        db.update(
            SQL_INSERT_BIOMETRIC_PUNCH,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("stId", staffId)
                .addValue("stName", staffName)
                .addValue("devId", deviceId)
                .addValue("pt", Timestamp.from(punchTime))
                .addValue("ptype", punchType)
                .addValue("src", PunchSource.BIOMETRIC.name())
                .addValue("phash", punchHash)
                .addValue("gate", gateName)
        );
    }

    public void insertSmartMeterReading(
            UUID societyId, UUID deviceId, UUID unitId, String unitLabel, UtilityType utilityType,
            String serial, BigDecimal value, String unitOfMeasure, String source, Object rawPayload) {
        db.update(
            SQL_INSERT_SMART_METER_READING,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("did", deviceId)
                .addValue("uid", unitId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("utype", utilityType.name())
                .addValue("ser", serial)
                .addValue("val", value)
                .addValue("uom", unitOfMeasure)
                .addValue("src", source)
                .addValue("raw", db.toJsonb(rawPayload))
        );
    }

    public void insertSmartMeterImportReading(
            UUID societyId, UUID unitId, String unitLabel, String utilityType,
            String meterSerial, BigDecimal readingValue, String unitOfMeasure) {
        db.update(
            SQL_INSERT_SMART_METER_IMPORT,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("uid", unitId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("utype", utilityType)
                .addValue("ser", meterSerial)
                .addValue("val", readingValue)
                .addValue("uom", unitOfMeasure)
        );
    }

    public Map<String, Object> insertEvChargingSession(
            UUID id, UUID societyId, UUID deviceId, String chargerName, UUID unitId, String unitLabel,
            UUID userId, String connectorId, String transactionId, String status, BigDecimal energyKwh,
            BigDecimal costAmount, Object rawPayload) {
        db.update(
            SQL_INSERT_EV_SESSION,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("did", deviceId)
                .addValue("cname", chargerName)
                .addValue("uid", unitId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("userId", userId)
                .addValue("cid", connectorId)
                .addValue("tx", transactionId)
                .addValue("st", status)
                .addValue("kwh", energyKwh)
                .addValue("cost", costAmount)
                .addValue("raw", rawPayload != null ? db.toJsonb(rawPayload) : null)
        );
        return db.queryOneOrThrow(SQL_FIND_EV_SESSION_BY_ID, Map.of(PARAM_ID, id, PARAM_SID, societyId), ErrorCode.EV_SESSION_NOT_FOUND.name(), "EV charging session not found");
    }

    public List<Map<String, Object>> findRfidTagsAll(UUID societyId) {
        return db.queryList(SQL_FIND_RFID_ALL, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findRfidTagsByUnit(UUID societyId, String unitLabel) {
        return db.queryList(SQL_FIND_RFID_BY_UNIT, Map.of(PARAM_SID, societyId, PARAM_ULABEL, unitLabel));
    }

    public Map<String, Object> insertRfidTag(
            UUID id, UUID societyId, String tagUid, String tagType, String assignedLabel, String unitLabel, String vehicleNumber) {
        db.update(
            SQL_INSERT_RFID_TAG,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("uid", tagUid)
                .addValue("ttype", tagType)
                .addValue("label", assignedLabel)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("veh", vehicleNumber)
        );
        return db.queryOneOrThrow(SQL_FIND_RFID_BY_ID, Map.of(PARAM_ID, id, PARAM_SID, societyId), ErrorCode.RFID_TAG_NOT_FOUND.name(), "RFID tag not found");
    }

    public List<Map<String, Object>> findAnprDetections(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_ANPR_DETECTIONS, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public List<Map<String, Object>> findRecentBarrierCommands(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_RECENT_BARRIER_COMMANDS, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public List<Map<String, Object>> findCctvAccessLogs(UUID societyId) {
        return db.queryList(SQL_FIND_CCTV_ACCESS_LOGS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> insertCctvAccessLog(
            UUID id, UUID societyId, UUID deviceId, String cameraName, String requestedBy,
            String purpose, String streamTokenMasked, String approvedBy) {
        db.update(
            SQL_INSERT_CCTV_ACCESS,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("did", deviceId)
                .addValue("cam", cameraName)
                .addValue("by", requestedBy)
                .addValue("purpose", purpose)
                .addValue("tok", streamTokenMasked)
                .addValue("app", approvedBy)
        );
        return db.queryOneOrThrow(SQL_FIND_CCTV_ACCESS_BY_ID, Map.of(PARAM_ID, id, PARAM_SID, societyId), ErrorCode.CCTV_ACCESS_NOT_FOUND.name(), "CCTV access log not found");
    }

    public List<Map<String, Object>> findSmartMeters(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_SMART_METERS, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public List<Map<String, Object>> findEvSessionsAll(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_EV_SESSIONS_ALL, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public List<Map<String, Object>> findEvSessionsByUser(UUID societyId, UUID userId, int limit) {
        return db.queryList(SQL_FIND_EV_SESSIONS_USER, Map.of(PARAM_SID, societyId, "uid", userId, "lim", limit));
    }

    public List<Map<String, Object>> findHardwareEvents(UUID societyId, boolean dlqOnly, boolean errorsOnly, int limit) {
        return db.queryList(
            SQL_FIND_HARDWARE_EVENTS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue("dlq", dlqOnly)
                .addValue("err", errorsOnly)
                .addValue("failedStatus", ApiConstants.STATUS_FAILED)
                .addValue("dlqStatus", DEAD_LETTER_STATUS)
                .addValue("lim", limit)
        );
    }

    public void markEventReplayed(UUID eventId, UUID societyId) {
        int updated = db.update(SQL_MARK_EVENT_REPLAYED, Map.of(PARAM_ID, eventId, PARAM_SID, societyId));
        DbSupport.requireUpdated(updated, ErrorCode.EVENT_NOT_FOUND.name(), "Hardware event not found");
    }

    public List<Map<String, Object>> findSyncJobs(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_SYNC_JOBS, Map.of(PARAM_SID, societyId, "lim", limit));
    }
}
