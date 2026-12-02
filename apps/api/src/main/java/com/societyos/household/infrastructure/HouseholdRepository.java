package com.societyos.household.infrastructure;

import com.societyos.household.domain.HouseholdEnums;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence and read-model mapping repository for household members, vehicles, privacy preferences,
 * and the privacy-filtered resident directory.
 */
@Repository
public class HouseholdRepository {

    private static final String KEY_PHONE = "phone";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_WING = "wing";
    private static final String KEY_FLOOR = "floor";
    private static final String KEY_UNIT_NUMBER = "unitNumber";
    private static final String KEY_RELATION = "relation";
    private static final String KEY_COLOR = "color";
    private static final String KEY_CAN_APPROVE_VISITORS = "canApproveVisitors";
    private static final String KEY_CAN_BOOK_FACILITIES = "canBookFacilities";
    private static final String KEY_CAN_VIEW_BILLS = "canViewBills";
    private static final String KEY_CAN_RAISE_COMPLAINTS = "canRaiseComplaints";
    private static final String COL_UNIT_NUMBER = "unit_number";
    private static final String COL_OCCUPANCY_STATUS = "occupancy_status";
    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String ERR_MEMBER_NOT_FOUND = "MEMBER_NOT_FOUND";
    private static final String MSG_MEMBER_NOT_FOUND = "Family member not found";

    private static final String SQL_UNIT_SUMMARY =
        "SELECT id, unit_number, wing, floor, unit_type, area_sq_ft, occupancy_status, dues_status, outstanding_amount, owner_name, tenant_name FROM unit WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_FAMILY_MEMBERS =
        "SELECT * FROM family_member WHERE society_id = :sid AND unit_id = :uid AND status != 'REVOKED' ORDER BY created_at";

    private static final String SQL_FIND_FAMILY_MEMBER_BY_ID =
        "SELECT * FROM family_member WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_FAMILY_MEMBER = """
        INSERT INTO family_member (id, society_id, unit_id, name, relation, phone, email, age_group, can_approve_visitors, can_book_facilities, can_view_bills, can_raise_complaints)
        VALUES (:id, :sid, :uid, :name, :rel, :phone, :email, :age, :v, :f, :b, :c)
        """;

    private static final String SQL_UPDATE_FAMILY_MEMBER = """
        UPDATE family_member SET
            can_approve_visitors = COALESCE(:v, can_approve_visitors),
            can_book_facilities = COALESCE(:f, can_book_facilities),
            can_view_bills = COALESCE(:b, can_view_bills),
            can_raise_complaints = COALESCE(:c, can_raise_complaints),
            status = COALESCE(:status, status),
            updated_at = now()
        WHERE id = :id AND society_id = :sid AND unit_id = :uid
        """;

    private static final String SQL_REVOKE_FAMILY_MEMBER =
        "UPDATE family_member SET status = 'REVOKED', updated_at = now() WHERE id = :id AND society_id = :sid AND unit_id = :uid";

    private static final String SQL_LIST_VEHICLES =
        "SELECT * FROM vehicle WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) AND status != 'REMOVED' ORDER BY created_at DESC";

    private static final String SQL_INSERT_VEHICLE = """
        INSERT INTO vehicle (id, society_id, unit_id, owner_user_id, registration_number, vehicle_type, make_model, color, rfid_tag, ev_compatible)
        VALUES (:id, :sid, :uid, :owner, :reg, :type, :make, :color, :rfid, :ev)
        """;

    private static final String SQL_FIND_VEHICLE_BY_ID =
        "SELECT * FROM vehicle WHERE id = :id AND society_id = :sid";

    private static final String SQL_GET_PRIVACY =
        "SELECT * FROM resident_privacy_setting WHERE user_id = :uid AND society_id = :sid";

    private static final String SQL_INSERT_PRIVACY =
        "INSERT INTO resident_privacy_setting (id, user_id, society_id, unit_id) VALUES (:id, :uid, :sid, :unid) ON CONFLICT DO NOTHING";

    private static final String SQL_UPDATE_PRIVACY = """
        UPDATE resident_privacy_setting SET
            directory_visible = COALESCE(:dv, directory_visible),
            share_phone = COALESCE(:sp, share_phone),
            share_email = COALESCE(:se, share_email),
            share_vehicle = COALESCE(:sv, share_vehicle),
            allow_inter_flat_chat = COALESCE(:chat, allow_inter_flat_chat),
            allow_marketplace_contact = COALESCE(:mkt, allow_marketplace_contact),
            updated_at = now()
        WHERE user_id = :uid AND society_id = :sid
        """;

    private static final String SQL_LIST_DIRECTORY = """
        SELECT un.id AS unit_id, un.unit_number, un.wing, un.floor, un.occupancy_status,
               m.user_id, m.role, COALESCE(p.full_name, u.phone_e164) AS name,
               u.phone_e164, u.email,
               COALESCE(priv.directory_visible, TRUE) AS directory_visible,
               COALESCE(priv.share_phone, FALSE) AS share_phone,
               COALESCE(priv.share_email, FALSE) AS share_email,
               COALESCE(priv.allow_inter_flat_chat, TRUE) AS allow_chat
        FROM unit un
        LEFT JOIN society_membership m ON m.unit_id = un.id AND m.status = 'ACTIVE'
        LEFT JOIN user_account u ON u.id = m.user_id
        LEFT JOIN person p ON p.id = u.person_id
        LEFT JOIN resident_privacy_setting priv ON priv.user_id = u.id AND priv.society_id = un.society_id
        WHERE un.society_id = :sid
        ORDER BY un.wing, un.unit_number
        """;

    private static final String SQL_GET_FLAT_DETAIL =
        "SELECT id, unit_number, wing, floor, unit_type, area_sq_ft, occupancy_status, owner_name FROM unit WHERE id = :id AND society_id = :sid";

    private final DbSupport db;

    public HouseholdRepository(DbSupport db) {
        this.db = db;
    }

    public Optional<Map<String, Object>> findUnitSummary(UUID societyId, UUID unitId) {
        return db.queryOptional(SQL_UNIT_SUMMARY, Map.of(ApiConstants.KEY_ID, unitId, PARAM_SID, societyId));
    }

    public List<Map<String, Object>> listFamilyMembers(UUID societyId, UUID unitId) {
        return db.queryList(SQL_LIST_FAMILY_MEMBERS, Map.of(PARAM_SID, societyId, PARAM_UID, unitId))
            .stream().map(this::mapFamilyMember).toList();
    }

    public Map<String, Object> insertFamilyMember(
            UUID societyId,
            UUID unitId,
            String name,
            String relation,
            String phone,
            String email,
            HouseholdEnums.AgeGroup ageGroup,
            boolean canApproveVisitors,
            boolean canBookFacilities,
            boolean canViewBills,
            boolean canRaiseComplaints) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_FAMILY_MEMBER,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("rel", relation)
                .addValue(KEY_PHONE, phone)
                .addValue(KEY_EMAIL, email)
                .addValue("age", ageGroup.name())
                .addValue("v", canApproveVisitors)
                .addValue("f", canBookFacilities)
                .addValue("b", canViewBills)
                .addValue("c", canRaiseComplaints)
        );
        var row = db.queryOneOrThrow(
            SQL_FIND_FAMILY_MEMBER_BY_ID,
            Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId),
            ERR_MEMBER_NOT_FOUND,
            MSG_MEMBER_NOT_FOUND
        );
        return mapFamilyMember(row);
    }

    public Map<String, Object> updateFamilyMember(
            UUID societyId,
            UUID unitId,
            UUID memberId,
            Object canApproveVisitors,
            Object canBookFacilities,
            Object canViewBills,
            Object canRaiseComplaints,
            String status) {
        int updated = db.update(
            SQL_UPDATE_FAMILY_MEMBER,
            DbSupport.params()
                .addValue("v", canApproveVisitors)
                .addValue("f", canBookFacilities)
                .addValue("b", canViewBills)
                .addValue("c", canRaiseComplaints)
                .addValue(ApiConstants.KEY_STATUS, status)
                .addValue(ApiConstants.KEY_ID, memberId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
        );
        DbSupport.requireUpdated(updated, ERR_MEMBER_NOT_FOUND, MSG_MEMBER_NOT_FOUND);
        var row = db.queryOneOrThrow(
            SQL_FIND_FAMILY_MEMBER_BY_ID,
            Map.of(ApiConstants.KEY_ID, memberId, PARAM_SID, societyId),
            ERR_MEMBER_NOT_FOUND,
            MSG_MEMBER_NOT_FOUND
        );
        return mapFamilyMember(row);
    }

    public void revokeFamilyMember(UUID societyId, UUID unitId, UUID memberId) {
        int updated = db.update(
            SQL_REVOKE_FAMILY_MEMBER,
            Map.of(ApiConstants.KEY_ID, memberId, PARAM_SID, societyId, PARAM_UID, unitId)
        );
        DbSupport.requireUpdated(updated, ERR_MEMBER_NOT_FOUND, MSG_MEMBER_NOT_FOUND);
    }

    public List<Map<String, Object>> listVehicles(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_LIST_VEHICLES,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        ).stream().map(this::mapVehicle).toList();
    }

    public Map<String, Object> insertVehicle(
            UUID societyId,
            UUID unitId,
            UUID ownerUserId,
            String regNumber,
            HouseholdEnums.VehicleType vehicleType,
            String makeModel,
            String color,
            String rfidTag,
            boolean evCompatible) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_VEHICLE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("owner", ownerUserId)
                .addValue("reg", regNumber)
                .addValue("type", vehicleType.name())
                .addValue("make", makeModel)
                .addValue(KEY_COLOR, color)
                .addValue("rfid", rfidTag)
                .addValue("ev", evCompatible)
        );
        var row = db.queryOneOrThrow(
            SQL_FIND_VEHICLE_BY_ID,
            Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId),
            "VEHICLE_NOT_FOUND",
            "Vehicle not found"
        );
        return mapVehicle(row);
    }

    public Map<String, Object> ensureAndGetPrivacy(UUID userId, UUID societyId, UUID unitId) {
        var rows = db.queryList(SQL_GET_PRIVACY, Map.of(PARAM_UID, userId, PARAM_SID, societyId));
        if (rows.isEmpty()) {
            db.update(
                SQL_INSERT_PRIVACY,
                DbSupport.params()
                    .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                    .addValue(PARAM_UID, userId)
                    .addValue(PARAM_SID, societyId)
                    .addValue("unid", unitId)
            );
            rows = db.queryList(SQL_GET_PRIVACY, Map.of(PARAM_UID, userId, PARAM_SID, societyId));
        }
        var p = rows.getFirst();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("directoryVisible", DbSupport.boolVal(p.get("directory_visible"), true));
        m.put("sharePhone", DbSupport.boolVal(p.get("share_phone"), false));
        m.put("shareEmail", DbSupport.boolVal(p.get("share_email"), false));
        m.put("shareVehicle", DbSupport.boolVal(p.get("share_vehicle"), false));
        m.put("allowInterFlatChat", DbSupport.boolVal(p.get("allow_inter_flat_chat"), true));
        m.put("allowMarketplaceContact", DbSupport.boolVal(p.get("allow_marketplace_contact"), true));
        return m;
    }

    public void updatePrivacy(
            UUID userId,
            UUID societyId,
            Object directoryVisible,
            Object sharePhone,
            Object shareEmail,
            Object shareVehicle,
            Object allowChat,
            Object allowMarketplace) {
        db.update(
            SQL_UPDATE_PRIVACY,
            DbSupport.params()
                .addValue("dv", directoryVisible)
                .addValue("sp", sharePhone)
                .addValue("se", shareEmail)
                .addValue("sv", shareVehicle)
                .addValue("chat", allowChat)
                .addValue("mkt", allowMarketplace)
                .addValue(PARAM_UID, userId)
                .addValue(PARAM_SID, societyId)
        );
    }

    public List<Map<String, Object>> listDirectoryRaw(UUID societyId) {
        return db.queryList(SQL_LIST_DIRECTORY, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> getFlatDetail(UUID societyId, UUID unitId) {
        var u = db.queryOneOrThrow(
            SQL_GET_FLAT_DETAIL,
            Map.of(ApiConstants.KEY_ID, unitId, PARAM_SID, societyId),
            "UNIT_NOT_FOUND",
            "Flat not found in this society"
        );
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(u.get(ApiConstants.KEY_ID)));
        out.put(KEY_UNIT_NUMBER, DbSupport.str(u.get(COL_UNIT_NUMBER)));
        out.put(KEY_WING, DbSupport.str(u.get(KEY_WING)));
        out.put(KEY_FLOOR, DbSupport.intVal(u.get(KEY_FLOOR), 1));
        out.put("unitType", DbSupport.str(u.get("unit_type")));
        out.put("areaSqFt", DbSupport.intVal(u.get("area_sq_ft"), 0));
        out.put("occupancyStatus", DbSupport.str(u.get(COL_OCCUPANCY_STATUS)));
        out.put("ownerName", DbSupport.str(u.get("owner_name")));
        return out;
    }

    public UUID resolveUnitId(UUID societyId, String unitRef) {
        return db.resolveUnitId(societyId, unitRef);
    }

    private Map<String, Object> mapFamilyMember(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put(ApiConstants.KEY_NAME, DbSupport.str(r.get(ApiConstants.KEY_NAME)));
        m.put(KEY_RELATION, DbSupport.str(r.get(KEY_RELATION)));
        m.put(KEY_PHONE, DbSupport.str(r.get(KEY_PHONE)));
        m.put(KEY_EMAIL, DbSupport.str(r.get(KEY_EMAIL)));
        m.put("ageGroup", DbSupport.str(r.get("age_group")));
        m.put(KEY_CAN_APPROVE_VISITORS, DbSupport.boolVal(r.get("can_approve_visitors"), true));
        m.put(KEY_CAN_BOOK_FACILITIES, DbSupport.boolVal(r.get("can_book_facilities"), true));
        m.put(KEY_CAN_VIEW_BILLS, DbSupport.boolVal(r.get("can_view_bills"), false));
        m.put(KEY_CAN_RAISE_COMPLAINTS, DbSupport.boolVal(r.get("can_raise_complaints"), true));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        return m;
    }

    private Map<String, Object> mapVehicle(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put("registrationNumber", DbSupport.str(r.get("registration_number")));
        m.put("vehicleType", DbSupport.str(r.get("vehicle_type")));
        m.put("makeModel", DbSupport.str(r.get("make_model")));
        m.put(KEY_COLOR, DbSupport.str(r.get(KEY_COLOR)));
        m.put("rfidTag", DbSupport.str(r.get("rfid_tag")));
        m.put("evCompatible", DbSupport.boolVal(r.get("ev_compatible"), false));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        return m;
    }
}
