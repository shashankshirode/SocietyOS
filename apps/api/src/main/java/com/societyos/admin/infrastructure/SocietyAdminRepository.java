package com.societyos.admin.infrastructure;

import com.societyos.admin.domain.AdminEnums;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence and read-model mapping repository for Society Admin setup, units, residents, and approvals.
 */
@Repository
public class SocietyAdminRepository {

    private static final String KEY_UNIT_NUMBER = "unit_number";
    private static final String KEY_OCCUPANCY_STATUS = "occupancy_status";
    private static final String KEY_KYC_STATUS = "kyc_status";
    private static final String KEY_DOCUMENT_STATUS = "document_status";
    private static final String KEY_CODE = "code";
    private static final String COL_FLOOR = "floor";
    private static final String COL_WING = "wing";
    private static final String ERR_APPROVAL_NOT_FOUND = "APPROVAL_NOT_FOUND";
    private static final String MSG_APPROVAL_NOT_FOUND = "Approval item not found";
    private static final String ERR_UNIT_NOT_FOUND = "UNIT_NOT_FOUND";

    private static final String SQL_DASHBOARD_KPIS = """
        SELECT
            (SELECT COUNT(*) FROM unit WHERE society_id = :sid) AS total_units,
            (SELECT COUNT(*) FROM unit WHERE society_id = :sid AND occupancy_status != 'VACANT') AS occupied_units,
            (SELECT COUNT(*) FROM society_membership WHERE society_id = :sid AND role = 'RESIDENT_OWNER' AND status = 'ACTIVE') AS owner_count,
            (SELECT COUNT(*) FROM society_membership WHERE society_id = :sid AND role = 'RESIDENT_TENANT' AND status = 'ACTIVE') AS tenant_count,
            (SELECT COUNT(*) FROM approval_item WHERE society_id = :sid AND status = 'PENDING')
                + (SELECT COUNT(*) FROM residence_access_request WHERE society_id = :sid AND status = 'PENDING') AS pending_approvals,
            (SELECT COUNT(*) FROM complaint WHERE society_id = :sid AND status IN ('OPEN', 'IN_PROGRESS', 'REOPENED')) AS open_complaints,
            (SELECT COUNT(*) FROM noc_request WHERE society_id = :sid AND status IN ('PENDING', 'UNDER_REVIEW', 'BLOCKED_BY_DUES')) AS pending_nocs,
            (SELECT COUNT(*) FROM notice WHERE society_id = :sid AND status = 'PUBLISHED') AS published_notices,
            (SELECT COALESCE(SUM(amount), 0) FROM payment_transaction WHERE society_id = :sid AND status = 'COMPLETED') AS collected_amount,
            (SELECT COUNT(*) FROM unit WHERE society_id = :sid AND outstanding_amount > 0) AS defaulters,
            (SELECT COUNT(*) FROM compliance_task WHERE society_id = :sid AND status != 'COMPLETED') AS compliance_alerts
        """;

    private static final String SQL_LIST_UNITS =
        "SELECT * FROM unit WHERE society_id = :sid ORDER BY wing, floor, unit_number";

    private static final String SQL_GET_UNIT =
        "SELECT * FROM unit WHERE id = :id AND society_id = :sid";

    private static final String SQL_GET_UNIT_BY_ID =
        "SELECT * FROM unit WHERE id = :id";

    private static final String SQL_INSERT_UNIT = """
        INSERT INTO unit (id, society_id, code, unit_number, wing, floor, unit_type, area_sq_ft, occupancy_status, owner_name)
        VALUES (:id, :sid, :code, :num, :wing, :floor, :type, :area, :occ, :owner)
        """;

    private static final String SQL_LIST_RESIDENTS = """
        SELECT m.id, m.user_id, m.unit_id, m.role, m.status, m.is_household_admin, m.created_at,
               COALESCE(p.full_name, u.phone_e164) AS name,
               u.phone_e164, u.email, un.unit_number, un.wing, un.occupancy_status, un.kyc_status, un.document_status
        FROM society_membership m
        JOIN user_account u ON u.id = m.user_id
        LEFT JOIN person p ON p.id = u.person_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE m.society_id = :sid
        ORDER BY un.wing, un.unit_number, p.full_name
        """;

    private static final String SQL_GET_RESIDENT_DETAIL = """
        SELECT m.id, m.user_id, m.unit_id, m.role, m.status, m.is_household_admin, m.created_at,
               COALESCE(p.full_name, u.phone_e164) AS name,
               u.phone_e164, u.email, un.unit_number, un.wing, un.occupancy_status, un.kyc_status, un.document_status
        FROM society_membership m
        JOIN user_account u ON u.id = m.user_id
        LEFT JOIN person p ON p.id = u.person_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE m.society_id = :sid AND (m.id = :targetId OR m.user_id = :targetId)
        ORDER BY m.created_at DESC
        LIMIT 1
        """;

    private static final String SQL_FIND_EXISTING_MEMBERSHIP = """
        SELECT id FROM society_membership
        WHERE user_id = :uid AND society_id = :sid AND unit_id IS NOT DISTINCT FROM :unitId AND role = :role
        """;

    private static final String SQL_INSERT_MEMBERSHIP = """
        INSERT INTO society_membership (id, user_id, person_id, society_id, unit_id, role, is_household_admin, status, verified_at)
        VALUES (:id, :uid, (SELECT person_id FROM user_account WHERE id = :uid), :sid, :unitId, :role, :householdAdmin, :status, now())
        """;

    private static final String SQL_UPDATE_MEMBERSHIP = """
        UPDATE society_membership
        SET status = :status,
            is_household_admin = :householdAdmin,
            verified_at = now()
        WHERE id = :id
        """;

    private static final String SQL_UPDATE_UNIT_OCCUPANT = """
        UPDATE unit
        SET occupancy_status = CASE WHEN :role = 'RESIDENT_TENANT' THEN 'TENANT_OCCUPIED' ELSE 'OWNER_OCCUPIED' END,
            owner_name = CASE WHEN :role = 'RESIDENT_OWNER' THEN :fullName ELSE owner_name END,
            tenant_name = CASE WHEN :role = 'RESIDENT_TENANT' THEN :fullName ELSE tenant_name END,
            updated_at = now()
        WHERE id = :unitId AND society_id = :sid
        """;

    private static final String SQL_LIST_APPROVALS =
        "SELECT * FROM approval_item WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_APPROVAL_REF =
        "SELECT reference_entity_type, reference_entity_id, status FROM approval_item WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_GET_APPROVAL =
        "SELECT * FROM approval_item WHERE id = :id AND society_id = :sid";

    private static final String SQL_DECIDE_APPROVAL =
        "UPDATE approval_item SET status = :status, notes = COALESCE(:notes, notes), decided_by = :by, decided_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_REQUEST_APPROVAL_INFO =
        "UPDATE approval_item SET status = :status, notes = :info WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_HIERARCHY =
        "SELECT * FROM society_node WHERE society_id = :sid ORDER BY sort_order, name";

    private static final String SQL_INSERT_HIERARCHY_NODE =
        "INSERT INTO society_node (id, society_id, parent_node_id, node_type, name, code, sort_order) VALUES (:id, :sid, :pid, :type, :name, :code, :ord)";

    private static final String SQL_LIST_SETTINGS =
        "SELECT setting_key, setting_value FROM society_setting WHERE society_id = :sid";

    private static final String SQL_UPSERT_SETTING = """
        INSERT INTO society_setting (id, society_id, setting_key, setting_value, updated_by, updated_at)
        VALUES (:id, :sid, :key, :val, :uid, now())
        ON CONFLICT (society_id, setting_key) DO UPDATE SET setting_value = EXCLUDED.setting_value, updated_by = EXCLUDED.updated_by, updated_at = now()
        """;

    private final DbSupport db;

    public SocietyAdminRepository(DbSupport db) {
        this.db = db;
    }

    public Map<String, Object> fetchDashboardMetrics(UUID societyId) {
        var kpis = db.queryOneOrThrow(
            SQL_DASHBOARD_KPIS,
            Map.of(ApiConstants.PARAM_SID, societyId),
            "SOCIETY_DASHBOARD_ERROR",
            "Unable to compute society dashboard metrics"
        );

        int totalUnits = DbSupport.intVal(kpis.get("total_units"), 0);
        int occupiedUnits = DbSupport.intVal(kpis.get("occupied_units"), 0);

        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("total_units", totalUnits);
        dto.put("occupied_units", occupiedUnits);
        dto.put("vacant_units", Math.max(0, totalUnits - occupiedUnits));
        dto.put("owner_count", DbSupport.intVal(kpis.get("owner_count"), 0));
        dto.put("tenant_count", DbSupport.intVal(kpis.get("tenant_count"), 0));
        dto.put("pending_approvals_count", DbSupport.intVal(kpis.get("pending_approvals"), 0));
        dto.put("open_complaints_count", DbSupport.intVal(kpis.get("open_complaints"), 0));
        dto.put("pending_nocs_count", DbSupport.intVal(kpis.get("pending_nocs"), 0));
        dto.put("unread_notices_count", DbSupport.intVal(kpis.get("published_notices"), 0));
        dto.put("this_month_collection", kpis.get("collected_amount") != null ? kpis.get("collected_amount") : BigDecimal.ZERO);
        dto.put("defaulter_count", DbSupport.intVal(kpis.get("defaulters"), 0));
        dto.put("compliance_alerts", DbSupport.intVal(kpis.get("compliance_alerts"), 0));
        dto.put("last_updated_at", Instant.now().toString());
        return dto;
    }

    public List<Map<String, Object>> listUnits(UUID societyId) {
        return db.queryList(SQL_LIST_UNITS, Map.of(ApiConstants.PARAM_SID, societyId))
            .stream().map(this::mapAdminUnit).toList();
    }

    public Map<String, Object> getUnit(UUID societyId, UUID unitId) {
        var row = db.queryOneOrThrow(
            SQL_GET_UNIT,
            Map.of(ApiConstants.KEY_ID, unitId, ApiConstants.PARAM_SID, societyId),
            ERR_UNIT_NOT_FOUND,
            "Unit not found"
        );
        return mapAdminUnit(row);
    }

    public Map<String, Object> insertUnit(
            UUID societyId,
            UUID id,
            String normalizedUnit,
            String wing,
            int floor,
            String unitType,
            int areaSqFt,
            AdminEnums.UnitOccupancyStatus occupancyStatus,
            String ownerName) {
        db.update(
            SQL_INSERT_UNIT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(ApiConstants.PARAM_SID, societyId)
                .addValue(KEY_CODE, "unit-" + normalizedUnit.toLowerCase())
                .addValue("num", normalizedUnit)
                .addValue(COL_WING, wing)
                .addValue(COL_FLOOR, floor)
                .addValue("type", unitType)
                .addValue("area", areaSqFt)
                .addValue("occ", occupancyStatus.name())
                .addValue("owner", ownerName)
        );
        var row = db.queryOneOrThrow(SQL_GET_UNIT_BY_ID, Map.of(ApiConstants.KEY_ID, id), ERR_UNIT_NOT_FOUND, "Created unit could not be retrieved");
        return mapAdminUnit(row);
    }

    public List<Map<String, Object>> listResidents(UUID societyId) {
        return db.queryList(SQL_LIST_RESIDENTS, Map.of(ApiConstants.PARAM_SID, societyId))
            .stream().map(this::mapResidentRow).toList();
    }

    public Map<String, Object> findResidentDetail(UUID societyId, UUID targetId) {
        var row = db.queryOneOrThrow(
            SQL_GET_RESIDENT_DETAIL,
            Map.of(ApiConstants.PARAM_SID, societyId, "targetId", targetId),
            "RESIDENT_NOT_FOUND",
            "Resident member not found in society"
        );
        return mapResidentRow(row);
    }

    public UUID upsertMemberMembership(
            UUID societyId,
            UUID userId,
            UUID unitId,
            String role,
            boolean householdAdmin,
            String status,
            String fullName) {
        Map<String, Object> findParams = new java.util.HashMap<>();
        findParams.put("uid", userId);
        findParams.put(ApiConstants.PARAM_SID, societyId);
        findParams.put("unitId", unitId);
        findParams.put(ApiConstants.KEY_ROLE, role);
        var existing = db.queryList(SQL_FIND_EXISTING_MEMBERSHIP, findParams, UUID.class);
        UUID membershipId;
        if (existing.isEmpty()) {
            membershipId = UUID.randomUUID();
            db.update(
                SQL_INSERT_MEMBERSHIP,
                DbSupport.params()
                    .addValue(ApiConstants.KEY_ID, membershipId)
                    .addValue("uid", userId)
                    .addValue(ApiConstants.PARAM_SID, societyId)
                    .addValue("unitId", unitId)
                    .addValue(ApiConstants.KEY_ROLE, role)
                    .addValue("householdAdmin", householdAdmin)
                    .addValue(ApiConstants.KEY_STATUS, status)
            );
        } else {
            membershipId = existing.getFirst();
            db.update(
                SQL_UPDATE_MEMBERSHIP,
                DbSupport.params()
                    .addValue(ApiConstants.KEY_ID, membershipId)
                    .addValue("householdAdmin", householdAdmin)
                    .addValue(ApiConstants.KEY_STATUS, status)
            );
        }
        if (unitId != null && ("RESIDENT_OWNER".equals(role) || "RESIDENT_TENANT".equals(role))) {
            db.update(
                SQL_UPDATE_UNIT_OCCUPANT,
                DbSupport.params()
                    .addValue(ApiConstants.KEY_ROLE, role)
                    .addValue("fullName", fullName)
                    .addValue("unitId", unitId)
                    .addValue(ApiConstants.PARAM_SID, societyId)
            );
        }
        return membershipId;
    }

    public List<Map<String, Object>> listApprovals(UUID societyId) {
        return db.queryList(SQL_LIST_APPROVALS, Map.of(ApiConstants.PARAM_SID, societyId))
            .stream().map(this::mapApprovalRow).toList();
    }

    public Map<String, Object> lockApprovalForDecision(UUID societyId, UUID approvalId) {
        return db.queryOneOrThrow(
            SQL_FIND_APPROVAL_REF,
            Map.of(ApiConstants.KEY_ID, approvalId, ApiConstants.PARAM_SID, societyId),
            ERR_APPROVAL_NOT_FOUND,
            MSG_APPROVAL_NOT_FOUND
        );
    }

    public void updateApprovalDecision(
            UUID societyId, UUID approvalId, AdminEnums.ApprovalDecision decision, String notes, UUID actorUserId) {
        int updated = db.update(
            SQL_DECIDE_APPROVAL,
            DbSupport.params()
                .addValue(ApiConstants.KEY_STATUS, decision.name())
                .addValue(ApiConstants.KEY_NOTES, notes)
                .addValue("by", actorUserId)
                .addValue(ApiConstants.KEY_ID, approvalId)
                .addValue(ApiConstants.PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ERR_APPROVAL_NOT_FOUND, MSG_APPROVAL_NOT_FOUND);
    }

    public void requestApprovalInfo(UUID societyId, UUID approvalId, String infoRequired) {
        int updated = db.update(
            SQL_REQUEST_APPROVAL_INFO,
            DbSupport.params()
                .addValue(ApiConstants.KEY_STATUS, AdminEnums.ApprovalDecision.INFO_REQUESTED.name())
                .addValue("info", infoRequired)
                .addValue(ApiConstants.KEY_ID, approvalId)
                .addValue(ApiConstants.PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ERR_APPROVAL_NOT_FOUND, MSG_APPROVAL_NOT_FOUND);
    }

    public Map<String, Object> getApprovalDetail(UUID societyId, UUID approvalId) {
        return db.queryOneOrThrow(
            SQL_GET_APPROVAL,
            Map.of(ApiConstants.KEY_ID, approvalId, ApiConstants.PARAM_SID, societyId),
            ERR_APPROVAL_NOT_FOUND,
            MSG_APPROVAL_NOT_FOUND
        );
    }

    public List<Map<String, Object>> listHierarchy(UUID societyId) {
        return db.queryList(SQL_LIST_HIERARCHY, Map.of(ApiConstants.PARAM_SID, societyId))
            .stream().map(this::mapHierarchyRow).toList();
    }

    public void insertHierarchyNode(
            UUID societyId, UUID id, UUID parentNodeId, AdminEnums.SocietyNodeType nodeType, String name, String code, int sortOrder) {
        db.update(
            SQL_INSERT_HIERARCHY_NODE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(ApiConstants.PARAM_SID, societyId)
                .addValue("pid", parentNodeId)
                .addValue("type", nodeType.name())
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue(KEY_CODE, code)
                .addValue("ord", sortOrder)
        );
    }

    public Map<String, Object> updateHierarchyNode(
            UUID societyId, UUID nodeId, String name, AdminEnums.SocietyNodeType nodeType, String code, Integer sortOrder) {
        int updated = db.update(
            """
            UPDATE society_node
            SET name = COALESCE(:name, name),
                node_type = COALESCE(:type, node_type),
                code = COALESCE(:code, code),
                sort_order = COALESCE(:ord, sort_order)
            WHERE id = :id AND society_id = :sid
            """,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, nodeId)
                .addValue(ApiConstants.PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("type", nodeType != null ? nodeType.name() : null)
                .addValue(KEY_CODE, code)
                .addValue("ord", sortOrder)
        );
        DbSupport.requireUpdated(updated, "HIERARCHY_NODE_NOT_FOUND", "Building / hierarchy node not found");
        return mapHierarchyRow(db.queryOneOrThrow(
            "SELECT * FROM society_node WHERE id = :id AND society_id = :sid",
            Map.of(ApiConstants.KEY_ID, nodeId, ApiConstants.PARAM_SID, societyId),
            "HIERARCHY_NODE_NOT_FOUND",
            "Building / hierarchy node not found"
        ));
    }

    public void deleteHierarchyNode(UUID societyId, UUID nodeId) {
        db.update(
            "UPDATE unit SET node_id = NULL WHERE society_id = :sid AND node_id = :id",
            Map.of(ApiConstants.PARAM_SID, societyId, ApiConstants.KEY_ID, nodeId)
        );
        int deleted = db.update(
            "DELETE FROM society_node WHERE id = :id AND society_id = :sid",
            Map.of(ApiConstants.KEY_ID, nodeId, ApiConstants.PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(deleted, "HIERARCHY_NODE_NOT_FOUND", "Building / hierarchy node not found");
    }

    public Map<String, Object> getSettings(UUID societyId) {
        var rows = db.queryList(SQL_LIST_SETTINGS, Map.of(ApiConstants.PARAM_SID, societyId));
        Map<String, Object> out = new LinkedHashMap<>();
        for (var r : rows) {
            out.put(DbSupport.str(r.get("setting_key")), db.parseJsonMap(r.get("setting_value")));
        }
        return out;
    }

    public void saveSetting(UUID societyId, String key, Object value, UUID actorUserId) {
        db.update(
            SQL_UPSERT_SETTING,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(ApiConstants.PARAM_SID, societyId)
                .addValue("key", key)
                .addValue("val", db.toJsonb(value))
                .addValue("uid", actorUserId)
        );
    }

    public UUID resolveSocietyId(String societyRef) {
        return db.resolveSocietyId(societyRef);
    }

    public UUID resolveUnitId(UUID societyId, String unitRef) {
        return db.resolveUnitId(societyId, unitRef);
    }

    private Map<String, Object> mapResidentRow(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(ApiConstants.KEY_USER_ID, DbSupport.str(r.get(ApiConstants.COL_USER_ID)));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put(ApiConstants.KEY_NAME, DbSupport.str(r.get(ApiConstants.KEY_NAME)));
        m.put(ApiConstants.KEY_ROLE, DbSupport.str(r.get(ApiConstants.KEY_ROLE)));
        m.put(KEY_UNIT_NUMBER, DbSupport.strOrDefault(r.get(KEY_UNIT_NUMBER), "COMMON"));
        m.put(COL_WING, DbSupport.strOrDefault(r.get(COL_WING), "HQ"));
        m.put(KEY_OCCUPANCY_STATUS, DbSupport.strOrDefault(r.get(KEY_OCCUPANCY_STATUS), ApiConstants.STATUS_ACTIVE));
        m.put(KEY_KYC_STATUS, DbSupport.strOrDefault(r.get(KEY_KYC_STATUS), "VERIFIED"));
        m.put(KEY_DOCUMENT_STATUS, DbSupport.strOrDefault(r.get(KEY_DOCUMENT_STATUS), "COMPLETE"));
        m.put("access_status", DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        m.put("isHouseholdAdmin", Boolean.TRUE.equals(r.get("is_household_admin")));
        m.put("mobile_masked", DbSupport.maskPhone(DbSupport.str(r.get("phone_e164"))));
        m.put("email_masked", DbSupport.maskEmail(DbSupport.str(r.get("email"))));
        m.put("registered_at", DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        return m;
    }

    private Map<String, Object> mapApprovalRow(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put("approval_number", DbSupport.str(r.get("approval_number")));
        m.put("type", DbSupport.str(r.get("approval_type")));
        m.put("requested_by", DbSupport.str(r.get("requested_by")));
        m.put("requested_by_role", DbSupport.str(r.get("requested_by_role")));
        m.put(KEY_UNIT_NUMBER, DbSupport.strOrDefault(r.get(KEY_UNIT_NUMBER), "-"));
        m.put(COL_WING, DbSupport.strOrDefault(r.get(COL_WING), "-"));
        m.put(ApiConstants.COL_CREATED_AT, DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        m.put("priority", DbSupport.str(r.get("priority")));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        m.put("assigned_role", DbSupport.str(r.get("assigned_role")));
        m.put("summary", DbSupport.str(r.get("summary")));
        m.put(ApiConstants.KEY_NOTES, DbSupport.str(r.get(ApiConstants.KEY_NOTES)));
        m.put("sla_deadline", DbSupport.iso(r.get("sla_deadline")));
        return m;
    }

    private Map<String, Object> mapHierarchyRow(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put("parentNodeId", DbSupport.str(r.get("parent_node_id")));
        m.put("nodeType", DbSupport.str(r.get("node_type")));
        m.put(ApiConstants.KEY_NAME, DbSupport.str(r.get(ApiConstants.KEY_NAME)));
        m.put(KEY_CODE, DbSupport.str(r.get(KEY_CODE)));
        m.put("sortOrder", DbSupport.intVal(r.get("sort_order"), 0));
        return m;
    }

    private Map<String, Object> mapAdminUnit(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(KEY_UNIT_NUMBER, DbSupport.str(r.get(KEY_UNIT_NUMBER)));
        m.put("unitNumber", DbSupport.str(r.get(KEY_UNIT_NUMBER)));
        m.put(COL_WING, DbSupport.str(r.get(COL_WING)));
        m.put(COL_FLOOR, DbSupport.intVal(r.get(COL_FLOOR), 1));
        m.put("unit_type", DbSupport.str(r.get("unit_type")));
        m.put("area_sq_ft", DbSupport.intVal(r.get("area_sq_ft"), 1200));
        m.put(KEY_OCCUPANCY_STATUS, DbSupport.str(r.get(KEY_OCCUPANCY_STATUS)));
        m.put("owner_name", DbSupport.str(r.get("owner_name")));
        m.put("tenant_name", DbSupport.str(r.get("tenant_name")));
        m.put("dues_status", DbSupport.str(r.get("dues_status")));
        m.put("outstanding_amount", DbSupport.dec(r.get("outstanding_amount")));
        m.put("parking_count", DbSupport.intVal(r.get("parking_count"), 1));
        m.put(KEY_DOCUMENT_STATUS, DbSupport.str(r.get(KEY_DOCUMENT_STATUS)));
        m.put(KEY_KYC_STATUS, DbSupport.str(r.get(KEY_KYC_STATUS)));
        m.put("last_activity_at", DbSupport.iso(r.get("updated_at")));
        return m;
    }
}
