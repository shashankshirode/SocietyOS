package com.societyos.gate.infrastructure;

import com.societyos.gate.domain.GateEnums.PassStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for visitor passes, QR verification, exit alerts, and pass lifecycle updates.
 */
@Repository
public class VisitorPassRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String PARAM_STATUS = "status";
    private static final String KEY_FLAT_NUMBER = "flatNumber";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_PURPOSE = "purpose";
    private static final String KEY_VEHICLE_NUMBER = "vehicleNumber";
    private static final String KEY_PASS_CODE = "passCode";
    private static final String COL_VISITOR_NAME = "visitor_name";
    private static final String COL_VISITOR_PHONE = "visitor_phone";
    private static final String COL_VEHICLE_NUMBER = "vehicle_number";
    private static final String COL_PASS_CODE = "pass_code";
    private static final String FALLBACK_SOCIETY = "Society";
    private static final String MSG_VISITOR_NOT_FOUND = "Visitor pass not found";

    private static final String SQL_LIST_PASSES_SCOPED = """
        SELECT * FROM visitor_pass
        WHERE society_id = :sid
          AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)
          AND (CAST(:status AS varchar) IS NULL OR upper(status) = upper(:status))
        ORDER BY created_at DESC
        """;

    private static final String SQL_FIND_PASS_SCOPED =
        "SELECT * FROM visitor_pass WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)";

    private static final String SQL_FIND_UNIT_NUMBER =
        "SELECT unit_number FROM unit WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_VISITOR_PASS = """
        INSERT INTO visitor_pass (id, society_id, unit_id, unit_label, created_by_user_id, visitor_name, visitor_phone,
                                  visitor_type, company_name, purpose, vehicle_number, pass_code, qr_token, status, is_frequent)
        VALUES (:id, :sid, :uid, :unitLabel, :by, :vname, :vphone, :vtype, :company, :purpose, :vehicle, :code, :qr, :status, :freq)
        """;

    private static final String SQL_LOCK_PASS_FOR_CANCEL =
        "SELECT status FROM visitor_pass WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) FOR UPDATE";

    private static final String SQL_CANCEL_PASS =
        "UPDATE visitor_pass SET status = :status, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_VERIFY_PASS_CODE =
        "SELECT * FROM visitor_pass WHERE society_id = :sid AND (pass_code = :code OR qr_token = :code)";

    private static final String SQL_LOCK_PASS_BY_ID =
        "SELECT * FROM visitor_pass WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_MARK_PASS_CHECKED_IN =
        "UPDATE visitor_pass SET status = :status, checked_in_at = now(), checked_in_gate = :gate, guard_id = :gid, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_LOCK_PASS_STATUS =
        "SELECT id, status FROM visitor_pass WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_MARK_PASS_CHECKED_OUT =
        "UPDATE visitor_pass SET status = :status, checked_out_at = now(), updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_CHECK_PASS_STATUS_CONFLICT =
        "SELECT status, valid_until FROM visitor_pass WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_TODAY_PASSES =
        "SELECT * FROM visitor_pass WHERE society_id = :sid ORDER BY created_at DESC LIMIT 50";

    private static final String SQL_SEARCH_PASS =
        "SELECT * FROM visitor_pass WHERE society_id = :sid AND (pass_code = :q OR qr_token = :q OR lower(visitor_name) LIKE lower(:likeQ)) ORDER BY created_at DESC LIMIT 1";

    private static final String SQL_UPDATE_PASS_STATUS_SCOPED =
        "UPDATE visitor_pass SET status = :status, updated_at = now() WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)";

    private static final String SQL_LIST_CHECKED_IN_VISITORS =
        "SELECT * FROM visitor_pass WHERE society_id = :sid AND status = :status AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY checked_in_at DESC";

    private static final String SQL_CONFIRM_VISITOR_LEFT =
        "UPDATE visitor_pass SET status = :status, checked_out_at = now(), updated_at = now() WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)";

    private static final String SQL_EXTEND_VISITOR_PASS =
        "UPDATE visitor_pass SET valid_until = valid_until + interval '4 hours', updated_at = now() WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)";

    private final DbSupport db;

    public VisitorPassRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> listPassesScoped(UUID societyId, UUID filterUnit, String status, String societyName) {
        String soc = societyName != null ? societyName : FALLBACK_SOCIETY;
        return db.queryList(
            SQL_LIST_PASSES_SCOPED,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, filterUnit)
                .addValue(PARAM_STATUS, status)
        ).stream().map(r -> mapVisitorPass(r, soc)).toList();
    }

    public Map<String, Object> getPassScoped(UUID societyId, UUID passId, UUID filterUnit, String societyName) {
        var row = db.queryOneOrThrow(
            SQL_FIND_PASS_SCOPED,
            DbSupport.params().addValue(ApiConstants.KEY_ID, passId).addValue(PARAM_SID, societyId).addValue(PARAM_UID, filterUnit),
            ErrorCode.VISITOR_NOT_FOUND.name(),
            MSG_VISITOR_NOT_FOUND
        );
        return mapVisitorPass(row, societyName != null ? societyName : FALLBACK_SOCIETY);
    }

    public String requireUnitNumber(UUID societyId, UUID unitId) {
        var rows = db.queryList(SQL_FIND_UNIT_NUMBER, Map.of(ApiConstants.KEY_ID, unitId, PARAM_SID, societyId));
        return rows.isEmpty() ? ApiConstants.DEFAULT_UNIT_LABEL : DbSupport.str(rows.getFirst().get("unit_number"));
    }

    public Map<String, Object> insertVisitorPass(
            UUID id, UUID societyId, UUID unitId, String unitLabel, UUID createdBy,
            String visitorName, String visitorPhone, String visitorType, String companyName,
            String purpose, String vehicleNumber, String passCode, String qrToken, boolean isFrequent, String societyName) {
        db.update(
            SQL_INSERT_VISITOR_PASS,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("unitLabel", unitLabel)
                .addValue("by", createdBy)
                .addValue("vname", visitorName)
                .addValue("vphone", visitorPhone)
                .addValue("vtype", visitorType)
                .addValue("company", companyName)
                .addValue(KEY_PURPOSE, purpose)
                .addValue("vehicle", vehicleNumber)
                .addValue("code", passCode)
                .addValue("qr", qrToken)
                .addValue(PARAM_STATUS, PassStatus.EXPECTED.name())
                .addValue("freq", isFrequent)
        );
        var row = db.queryOneOrThrow(
            SQL_FIND_PASS_SCOPED,
            DbSupport.params().addValue(ApiConstants.KEY_ID, id).addValue(PARAM_SID, societyId).addValue(PARAM_UID, null),
            ErrorCode.VISITOR_NOT_FOUND.name(),
            MSG_VISITOR_NOT_FOUND
        );
        return mapVisitorPass(row, societyName != null ? societyName : FALLBACK_SOCIETY);
    }

    public Map<String, Object> lockPassForCancel(UUID societyId, UUID passId, UUID filterUnit) {
        return db.queryOneOrThrow(
            SQL_LOCK_PASS_FOR_CANCEL,
            DbSupport.params().addValue(ApiConstants.KEY_ID, passId).addValue(PARAM_SID, societyId).addValue(PARAM_UID, filterUnit),
            ErrorCode.VISITOR_NOT_FOUND.name(),
            MSG_VISITOR_NOT_FOUND
        );
    }

    public void cancelPass(UUID societyId, UUID passId) {
        db.update(SQL_CANCEL_PASS, Map.of(PARAM_STATUS, PassStatus.CANCELLED.name(), ApiConstants.KEY_ID, passId, PARAM_SID, societyId));
    }

    public Map<String, Object> verifyPassByCode(UUID societyId, String code) {
        var rows = db.queryList(SQL_VERIFY_PASS_CODE, Map.of(PARAM_SID, societyId, "code", code == null ? "" : code.trim()));
        if (rows.isEmpty()) {
            throw SocietyOsException.of(ErrorCode.VISITOR_NOT_FOUND, "Invalid or unknown visitor code", HttpStatus.NOT_FOUND);
        }
        return rows.getFirst();
    }

    public Map<String, Object> lockPassById(UUID societyId, UUID passId) {
        return db.queryOneOrThrow(SQL_LOCK_PASS_BY_ID, Map.of(ApiConstants.KEY_ID, passId, PARAM_SID, societyId), ErrorCode.VISITOR_NOT_FOUND.name(), "Pass not found");
    }

    public void markPassCheckedIn(UUID societyId, UUID passId, String gateName, UUID guardId) {
        db.update(
            SQL_MARK_PASS_CHECKED_IN,
            DbSupport.params()
                .addValue(PARAM_STATUS, PassStatus.CHECKED_IN.name())
                .addValue("gate", gateName)
                .addValue("gid", guardId)
                .addValue(ApiConstants.KEY_ID, passId)
                .addValue(PARAM_SID, societyId)
        );
    }

    public Optional<Map<String, Object>> lockPassStatusOptional(UUID societyId, UUID passId) {
        return db.queryOptional(SQL_LOCK_PASS_STATUS, Map.of(ApiConstants.KEY_ID, passId, PARAM_SID, societyId));
    }

    public void markPassCheckedOut(UUID societyId, UUID passId) {
        db.update(SQL_MARK_PASS_CHECKED_OUT, Map.of(PARAM_STATUS, PassStatus.CHECKED_OUT.name(), ApiConstants.KEY_ID, passId, PARAM_SID, societyId));
    }

    public Optional<String> findPassStatusForConflict(UUID societyId, UUID passId) {
        return db.queryOptional(SQL_CHECK_PASS_STATUS_CONFLICT, Map.of(ApiConstants.KEY_ID, passId, PARAM_SID, societyId))
            .map(row -> DbSupport.str(row.get(ApiConstants.KEY_STATUS)));
    }

    public List<Map<String, Object>> listTodayPasses(UUID societyId, String societyName) {
        String soc = societyName != null ? societyName : FALLBACK_SOCIETY;
        return db.queryList(SQL_LIST_TODAY_PASSES, Map.of(PARAM_SID, societyId))
            .stream().map(r -> mapVisitorPass(r, soc)).toList();
    }

    public Map<String, Object> searchPass(UUID societyId, String query, String societyName) {
        String trimmed = query == null ? "" : query.trim();
        var rows = db.queryList(
            SQL_SEARCH_PASS,
            Map.of(PARAM_SID, societyId, "q", trimmed, "likeQ", "%" + trimmed + "%")
        );
        if (rows.isEmpty()) {
            throw SocietyOsException.of(ErrorCode.VISITOR_NOT_FOUND, "No matching pass found");
        }
        return mapVisitorPass(rows.getFirst(), societyName != null ? societyName : FALLBACK_SOCIETY);
    }

    public Map<String, Object> updateVisitorStatus(
            UUID societyId, UUID passId, UUID filterUnit, PassStatus status, String societyName) {
        int updated = db.update(
            SQL_UPDATE_PASS_STATUS_SCOPED,
            DbSupport.params()
                .addValue(PARAM_STATUS, status.name())
                .addValue(ApiConstants.KEY_ID, passId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, filterUnit)
        );
        DbSupport.requireUpdated(updated, ErrorCode.VISITOR_NOT_FOUND.name(), MSG_VISITOR_NOT_FOUND);
        return getPassScoped(societyId, passId, null, societyName);
    }

    public List<Map<String, Object>> listVisitorExitAlerts(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_LIST_CHECKED_IN_VISITORS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_STATUS, PassStatus.CHECKED_IN.name())
                .addValue(PARAM_UID, unitId)
        ).stream().map(r -> Map.<String, Object>of(
            "visitorPassId", DbSupport.str(r.get(ApiConstants.KEY_ID)),
            "visitorName", DbSupport.str(r.get(COL_VISITOR_NAME)),
            "checkedInAt", DbSupport.iso(r.get("checked_in_at")),
            "elapsedMinutes", 120,
            "priority", "normal"
        )).toList();
    }

    public void confirmVisitorLeft(UUID societyId, UUID passId, UUID unitId) {
        db.update(
            SQL_CONFIRM_VISITOR_LEFT,
            DbSupport.params()
                .addValue(PARAM_STATUS, PassStatus.CHECKED_OUT.name())
                .addValue(ApiConstants.KEY_ID, passId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
        );
    }

    public void extendVisitorPass(UUID societyId, UUID passId, UUID unitId) {
        db.update(
            SQL_EXTEND_VISITOR_PASS,
            DbSupport.params().addValue(ApiConstants.KEY_ID, passId).addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        );
    }

    public Optional<Map<String, Object>> findPassOptionalScoped(UUID societyId, UUID passId, UUID unitId, String societyName) {
        return db.queryOptional(
            SQL_FIND_PASS_SCOPED,
            DbSupport.params().addValue(ApiConstants.KEY_ID, passId).addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        ).map(row -> mapVisitorPass(row, societyName != null ? societyName : FALLBACK_SOCIETY));
    }

    public Map<String, Object> mapVisitorPass(Map<String, Object> r, String societyName) {
        Map<String, Object> m = new LinkedHashMap<>();
        String vType = DbSupport.strOrDefault(r.get("visitor_type"), "GUEST").toUpperCase();
        String vStatus = DbSupport.strOrDefault(r.get(ApiConstants.KEY_STATUS), PassStatus.EXPECTED.name()).toUpperCase();
        String validFrom = DbSupport.iso(r.get("valid_from"));
        String expectedDate = validFrom != null && validFrom.length() >= 10 ? validFrom.substring(0, 10) : "";
        String expectedTime = validFrom != null && validFrom.length() >= 16 ? validFrom.substring(11, 16) : "10:00";
        String visitorName = DbSupport.str(r.get(COL_VISITOR_NAME));
        String unitLabel = DbSupport.str(r.get(ApiConstants.COL_UNIT_LABEL));
        String passCode = DbSupport.str(r.get(COL_PASS_CODE));
        String checkedInAt = DbSupport.iso(r.get("checked_in_at"));
        String checkedOutAt = DbSupport.iso(r.get("checked_out_at"));

        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(r.get(ApiConstants.COL_SOCIETY_ID)));
        m.put("societyName", societyName);
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put(ApiConstants.KEY_UNIT_LABEL, unitLabel);
        m.put(KEY_FLAT_NUMBER, DbSupport.strOrDefault(unitLabel, ApiConstants.DEFAULT_UNIT_LABEL));
        m.put("visitorName", visitorName);
        m.put(ApiConstants.KEY_NAME, visitorName);
        m.put("visitorPhone", DbSupport.str(r.get(COL_VISITOR_PHONE)));
        m.put(KEY_PHONE, DbSupport.strOrDefault(r.get(COL_VISITOR_PHONE), ""));
        m.put("visitorType", vType);
        m.put("type", vType);
        m.put("companyName", DbSupport.str(r.get("company_name")));
        m.put(KEY_PURPOSE, DbSupport.strOrDefault(r.get(KEY_PURPOSE), "Visit"));
        m.put(KEY_VEHICLE_NUMBER, DbSupport.str(r.get(COL_VEHICLE_NUMBER)));
        m.put(KEY_PASS_CODE, passCode);
        m.put("otp", passCode);
        m.put("qrToken", DbSupport.str(r.get("qr_token")));
        m.put(ApiConstants.KEY_STATUS, vStatus);
        m.put("validFrom", validFrom);
        m.put("expectedDate", expectedDate);
        m.put("expectedTime", expectedTime);
        m.put("validUntil", DbSupport.iso(r.get("valid_until")));
        m.put("checkedInAt", checkedInAt);
        m.put("actualEntryTime", checkedInAt);
        m.put("checkedOutAt", checkedOutAt);
        m.put("actualExitTime", checkedOutAt);
        m.put("isFrequent", DbSupport.boolVal(r.get("is_frequent"), false));
        m.put(ApiConstants.KEY_CREATED_AT, DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        return m;
    }
}
