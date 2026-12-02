package com.societyos.workforce.infrastructure;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.workforce.domain.WorkforceEnums.DomesticHelpStatus;
import com.societyos.workforce.domain.WorkforceEnums.StaffActiveStatus;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for staff roster and domestic help profiles.
 */
@Repository
public class StaffAndHelpRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_STATUS = "status";
    private static final String COL_EMPLOYEE_CODE = "employee_code";
    private static final String COL_FULL_NAME = "full_name";
    private static final String COL_PHONE = "phone";
    private static final String COL_DEPARTMENT = "department";
    private static final String COL_SHIFT_NAME = "shift_name";
    private static final String COL_ASSIGNED_GATE = "assigned_gate";
    private static final String COL_VENDOR_NAME = "vendor_name";
    private static final String COL_CREATED_AT = ApiConstants.COL_CREATED_AT;
    private static final String STATUS_VERIFIED = "VERIFIED";
    private static final String MSG_STAFF_NOT_FOUND = "Staff member not found";
    private static final String MSG_HELP_NOT_FOUND = "Domestic help record not found";

    private static final String SQL_FIND_ALL_STAFF =
        "SELECT * FROM staff_member WHERE society_id = :sid ORDER BY full_name";

    private static final String SQL_FIND_STAFF_BY_ID =
        "SELECT * FROM staff_member WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_STAFF_BY_ID_LOCKED =
        "SELECT * FROM staff_member WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_FIND_STAFF_ID_BY_EMP_CODE =
        "SELECT id FROM staff_member WHERE society_id = :sid AND employee_code = :code";

    private static final String SQL_INSERT_STAFF = """
        INSERT INTO staff_member (id, society_id, employee_code, full_name, phone, role, department, shift_name, assigned_gate, vendor_name)
        VALUES (:id, :sid, :code, :name, :phone, :role, :dept, :shift, :gate, :vendor)
        """;

    private static final String SQL_MARK_STAFF_INACTIVE =
        "UPDATE staff_member SET active_status = :status WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_ALL_DOMESTIC_HELP =
        "SELECT * FROM domestic_help WHERE society_id = :sid ORDER BY full_name";

    private static final String SQL_FIND_DOMESTIC_HELP_BY_UNIT = """
        SELECT * FROM domestic_help
        WHERE society_id = :sid
          AND (jsonb_array_length(assigned_units_json) = 0
               OR assigned_units_json::text LIKE :unitPattern)
        ORDER BY full_name
        """;

    private static final String SQL_FIND_DOMESTIC_HELP_BY_ID =
        "SELECT * FROM domestic_help WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_DOMESTIC_HELP = """
        INSERT INTO domestic_help (id, society_id, full_name, phone, help_type, police_verified, pass_code)
        VALUES (:id, :sid, :name, :phone, :type, :pv, :code)
        """;

    private static final String SQL_UPDATE_DOMESTIC_HELP_STATUS =
        "UPDATE domestic_help SET status = COALESCE(:status, status) WHERE id = :id AND society_id = :sid";

    private static final String SQL_BLOCK_DOMESTIC_HELP =
        "UPDATE domestic_help SET status = :status WHERE id = :id AND society_id = :sid";

    private static final String SQL_VERIFY_DOMESTIC_HELP =
        "UPDATE domestic_help SET police_verified = TRUE WHERE id = :id AND society_id = :sid";

    private final DbSupport db;

    public StaffAndHelpRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findAllStaff(UUID societyId) {
        return db.queryList(SQL_FIND_ALL_STAFF, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findStaffOrThrow(UUID staffId, UUID societyId, boolean forUpdate) {
        String sql = forUpdate ? SQL_FIND_STAFF_BY_ID_LOCKED : SQL_FIND_STAFF_BY_ID;
        return db.queryOneOrThrow(sql, Map.of(ApiConstants.KEY_ID, staffId, PARAM_SID, societyId), ErrorCode.STAFF_NOT_FOUND.name(), MSG_STAFF_NOT_FOUND);
    }

    public Optional<UUID> findStaffIdByEmployeeCode(UUID societyId, String empCode) {
        return db.queryOptional(SQL_FIND_STAFF_ID_BY_EMP_CODE, Map.of(PARAM_SID, societyId, "code", empCode))
            .map(row -> (UUID) row.get(ApiConstants.KEY_ID));
    }

    public Map<String, Object> insertStaff(
            UUID id,
            UUID societyId,
            String employeeCode,
            String fullName,
            String phone,
            String role,
            String department,
            String shiftName,
            String assignedGate,
            String vendorName) {
        db.update(
            SQL_INSERT_STAFF,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("code", employeeCode)
                .addValue(ApiConstants.KEY_NAME, fullName)
                .addValue(COL_PHONE, phone)
                .addValue(ApiConstants.KEY_ROLE, role)
                .addValue("dept", department)
                .addValue("shift", shiftName)
                .addValue("gate", assignedGate)
                .addValue("vendor", vendorName)
        );
        return findStaffOrThrow(id, societyId, false);
    }

    public void markStaffInactive(UUID staffId, UUID societyId) {
        int updated = db.update(
            SQL_MARK_STAFF_INACTIVE,
            Map.of(PARAM_STATUS, StaffActiveStatus.INACTIVE.name(), ApiConstants.KEY_ID, staffId, PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.STAFF_NOT_FOUND.name(), MSG_STAFF_NOT_FOUND);
    }

    public List<Map<String, Object>> findDomesticHelp(UUID societyId) {
        return db.queryList(SQL_FIND_ALL_DOMESTIC_HELP, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findDomesticHelpByUnit(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_FIND_DOMESTIC_HELP_BY_UNIT,
            Map.of(PARAM_SID, societyId, "unitPattern", "%" + unitId + "%")
        );
    }

    public Map<String, Object> findDomesticHelpOrThrow(UUID helpId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_FIND_DOMESTIC_HELP_BY_ID,
            Map.of(ApiConstants.KEY_ID, helpId, PARAM_SID, societyId),
            ErrorCode.DOMESTIC_HELP_NOT_FOUND.name(),
            MSG_HELP_NOT_FOUND
        );
    }

    public Map<String, Object> insertDomesticHelp(
            UUID id,
            UUID societyId,
            String fullName,
            String phone,
            String helpType,
            boolean policeVerified,
            String passCode) {
        db.update(
            SQL_INSERT_DOMESTIC_HELP,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_NAME, fullName)
                .addValue(COL_PHONE, phone)
                .addValue("type", helpType)
                .addValue("pv", policeVerified)
                .addValue("code", passCode)
        );
        return findDomesticHelpOrThrow(id, societyId);
    }

    public Map<String, Object> updateDomesticHelpStatus(UUID helpId, UUID societyId, String status) {
        int updated = db.update(
            SQL_UPDATE_DOMESTIC_HELP_STATUS,
            DbSupport.params().addValue(PARAM_STATUS, status).addValue(ApiConstants.KEY_ID, helpId).addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.DOMESTIC_HELP_NOT_FOUND.name(), MSG_HELP_NOT_FOUND);
        return findDomesticHelpOrThrow(helpId, societyId);
    }

    public void verifyOrBlockDomesticHelp(UUID helpId, UUID societyId, boolean block) {
        int updated = block
            ? db.update(SQL_BLOCK_DOMESTIC_HELP, Map.of(PARAM_STATUS, DomesticHelpStatus.BLOCKED.name(), ApiConstants.KEY_ID, helpId, PARAM_SID, societyId))
            : db.update(SQL_VERIFY_DOMESTIC_HELP, Map.of(ApiConstants.KEY_ID, helpId, PARAM_SID, societyId));
        DbSupport.requireUpdated(updated, ErrorCode.DOMESTIC_HELP_NOT_FOUND.name(), MSG_HELP_NOT_FOUND);
    }

    public Map<String, Object> mapStaff(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put("employeeCode", DbSupport.str(row.get(COL_EMPLOYEE_CODE)));
        out.put(ApiConstants.KEY_NAME, DbSupport.str(row.get(COL_FULL_NAME)));
        out.put("fullName", DbSupport.str(row.get(COL_FULL_NAME)));
        out.put(COL_PHONE, DbSupport.str(row.get(COL_PHONE)));
        out.put(ApiConstants.KEY_ROLE, DbSupport.str(row.get(ApiConstants.KEY_ROLE)));
        out.put(COL_DEPARTMENT, DbSupport.str(row.get(COL_DEPARTMENT)));
        out.put("shiftName", DbSupport.str(row.get(COL_SHIFT_NAME)));
        out.put("assignedGate", DbSupport.str(row.get(COL_ASSIGNED_GATE)));
        out.put("vendorName", DbSupport.str(row.get(COL_VENDOR_NAME)));
        out.put("biometricEnrolled", DbSupport.boolVal(row.get("biometric_enrolled"), true));
        out.put(ApiConstants.KEY_STATUS, DbSupport.str(row.get("active_status")));
        return out;
    }

    public Map<String, Object> mapStaffProfile(Map<String, Object> row) {
        String gate = DbSupport.strOrDefault(row.get(COL_ASSIGNED_GATE), "Main Campus");
        String createdAt = DbSupport.iso(row.get(COL_CREATED_AT));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put("staff_code", DbSupport.str(row.get(COL_EMPLOYEE_CODE)));
        out.put(ApiConstants.KEY_NAME, DbSupport.str(row.get(COL_FULL_NAME)));
        out.put(ApiConstants.KEY_CATEGORY, DbSupport.str(row.get(COL_DEPARTMENT)));
        out.put("employment_status", DbSupport.str(row.get("active_status")));
        out.put("verification_status", STATUS_VERIFIED);
        out.put("police_verification_status", STATUS_VERIFIED);
        out.put("id_document_status", STATUS_VERIFIED);
        out.put(COL_VENDOR_NAME, DbSupport.str(row.get(COL_VENDOR_NAME)));
        out.put("is_vendor_worker", row.get(COL_VENDOR_NAME) != null);
        out.put("assigned_location", gate);
        out.put("assigned_areas", List.of(gate));
        out.put(COL_SHIFT_NAME, DbSupport.strOrDefault(row.get(COL_SHIFT_NAME), "MORNING"));
        out.put("mobile_masked", DbSupport.maskPhone(DbSupport.str(row.get(COL_PHONE))));
        out.put("joining_date", DbSupport.strOrDefault(row.get("joined_date"), "2025-01-01"));
        out.put(COL_CREATED_AT, createdAt);
        out.put("updated_at", createdAt);
        return out;
    }

    public Map<String, Object> mapDomesticHelp(Map<String, Object> row) {
        boolean policeVerified = DbSupport.boolVal(row.get("police_verified"), true);
        String verStatus = policeVerified ? STATUS_VERIFIED : ApiConstants.STATUS_PENDING;
        String createdAt = DbSupport.iso(row.get(COL_CREATED_AT));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(ApiConstants.KEY_NAME, DbSupport.str(row.get(COL_FULL_NAME)));
        out.put("help_type", DbSupport.str(row.get("help_type")));
        out.put("linked_flat_ids", List.of());
        out.put("linked_flat_numbers", List.of(ApiConstants.DEFAULT_UNIT_LABEL));
        out.put("linked_flat_count", 1);
        out.put("access_status", DbSupport.strOrDefault(row.get(ApiConstants.KEY_STATUS), ApiConstants.STATUS_ACTIVE));
        out.put("allowed_entry_days", List.of("MON", "TUE", "WED", "THU", "FRI", "SAT"));
        out.put("verification_status", verStatus);
        out.put("police_verification_status", verStatus);
        out.put("id_document_status", STATUS_VERIFIED);
        out.put("mobile_masked", DbSupport.maskPhone(DbSupport.str(row.get(COL_PHONE))));
        out.put("approved_by_residents", List.of());
        out.put("incident_count", 0);
        out.put("society_approval_status", ApiConstants.STATUS_APPROVED);
        out.put("registered_at", createdAt);
        out.put("updated_at", createdAt);
        return out;
    }
}
