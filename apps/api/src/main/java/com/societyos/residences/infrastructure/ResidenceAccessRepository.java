package com.societyos.residences.infrastructure;

import com.societyos.residences.domain.ResidenceEnums.OccupancyKind;
import com.societyos.residences.domain.ResidenceEnums.RequestStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.security.ActorPrincipal;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for residence access requests, approvals, and membership linkage.
 */
@Repository
public class ResidenceAccessRepository {

    private static final String KEY_UNIT_NUMBER_COL = "unit_number";
    private static final String KEY_OCCUPANCY_STATUS = "occupancy_status";
    private static final String KEY_SOCIETY_NAME = "society_name";
    private static final String KEY_SOCIETY_NAME_CAMEL = "societyName";
    private static final String PARAM_UID = "uid";
    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_STATUS = "status";
    private static final String STATUS_ACTIVE = ApiConstants.STATUS_ACTIVE;
    private static final String APPROVAL_TYPE_RESIDENCE = "RESIDENCE_ACCESS";
    private static final String REF_ENTITY_RESIDENCE_REQUEST = "RESIDENCE_ACCESS_REQUEST";
    private static final String DEFAULT_APPROVAL_PRIORITY = "HIGH";
    private static final String MSG_REQUEST_NOT_FOUND = "Residence request not found";

    private static final String SQL_LIST_MEMBERSHIP_RESIDENCES = """
        SELECT m.id, m.society_id, s.code AS society_code, s.name AS society_name, s.city,
               m.unit_id, un.unit_number, un.wing, un.floor, un.occupancy_status, m.role, m.status, m.is_household_admin
        FROM society_membership m
        JOIN society s ON s.id = m.society_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE m.user_id = :uid AND m.unit_id IS NOT NULL
        ORDER BY m.created_at ASC
        """;

    private static final String SQL_LIST_USER_REQUESTS = """
        SELECT r.id, r.society_id, s.name AS society_name, r.unit_id, r.unit_label, r.tower_name,
               r.requested_role, r.occupancy_status, r.status, r.rejection_reason, r.notes, r.created_at
        FROM residence_access_request r
        JOIN society s ON s.id = r.society_id
        WHERE r.user_id = :uid
        ORDER BY r.created_at DESC
        """;

    private static final String SQL_FIND_MEMBERSHIP_DETAIL = """
        SELECT m.id, m.society_id, s.code AS society_code, s.name AS society_name, s.city,
               m.unit_id, un.unit_number, un.wing, un.floor, un.occupancy_status, m.role, m.status, m.is_household_admin
        FROM society_membership m
        JOIN society s ON s.id = m.society_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE m.id = :id AND (m.user_id = :uid OR :isPlatformAdmin OR (:isSocietyAdmin AND m.society_id = :sid))
        """;

    private static final String SQL_FIND_REQUEST_DETAIL = """
        SELECT r.id, r.society_id, s.name AS society_name, r.unit_id, r.unit_label, r.tower_name,
               r.requested_role, r.occupancy_status, r.status, r.rejection_reason, r.notes, r.created_at
        FROM residence_access_request r
        JOIN society s ON s.id = r.society_id
        WHERE r.id = :id AND (r.user_id = :uid OR :isPlatformAdmin OR (:isSocietyAdmin AND r.society_id = :sid))
        """;

    private static final String SQL_INSERT_ACCESS_REQUEST = """
        INSERT INTO residence_access_request (id, user_id, society_id, unit_id, requested_role, occupancy_status, unit_label, tower_name, notes, status)
        VALUES (:id, :uid, :sid, :unid, :role, :occ, :unitLabel, :tower, :notes, :status)
        """;

    private static final String SQL_INSERT_APPROVAL_ITEM = """
        INSERT INTO approval_item (id, society_id, approval_number, approval_type, requested_by, requested_by_role, unit_id, unit_number, wing, priority, status, assigned_role, summary, reference_entity_type, reference_entity_id)
        VALUES (:id, :sid, :num, :approvalType, :by, :byRole, :unid, :unitLabel, :wing, :priority, :status, :assignedRole, :summary, :refType, :refId)
        """;

    private static final String SQL_FIND_ACTIVE_MEMBERSHIP =
        "SELECT society_id, unit_id FROM society_membership WHERE id = :id AND user_id = :uid AND status = :status";

    private static final String SQL_LOCK_REQUEST_BY_ID =
        "SELECT user_id, society_id, unit_id, unit_label, requested_role, status FROM residence_access_request WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_APPROVE_REQUEST =
        "UPDATE residence_access_request SET status = :status, reviewed_by = :by, reviewed_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_UPSERT_MEMBERSHIP = """
        INSERT INTO society_membership (id, user_id, society_id, unit_id, role, is_household_admin, status, verified_at)
        VALUES (:id, :uid, :sid, :unid, :role, TRUE, :status, now())
        ON CONFLICT (user_id, society_id, unit_id, role) DO UPDATE SET status = :status, verified_at = now()
        """;

    private static final String SQL_REJECT_REQUEST =
        "UPDATE residence_access_request SET status = :status, rejection_reason = :reason, reviewed_by = :by, reviewed_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_WITHDRAW_REQUEST =
        "UPDATE residence_access_request SET status = :status WHERE id = :id AND user_id = :uid";

    private static final String SQL_UPDATE_MEMBERSHIP_REQUEST_STATUS =
        "UPDATE residence_access_request SET status = :status, updated_at = now() WHERE id = :id AND user_id = :uid";

    private final DbSupport db;

    public ResidenceAccessRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> listMembershipResidences(UUID userId, UUID activeUnitId) {
        return db.queryList(SQL_LIST_MEMBERSHIP_RESIDENCES, Map.of(PARAM_UID, userId))
            .stream().map(r -> mapMembershipToResidence(r, activeUnitId)).toList();
    }

    public List<Map<String, Object>> listAccessRequests(UUID userId) {
        return db.queryList(SQL_LIST_USER_REQUESTS, Map.of(PARAM_UID, userId))
            .stream().map(this::mapRequest).toList();
    }

    public Optional<Map<String, Object>> findResidenceOrRequestDetail(
            UUID recordId, ActorPrincipal actor, boolean isSocietyAdmin) {
        var params = DbSupport.params()
            .addValue(ApiConstants.KEY_ID, recordId)
            .addValue(PARAM_UID, actor.userId())
            .addValue(PARAM_SID, actor.societyId())
            .addValue("isPlatformAdmin", actor.platformAdmin())
            .addValue("isSocietyAdmin", isSocietyAdmin);

        var mRows = db.queryList(SQL_FIND_MEMBERSHIP_DETAIL, params);
        if (!mRows.isEmpty()) {
            return Optional.of(mapMembershipToResidence(mRows.getFirst(), actor.unitId()));
        }
        var rRows = db.queryList(SQL_FIND_REQUEST_DETAIL, params);
        if (!rRows.isEmpty()) {
            return Optional.of(mapRequest(rRows.getFirst()));
        }
        return Optional.empty();
    }

    public void insertAccessRequest(
            UUID reqId,
            UUID userId,
            UUID societyId,
            UUID unitId,
            String role,
            OccupancyKind occ,
            String unitLabel,
            String towerName,
            String notes) {
        db.update(
            SQL_INSERT_ACCESS_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, reqId)
                .addValue(PARAM_UID, userId)
                .addValue(PARAM_SID, societyId)
                .addValue("unid", unitId)
                .addValue(ApiConstants.KEY_ROLE, role)
                .addValue("occ", occ.name())
                .addValue(ApiConstants.KEY_UNIT_LABEL, unitLabel)
                .addValue("tower", towerName)
                .addValue(ApiConstants.KEY_NOTES, notes)
                .addValue(PARAM_STATUS, RequestStatus.PENDING.name())
        );
    }

    public void insertApprovalItem(
            UUID societyId,
            String approvalNumber,
            String actorName,
            String actorRole,
            UUID unitId,
            String unitLabel,
            String towerName,
            String summary,
            UUID reqId) {
        db.update(
            SQL_INSERT_APPROVAL_ITEM,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("num", approvalNumber)
                .addValue("approvalType", APPROVAL_TYPE_RESIDENCE)
                .addValue("by", actorName)
                .addValue("byRole", actorRole)
                .addValue("unid", unitId)
                .addValue(ApiConstants.KEY_UNIT_LABEL, unitLabel)
                .addValue("wing", towerName == null ? "A" : towerName)
                .addValue("priority", DEFAULT_APPROVAL_PRIORITY)
                .addValue(PARAM_STATUS, RequestStatus.PENDING.name())
                .addValue("assignedRole", ApiConstants.ROLE_SOCIETY_ADMIN)
                .addValue("summary", summary)
                .addValue("refType", REF_ENTITY_RESIDENCE_REQUEST)
                .addValue("refId", reqId)
        );
    }

    public Optional<Map<String, Object>> findActiveMembershipScope(UUID membershipId, UUID userId) {
        return db.queryOptional(
            SQL_FIND_ACTIVE_MEMBERSHIP,
            Map.of(ApiConstants.KEY_ID, membershipId, PARAM_UID, userId, PARAM_STATUS, STATUS_ACTIVE)
        );
    }

    public Map<String, Object> lockRequestForDecision(UUID societyId, UUID requestId) {
        return db.queryOneOrThrow(
            SQL_LOCK_REQUEST_BY_ID,
            Map.of(ApiConstants.KEY_ID, requestId, PARAM_SID, societyId),
            ErrorCode.REQUEST_NOT_FOUND.name(),
            MSG_REQUEST_NOT_FOUND
        );
    }

    public void approveRequestAndUpsertMembership(
            UUID societyId, UUID requestId, UUID reviewerId, UUID residentUserId, UUID unitId, String role) {
        db.update(
            SQL_APPROVE_REQUEST,
            Map.of(PARAM_STATUS, RequestStatus.APPROVED.name(), "by", reviewerId, ApiConstants.KEY_ID, requestId, PARAM_SID, societyId)
        );
        db.update(
            SQL_UPSERT_MEMBERSHIP,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_UID, residentUserId)
                .addValue(PARAM_SID, societyId)
                .addValue("unid", unitId)
                .addValue(ApiConstants.KEY_ROLE, role)
                .addValue(PARAM_STATUS, STATUS_ACTIVE)
        );
    }

    public void rejectRequest(UUID societyId, UUID requestId, String reason, UUID reviewerId) {
        int updated = db.update(
            SQL_REJECT_REQUEST,
            DbSupport.params()
                .addValue(PARAM_STATUS, RequestStatus.REJECTED.name())
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue("by", reviewerId)
                .addValue(ApiConstants.KEY_ID, requestId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.REQUEST_NOT_FOUND.name(), MSG_REQUEST_NOT_FOUND);
    }

    public void withdrawRequest(UUID requestId, UUID userId) {
        int updated = db.update(
            SQL_WITHDRAW_REQUEST,
            Map.of(PARAM_STATUS, RequestStatus.CANCELLED.name(), ApiConstants.KEY_ID, requestId, PARAM_UID, userId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.REQUEST_NOT_FOUND.name(), MSG_REQUEST_NOT_FOUND);
    }

    public void updateMembershipRequestLifecycle(UUID requestId, UUID userId, RequestStatus status) {
        db.update(
            SQL_UPDATE_MEMBERSHIP_REQUEST_STATUS,
            Map.of(PARAM_STATUS, status.name(), ApiConstants.KEY_ID, requestId, PARAM_UID, userId)
        );
    }

    private Map<String, Object> mapMembershipToResidence(Map<String, Object> r, UUID activeUnitId) {
        UUID unitId = (UUID) r.get(ApiConstants.COL_UNIT_ID);
        String idStr = DbSupport.str(r.get(ApiConstants.KEY_ID));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, idStr);
        m.put("residenceAccessId", idStr);
        m.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(r.get(ApiConstants.COL_SOCIETY_ID)));
        m.put("societyCode", DbSupport.str(r.get("society_code")));
        m.put(KEY_SOCIETY_NAME_CAMEL, DbSupport.str(r.get(KEY_SOCIETY_NAME)));
        m.put("city", DbSupport.str(r.get("city")));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(unitId));
        m.put("unitNumber", DbSupport.str(r.get(KEY_UNIT_NUMBER_COL)));
        m.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.str(r.get(KEY_UNIT_NUMBER_COL)));
        m.put("wing", DbSupport.str(r.get("wing")));
        m.put("floor", DbSupport.intVal(r.get("floor"), 1));
        m.put(ApiConstants.KEY_ROLE, DbSupport.str(r.get(ApiConstants.KEY_ROLE)));
        m.put("occupancyStatus", DbSupport.str(r.get(KEY_OCCUPANCY_STATUS)));
        m.put(ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE);
        m.put("isPrimary", activeUnitId != null && activeUnitId.equals(unitId));
        m.put("isHouseholdAdmin", DbSupport.boolVal(r.get("is_household_admin"), false));
        return m;
    }

    private Map<String, Object> mapRequest(Map<String, Object> r) {
        String idStr = DbSupport.str(r.get(ApiConstants.KEY_ID));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, idStr);
        m.put("residenceAccessId", idStr);
        m.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(r.get(ApiConstants.COL_SOCIETY_ID)));
        m.put(KEY_SOCIETY_NAME_CAMEL, DbSupport.str(r.get(KEY_SOCIETY_NAME)));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.str(r.get(ApiConstants.COL_UNIT_LABEL)));
        m.put("towerName", DbSupport.str(r.get("tower_name")));
        m.put(ApiConstants.KEY_ROLE, DbSupport.str(r.get("requested_role")));
        m.put("occupancyStatus", DbSupport.str(r.get(KEY_OCCUPANCY_STATUS)));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        m.put("rejectionReason", DbSupport.str(r.get("rejection_reason")));
        m.put(ApiConstants.KEY_NOTES, DbSupport.str(r.get(ApiConstants.KEY_NOTES)));
        m.put(ApiConstants.KEY_CREATED_AT, DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        return m;
    }
}
