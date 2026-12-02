package com.societyos.communications.infrastructure;

import com.societyos.accounting.domain.AccountingEnums.BillStatus;
import com.societyos.communications.domain.CommunicationEnums.MoveRequestType;
import com.societyos.communications.domain.CommunicationEnums.NocStatus;
import com.societyos.communications.domain.CommunicationEnums.VerificationEntityType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC repository for NOC certificates, verification tokens, and Move-In / Move-Out lifecycle requests.
 */
@Repository
public class NocAndMoveRepository {

    private static final String PARAM_SID = "sid";
    private static final String PARAM_UID = "uid";
    private static final String PARAM_ULABEL = "ulabel";
    private static final String PARAM_RNAME = "rname";
    private static final String PARAM_IS_ADMIN = "isAdmin";
    private static final String KEY_PURPOSE = "purpose";
    private static final String COL_UNIT_LABEL = ApiConstants.COL_UNIT_LABEL;
    private static final String COL_NOC_TYPE = "noc_type";
    private static final String MSG_NOC_NOT_FOUND = "NOC request not found";

    private static final String SQL_FIND_NOCS =
        "SELECT * FROM noc_request WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC";

    private static final String SQL_FIND_UNIT_DUES =
        "SELECT unit_number, outstanding_amount FROM unit WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_NOC = """
        INSERT INTO noc_request (
            id, society_id, unit_id, unit_label, requester_user_id, requester_name,
            noc_type, purpose, recipient_name, status, dues_clear, outstanding_dues
        )
        VALUES (:id, :sid, :uid, :ulabel, :rby, :rname, :ntype, :purpose, :recip, :status, :clear, :dues)
        """;

    private static final String SQL_FIND_NOC_BY_ID =
        "SELECT * FROM noc_request WHERE id = :id";

    private static final String SQL_LOCK_NOC_BY_ID =
        "SELECT * FROM noc_request WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_SUM_UNPAID_BILLS =
        "SELECT COALESCE(SUM(balance_amount), 0) FROM bill WHERE unit_id = :uid AND status IN (:dueStatuses)";

    private static final String SQL_RECORD_NOC_BLOCKED =
        "UPDATE noc_request SET status = :st, dues_clear = FALSE, outstanding_dues = :dues, updated_at = now() WHERE id = :id";

    private static final String SQL_ISSUE_NOC = """
        UPDATE noc_request
        SET status = :st, dues_clear = TRUE, outstanding_dues = 0, verification_code = :vcode,
            approved_by = :by, approved_at = now(), issued_at = now(), updated_at = now()
        WHERE id = :id
        """;

    private static final String SQL_INSERT_VERIFICATION_TOKEN = """
        INSERT INTO document_verification_token (id, society_id, entity_type, entity_id, token_hash, public_code, title, issued_to, unit_label, metadata)
        VALUES (:id, :sid, :etype, :eid, :thash, :pcode, :title, :issuedTo, :ulabel, :meta)
        """;

    private static final String SQL_REJECT_NOC =
        "UPDATE noc_request SET status = :st, rejection_reason = :reason, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_VERIFICATION_TOKEN = """
        SELECT d.*, s.name AS society_name, s.city AS society_city
        FROM document_verification_token d
        JOIN society s ON s.id = d.society_id
        WHERE d.token_hash = :hash OR d.public_code = :raw
        """;

    private static final String SQL_FIND_MOVE_REQUESTS = """
        SELECT * FROM move_lifecycle_request
        WHERE society_id = :sid AND request_type = :rtype
          AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)
        ORDER BY created_at DESC
        """;

    private static final String SQL_INSERT_MOVE_REQUEST = """
        INSERT INTO move_lifecycle_request (
            id, society_id, unit_id, unit_label, resident_user_id, resident_name,
            request_type, scheduled_date, time_slot, mover_company, vehicle_number, notes
        )
        VALUES (:id, :sid, :uid, :ulabel, :ruid, :rname, :rtype, :sdate, :slot, :mover, :veh, :notes)
        """;

    private static final String SQL_FIND_MOVE_REQUEST_BY_ID =
        "SELECT * FROM move_lifecycle_request WHERE id = :id";

    private static final String SQL_FIND_NOC_SCOPED =
        "SELECT * FROM noc_request WHERE id = :id AND society_id = :sid AND (:isAdmin = TRUE OR unit_id = :uid)";

    private static final String SQL_FIND_MOVE_SCOPED =
        "SELECT * FROM move_lifecycle_request WHERE id = :id AND society_id = :sid AND (:isAdmin = TRUE OR unit_id = :uid)";

    private static final String SQL_UPDATE_MOVE_STATUS =
        "UPDATE move_lifecycle_request SET status = :st WHERE id = :id AND society_id = :sid AND (:isAdmin = TRUE OR unit_id = :uid)";

    private final DbSupport db;

    public NocAndMoveRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findNocs(UUID societyId, UUID unitFilter) {
        return db.queryList(
            SQL_FIND_NOCS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitFilter)
        );
    }

    public Map<String, Object> findUnitDuesSnapshot(UUID unitId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_FIND_UNIT_DUES,
            Map.of(ApiConstants.KEY_ID, unitId, PARAM_SID, societyId),
            ErrorCode.UNIT_NOT_FOUND.name(),
            "Unit not found"
        );
    }

    public Map<String, Object> insertNocRequest(
            UUID id,
            UUID societyId,
            UUID unitId,
            String unitLabel,
            UUID requesterUserId,
            String requesterName,
            String nocType,
            String purpose,
            String recipientName,
            NocStatus status,
            boolean duesClear,
            BigDecimal dues) {
        db.update(
            SQL_INSERT_NOC,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("rby", requesterUserId)
                .addValue(PARAM_RNAME, requesterName)
                .addValue("ntype", nocType)
                .addValue(KEY_PURPOSE, purpose)
                .addValue("recip", recipientName)
                .addValue(ApiConstants.KEY_STATUS, status.name())
                .addValue("clear", duesClear)
                .addValue("dues", dues)
        );
        return db.queryOneOrThrow(
            SQL_FIND_NOC_BY_ID,
            Map.of(ApiConstants.KEY_ID, id),
            ErrorCode.NOC_NOT_FOUND.name(),
            MSG_NOC_NOT_FOUND
        );
    }

    public Map<String, Object> lockNocOrThrow(UUID nocId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_LOCK_NOC_BY_ID,
            Map.of(ApiConstants.KEY_ID, nocId, PARAM_SID, societyId),
            ErrorCode.NOC_NOT_FOUND.name(),
            MSG_NOC_NOT_FOUND
        );
    }

    public BigDecimal sumUnpaidBillsForUnit(UUID unitId) {
        BigDecimal total = db.queryObject(
            SQL_SUM_UNPAID_BILLS,
            Map.of(
                PARAM_UID, unitId,
                "dueStatuses", List.of(BillStatus.UNPAID.name(), BillStatus.PARTIALLY_PAID.name(), BillStatus.OVERDUE.name())
            ),
            BigDecimal.class
        );
        return total != null ? total : BigDecimal.ZERO;
    }

    public void updateNocBlockedByDues(UUID nocId, BigDecimal unpaid) {
        db.update(
            SQL_RECORD_NOC_BLOCKED,
            Map.of("st", NocStatus.BLOCKED_BY_DUES.name(), "dues", unpaid, ApiConstants.KEY_ID, nocId)
        );
    }

    public Map<String, Object> issueNocAndToken(
            UUID nocId,
            UUID societyId,
            UUID approvedBy,
            String verifyCode,
            String verifyCodeHash,
            Map<String, Object> nocRow) {
        db.update(
            SQL_ISSUE_NOC,
            DbSupport.params()
                .addValue("st", NocStatus.ISSUED.name())
                .addValue("vcode", verifyCode)
                .addValue("by", approvedBy)
                .addValue(ApiConstants.KEY_ID, nocId)
        );
        db.update(
            SQL_INSERT_VERIFICATION_TOKEN,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("etype", VerificationEntityType.NOC.name())
                .addValue("eid", nocId)
                .addValue("thash", verifyCodeHash)
                .addValue("pcode", verifyCode)
                .addValue(ApiConstants.KEY_TITLE, "Official Society NOC (" + nocRow.get(COL_NOC_TYPE) + ")")
                .addValue("issuedTo", DbSupport.str(nocRow.get("requester_name")))
                .addValue(PARAM_ULABEL, DbSupport.str(nocRow.get(COL_UNIT_LABEL)))
                .addValue("meta", db.toJsonb(Map.of(
                    "nocType", DbSupport.strOrDefault(nocRow.get(COL_NOC_TYPE), ""),
                    KEY_PURPOSE, DbSupport.strOrDefault(nocRow.get(KEY_PURPOSE), "")
                )))
        );
        return db.queryOneOrThrow(
            SQL_FIND_NOC_BY_ID,
            Map.of(ApiConstants.KEY_ID, nocId),
            ErrorCode.NOC_NOT_FOUND.name(),
            MSG_NOC_NOT_FOUND
        );
    }

    public void rejectNoc(UUID nocId, UUID societyId, String reason) {
        int updated = db.update(
            SQL_REJECT_NOC,
            DbSupport.params()
                .addValue("st", NocStatus.REJECTED.name())
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue(ApiConstants.KEY_ID, nocId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.NOC_NOT_FOUND.name(), MSG_NOC_NOT_FOUND);
    }

    public Map<String, Object> findVerificationTokenOrThrow(String tokenHash, String normalizedCode) {
        return db.queryOneOrThrow(
            SQL_FIND_VERIFICATION_TOKEN,
            Map.of("hash", tokenHash, "raw", normalizedCode),
            ErrorCode.VERIFICATION_TOKEN_NOT_FOUND.name(),
            "Document certificate token not found"
        );
    }

    public List<Map<String, Object>> findMoveRequests(UUID societyId, MoveRequestType type, UUID unitFilter) {
        return db.queryList(
            SQL_FIND_MOVE_REQUESTS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue("rtype", type.name())
                .addValue(PARAM_UID, unitFilter)
        );
    }

    public Map<String, Object> insertMoveRequest(
            UUID id,
            UUID societyId,
            UUID unitId,
            String unitLabel,
            UUID residentUserId,
            String residentName,
            MoveRequestType requestType,
            LocalDate scheduledDate,
            String timeSlot,
            String moverCompany,
            String vehicleNumber,
            String notes) {
        db.update(
            SQL_INSERT_MOVE_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("ruid", residentUserId)
                .addValue(PARAM_RNAME, residentName)
                .addValue("rtype", requestType.name())
                .addValue("sdate", Date.valueOf(scheduledDate))
                .addValue("slot", timeSlot)
                .addValue("mover", moverCompany)
                .addValue("veh", vehicleNumber)
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
        return db.queryOneOrThrow(
            SQL_FIND_MOVE_REQUEST_BY_ID,
            Map.of(ApiConstants.KEY_ID, id),
            ErrorCode.MOVE_REQUEST_NOT_FOUND.name(),
            "Move request not found"
        );
    }

    public List<Map<String, Object>> findMoveOrNocDetailRows(UUID requestId, UUID societyId, boolean isAdmin, UUID unitId, boolean nocLookup) {
        String sql = nocLookup ? SQL_FIND_NOC_SCOPED : SQL_FIND_MOVE_SCOPED;
        return db.queryList(
            sql,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, requestId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_ADMIN, isAdmin)
                .addValue(PARAM_UID, unitId)
        );
    }

    public void updateMoveRequestStatus(UUID requestId, UUID societyId, boolean isAdmin, UUID unitId, String nextStatus) {
        int updated = db.update(
            SQL_UPDATE_MOVE_STATUS,
            DbSupport.params()
                .addValue("st", nextStatus)
                .addValue(ApiConstants.KEY_ID, requestId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_ADMIN, isAdmin)
                .addValue(PARAM_UID, unitId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.MOVE_REQUEST_NOT_FOUND.name(), "Move lifecycle request not found");
    }
}
