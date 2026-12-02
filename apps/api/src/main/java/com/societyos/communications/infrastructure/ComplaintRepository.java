package com.societyos.communications.infrastructure;

import com.societyos.communications.domain.CommunicationEnums.ComplaintStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.UserRole;
import com.societyos.shared.security.ActorPrincipal;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC repository for Helpdesk Complaints, Timeline Updates, and Helpdesk FAQs.
 */
@Repository
public class ComplaintRepository {

    private static final String PARAM_SID = "sid";
    private static final String PARAM_CID = "cid";
    private static final String PARAM_UID = "uid";
    private static final String PARAM_RNAME = "rname";
    private static final String PARAM_UNIT_ID = ApiConstants.KEY_UNIT_ID;
    private static final String PARAM_IS_STAFF = "isStaff";
    private static final String MSG_COMPLAINT_NOT_FOUND = "Complaint not found";

    private static final String COL_UNIT_LABEL = ApiConstants.COL_UNIT_LABEL;
    private static final String COL_CREATED_AT = ApiConstants.COL_CREATED_AT;
    private static final String COL_PRIORITY = "priority";
    private static final String COL_REPORTED_BY_NAME = "reported_by_name";
    private static final String COL_ASSIGNEE_NAME = "assignee_name";
    private static final String COL_SLA_STATUS = "sla_status";
    private static final String COL_TICKET_NUMBER = "ticket_number";

    private static final String SQL_FIND_COMPLAINTS =
        "SELECT * FROM complaint WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC";

    private static final String SQL_FIND_AUTHORIZED_COMPLAINT = """
        SELECT * FROM complaint
        WHERE id = :id AND society_id = :sid
          AND (:isStaff = TRUE OR reported_by_user_id = :uid OR (CAST(:unitId AS uuid) IS NOT NULL AND unit_id = :unitId))
        """;

    private static final String SQL_FIND_AUTHORIZED_COMPLAINT_FOR_UPDATE =
        SQL_FIND_AUTHORIZED_COMPLAINT + " FOR UPDATE";

    private static final String SQL_FIND_COMPLAINT_UPDATES =
        "SELECT * FROM complaint_update WHERE complaint_id = :cid ORDER BY created_at";

    private static final String SQL_UPDATE_COMPLAINT_DETAILS = """
        UPDATE complaint
        SET status = COALESCE(:st, status),
            assignee_name = COALESCE(:ass, assignee_name),
            resolution_note = COALESCE(:res, resolution_note),
            updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_CLOSE_COMPLAINT =
        "UPDATE complaint SET status = :st, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_COMPLAINT_UPDATE = """
        INSERT INTO complaint_update (id, complaint_id, society_id, actor_id, actor_name, actor_role, update_type, message)
        VALUES (:id, :cid, :sid, :aid, :aname, :arole, :utype, :msg)
        """;

    private static final String SQL_INSERT_COMPLAINT = """
        INSERT INTO complaint (
            id, society_id, ticket_number, unit_id, unit_label, wing,
            reported_by_user_id, reported_by_name, category, title, description, priority, status, assignee_role
        )
        VALUES (:id, :sid, :tnum, :uid, :ulabel, :wing, :rby, :rname, :cat, :title, :desc, :prio, :st, :assigneeRole)
        """;

    private static final String SQL_ASSIGN_COMPLAINT =
        "UPDATE complaint SET assignee_name = :a, status = :st, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_REOPEN_COMPLAINT =
        "UPDATE complaint SET status = :st, reopen_count = reopen_count + 1, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_UPDATE_RESOLUTION_STATE = """
        UPDATE complaint
        SET status = :st,
            resolved_at = CASE WHEN :st = :resolvedStatus THEN now() ELSE resolved_at END,
            updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_FIND_COMPLAINT_BY_ID =
        "SELECT * FROM complaint WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_FAQS =
        "SELECT * FROM helpdesk_faq WHERE society_id = :sid ORDER BY sort_order";

    private final DbSupport db;

    public ComplaintRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findComplaints(UUID societyId, UUID unitFilter) {
        return db.queryList(
            SQL_FIND_COMPLAINTS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitFilter)
        );
    }

    public Map<String, Object> requireAuthorizedComplaint(
            ActorPrincipal actor, UUID societyId, UUID complaintId, boolean isStaff, boolean forUpdate) {
        String sql = forUpdate ? SQL_FIND_AUTHORIZED_COMPLAINT_FOR_UPDATE : SQL_FIND_AUTHORIZED_COMPLAINT;
        return db.queryOneOrThrow(
            sql,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, complaintId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_STAFF, isStaff)
                .addValue(PARAM_UID, actor.userId())
                .addValue(PARAM_UNIT_ID, actor.unitId()),
            ErrorCode.COMPLAINT_NOT_FOUND.name(),
            MSG_COMPLAINT_NOT_FOUND
        );
    }

    public List<Map<String, Object>> findComplaintUpdates(UUID complaintId) {
        return db.queryList(SQL_FIND_COMPLAINT_UPDATES, Map.of(PARAM_CID, complaintId));
    }

    public Map<String, Object> updateComplaintDetails(UUID complaintId, UUID societyId, String status, String assignee, String resolutionNote) {
        db.update(
            SQL_UPDATE_COMPLAINT_DETAILS,
            DbSupport.params()
                .addValue("st", status)
                .addValue("ass", assignee)
                .addValue("res", resolutionNote)
                .addValue(ApiConstants.KEY_ID, complaintId)
                .addValue(PARAM_SID, societyId)
        );
        return findComplaintOrThrow(complaintId, societyId);
    }

    public Map<String, Object> closeComplaint(UUID complaintId, UUID societyId) {
        db.update(
            SQL_CLOSE_COMPLAINT,
            Map.of("st", ComplaintStatus.CLOSED.name(), ApiConstants.KEY_ID, complaintId, PARAM_SID, societyId)
        );
        return findComplaintOrThrow(complaintId, societyId);
    }

    public void insertComplaintUpdate(
            UUID id,
            UUID complaintId,
            UUID societyId,
            UUID actorId,
            String actorName,
            String actorRole,
            String updateType,
            String message) {
        db.update(
            SQL_INSERT_COMPLAINT_UPDATE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_CID, complaintId)
                .addValue(PARAM_SID, societyId)
                .addValue("aid", actorId)
                .addValue("aname", actorName)
                .addValue("arole", actorRole)
                .addValue("utype", updateType)
                .addValue("msg", message)
        );
    }

    public Map<String, Object> insertComplaint(
            UUID id,
            UUID societyId,
            String ticketNumber,
            UUID unitId,
            String unitLabel,
            String wing,
            UUID reportedByUserId,
            String reportedByName,
            String category,
            String title,
            String description,
            String priority) {
        db.update(
            SQL_INSERT_COMPLAINT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("tnum", ticketNumber)
                .addValue(PARAM_UID, unitId)
                .addValue("ulabel", unitLabel)
                .addValue("wing", wing)
                .addValue("rby", reportedByUserId)
                .addValue(PARAM_RNAME, reportedByName)
                .addValue("cat", category)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("desc", description)
                .addValue("prio", priority)
                .addValue("st", ComplaintStatus.OPEN.name())
                .addValue("assigneeRole", UserRole.FACILITY_MANAGER.name())
        );
        return findComplaintOrThrow(id, societyId);
    }

    public void assignComplaint(UUID complaintId, UUID societyId, String assignee) {
        int updated = db.update(
            SQL_ASSIGN_COMPLAINT,
            DbSupport.params()
                .addValue("a", assignee)
                .addValue("st", ComplaintStatus.IN_PROGRESS.name())
                .addValue(ApiConstants.KEY_ID, complaintId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.COMPLAINT_NOT_FOUND.name(), MSG_COMPLAINT_NOT_FOUND);
    }

    public void reopenComplaint(UUID complaintId, UUID societyId) {
        db.update(
            SQL_REOPEN_COMPLAINT,
            Map.of("st", ComplaintStatus.REOPENED.name(), ApiConstants.KEY_ID, complaintId, PARAM_SID, societyId)
        );
    }

    public void updateComplaintResolutionState(UUID complaintId, UUID societyId, ComplaintStatus status) {
        db.update(
            SQL_UPDATE_RESOLUTION_STATE,
            DbSupport.params()
                .addValue("st", status.name())
                .addValue("resolvedStatus", ComplaintStatus.RESOLVED.name())
                .addValue(ApiConstants.KEY_ID, complaintId)
                .addValue(PARAM_SID, societyId)
        );
    }

    public Map<String, Object> findComplaintOrThrow(UUID complaintId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_FIND_COMPLAINT_BY_ID,
            Map.of(ApiConstants.KEY_ID, complaintId, PARAM_SID, societyId),
            ErrorCode.COMPLAINT_NOT_FOUND.name(),
            MSG_COMPLAINT_NOT_FOUND
        );
    }

    public List<Map<String, Object>> findFaqs(UUID societyId) {
        return db.queryList(SQL_FIND_FAQS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> mapComplaint(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        String status = DbSupport.strOrDefault(row.get(ApiConstants.KEY_STATUS), ApiConstants.STATUS_OPEN).toUpperCase();
        String category = DbSupport.strOrDefault(row.get(ApiConstants.KEY_CATEGORY), "OTHER").toUpperCase();
        String priority = DbSupport.strOrDefault(row.get(COL_PRIORITY), "MEDIUM").toUpperCase();
        if ("GENERAL".equals(category)) {
            category = "OTHER";
        }
        String ticketNo = DbSupport.str(row.get(COL_TICKET_NUMBER));
        String unitLabel = DbSupport.str(row.get(COL_UNIT_LABEL));
        String reportedBy = DbSupport.str(row.get(COL_REPORTED_BY_NAME));
        String assignee = DbSupport.str(row.get(COL_ASSIGNEE_NAME));
        String createdAt = DbSupport.iso(row.get(COL_CREATED_AT));

        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(COL_TICKET_NUMBER, ticketNo);
        out.put("ticketNumber", ticketNo);
        out.put(ApiConstants.KEY_CATEGORY, category);
        out.put("subcategory", DbSupport.str(row.get("subcategory")));
        out.put("unit_number", unitLabel);
        out.put(ApiConstants.KEY_UNIT_LABEL, unitLabel);
        out.put("flatNumber", DbSupport.strOrDefault(unitLabel, ApiConstants.DEFAULT_UNIT_LABEL));
        out.put("wing", DbSupport.str(row.get("wing")));
        out.put(ApiConstants.KEY_TITLE, DbSupport.str(row.get(ApiConstants.KEY_TITLE)));
        out.put(ApiConstants.KEY_DESCRIPTION, DbSupport.str(row.get(ApiConstants.KEY_DESCRIPTION)));
        out.put("location", DbSupport.strOrDefault(unitLabel, "Common Area"));
        out.put("residentName", DbSupport.strOrDefault(reportedBy, "Resident"));
        out.put("reportedByName", reportedBy);
        out.put(COL_PRIORITY, priority);
        out.put(COL_SLA_STATUS, DbSupport.str(row.get(COL_SLA_STATUS)));
        out.put("slaText", DbSupport.strOrDefault(row.get(COL_SLA_STATUS), "24h SLA"));
        out.put(COL_ASSIGNEE_NAME, assignee);
        out.put("assignedTo", DbSupport.strOrDefault(assignee, "Facility Desk"));
        out.put("assignee_role", DbSupport.str(row.get("assignee_role")));
        out.put(ApiConstants.KEY_STATUS, status);
        out.put("is_vendor_linked", DbSupport.boolVal(row.get("is_vendor_linked"), false));
        out.put("vendor_name", DbSupport.str(row.get("vendor_name")));
        out.put("resolutionNote", DbSupport.str(row.get("resolution_note")));
        out.put(COL_CREATED_AT, createdAt);
        out.put(ApiConstants.KEY_CREATED_AT, createdAt);
        out.put("updatedAt", DbSupport.iso(row.get("updated_at")));
        return out;
    }

    public Map<String, Object> mapComplaintUpdate(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(ApiConstants.KEY_STATUS, DbSupport.strOrDefault(row.get("update_type"), ComplaintStatus.UPDATED.name()));
        out.put("note", DbSupport.strOrDefault(row.get(ApiConstants.KEY_MESSAGE), ""));
        out.put("timestamp", DbSupport.iso(row.get(COL_CREATED_AT)));
        return out;
    }
}
