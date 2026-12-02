package com.societyos.communications.infrastructure;

import com.societyos.communications.domain.CommunicationEnums.DocumentAccessAction;
import com.societyos.communications.domain.CommunicationEnums.DocumentVerificationFlag;
import com.societyos.communications.domain.CommunicationEnums.DocumentVerificationStatus;
import com.societyos.communications.domain.CommunicationEnums.DocumentVisibility;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC repository for Society Document Vault records, version history, access logs, and access requests.
 */
@Repository
public class DocumentVaultRepository {

    private static final String PARAM_SID = "sid";
    private static final String PARAM_UID = "uid";
    private static final String PARAM_DID = "did";
    private static final String PARAM_UNIT_ID = ApiConstants.KEY_UNIT_ID;
    private static final String PARAM_IS_ADMIN = "isAdmin";
    private static final String MSG_DOCUMENT_NOT_FOUND = "Document not found";

    private static final String SQL_DOCUMENT_SELECT = """
        SELECT d.*,
               u.unit_number,
               u.wing,
               COALESCE(op.full_name, ou.phone_e164) AS owner_name,
               COALESCE(up.full_name, uu.phone_e164) AS uploaded_by_name
        FROM document_record d
        LEFT JOIN unit u ON u.id = d.unit_id
        LEFT JOIN user_account ou ON ou.id = d.owner_user_id
        LEFT JOIN person op ON op.id = ou.person_id
        LEFT JOIN user_account uu ON uu.id = d.uploaded_by_user_id
        LEFT JOIN person up ON up.id = uu.person_id
        """;

    private static final String SQL_FIND_ACCESSIBLE_DOCUMENTS = SQL_DOCUMENT_SELECT + """
        WHERE d.society_id = :sid AND d.status != 'DELETED'
          AND (
            :isAdmin = TRUE
            OR d.visibility = :publicVis
            OR d.owner_user_id = :uid
            OR d.uploaded_by_user_id = :uid
            OR (CAST(:unitId AS uuid) IS NOT NULL AND d.unit_id = :unitId)
            OR (d.unit_id IS NOT NULL AND EXISTS (
                SELECT 1 FROM society_membership sm
                WHERE sm.society_id = :sid
                  AND sm.user_id = :uid
                  AND sm.unit_id = d.unit_id
                  AND sm.status = 'ACTIVE'
                  AND sm.role = 'RESIDENT_OWNER'
            ))
          )
        ORDER BY d.created_at DESC
        """;

    private static final String SQL_FIND_AUTHORIZED_DOCUMENT = SQL_DOCUMENT_SELECT + """
        WHERE d.id = :id AND d.society_id = :sid AND d.status != 'DELETED'
          AND (
            :isAdmin = TRUE
            OR d.visibility = :publicVis
            OR d.owner_user_id = :uid
            OR d.uploaded_by_user_id = :uid
            OR (CAST(:unitId AS uuid) IS NOT NULL AND d.unit_id = :unitId)
            OR (d.unit_id IS NOT NULL AND EXISTS (
                SELECT 1 FROM society_membership sm
                WHERE sm.society_id = :sid
                  AND sm.user_id = :uid
                  AND sm.unit_id = d.unit_id
                  AND sm.status = 'ACTIVE'
                  AND sm.role = 'RESIDENT_OWNER'
            ))
          )
        """;

    private static final String SQL_INSERT_DOCUMENT = """
        INSERT INTO document_record (
            id, society_id, unit_id, owner_user_id, uploaded_by_user_id, uploaded_on_behalf,
            title, category, file_name, mime_type, file_size_bytes, sha256_hash, storage_key,
            visibility, status, verification_status, verification_flag, verification_score,
            verification_summary, is_encrypted, encryption_version
        )
        VALUES (
            :id, :sid, :uid, :owner, :uploadedBy, :onBehalf,
            :title, :cat, :fname, :mime, :sz, :hash, :skey,
            :vis, 'PENDING_VERIFICATION', :vStatus, :vFlag, 0,
            'Queued for background verification checks', :encrypted, :encVer
        )
        """;

    private static final String SQL_INSERT_DOCUMENT_VERSION = """
        INSERT INTO document_version (id, document_id, version_number, file_name, sha256_hash, storage_key, uploaded_by, change_note)
        VALUES (:id, :did, 1, :fname, :hash, :skey, :by, 'Initial upload')
        """;

    private static final String SQL_FIND_DOCUMENT_BY_ID =
        SQL_DOCUMENT_SELECT + " WHERE d.id = :id";

    private static final String SQL_UPDATE_VERIFICATION = """
        UPDATE document_record
        SET verification_status = :vStatus,
            verification_flag = :vFlag,
            verification_score = :score,
            verification_summary = :summary,
            verification_checks = CAST(:checks AS jsonb),
            verification_checked_at = now(),
            status = :status,
            verified_at = CASE WHEN :vStatus = 'VERIFIED' THEN now() ELSE verified_at END,
            updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_SYNC_UNIT_DOCUMENT_STATUS = """
        UPDATE unit
        SET document_status = :docStatus,
            updated_at = now()
        WHERE id = :uid AND society_id = :sid
        """;

    private static final String SQL_FIND_FLAT_OWNERS = """
        SELECT DISTINCT user_id FROM society_membership
        WHERE society_id = :sid AND unit_id = :uid AND status = 'ACTIVE' AND role = 'RESIDENT_OWNER'
        """;

    private static final String SQL_FIND_SOCIETY_VERIFICATION_DOCS = SQL_DOCUMENT_SELECT + """
        WHERE d.society_id = :sid AND d.status != 'DELETED'
          AND (:vStatus IS NULL OR d.verification_status = :vStatus)
        ORDER BY d.created_at DESC
        """;

    private static final String SQL_RESOLVE_MEMBER_TARGET = """
        SELECT m.user_id, m.unit_id, m.role
        FROM society_membership m
        WHERE m.society_id = :sid
          AND (m.id = :targetId OR m.user_id = :targetId)
        ORDER BY m.created_at DESC
        LIMIT 1
        """;

    private static final String SQL_FIND_DOCUMENT_VERSIONS =
        "SELECT * FROM document_version WHERE document_id = :did ORDER BY version_number DESC";

    private static final String SQL_FIND_DOCUMENT_ACCESS_LOGS =
        "SELECT * FROM document_access_log WHERE document_id = :did AND society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_DELETE_DOCUMENT =
        "DELETE FROM document_record WHERE id = :id AND society_id = :sid AND (:isAdmin = TRUE OR owner_user_id = :uid)";

    private static final String SQL_INSERT_ACCESS_REQUEST =
        "INSERT INTO document_access_request (id, society_id, document_id, requester_user_id, requester_name, reason) VALUES (:id, :sid, :did, :ruid, :rn, :rsn)";

    private static final String SQL_INSERT_ACCESS_LOG =
        "INSERT INTO document_access_log (id, document_id, society_id, actor_user_id, actor_name, action) VALUES (:id, :did, :sid, :aid, :an, :action)";

    private final DbSupport db;

    public DocumentVaultRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findAccessibleDocuments(UUID societyId, boolean isAdmin, UUID userId, UUID unitId) {
        return db.queryList(
            SQL_FIND_ACCESSIBLE_DOCUMENTS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_ADMIN, isAdmin)
                .addValue("publicVis", DocumentVisibility.SOCIETY_PUBLIC.name())
                .addValue(PARAM_UID, userId)
                .addValue(PARAM_UNIT_ID, unitId)
        ).stream().map(this::enrichDocumentRow).toList();
    }

    public List<Map<String, Object>> findSocietyVerificationQueue(UUID societyId, String verificationStatus) {
        return db.queryList(
            SQL_FIND_SOCIETY_VERIFICATION_DOCS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue("vStatus", verificationStatus)
        ).stream().map(this::enrichDocumentRow).toList();
    }

    public Map<String, Object> requireAuthorizedDocument(UUID societyId, UUID documentId, boolean isAdmin, UUID userId, UUID unitId) {
        var row = db.queryOneOrThrow(
            SQL_FIND_AUTHORIZED_DOCUMENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, documentId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_IS_ADMIN, isAdmin)
                .addValue("publicVis", DocumentVisibility.SOCIETY_PUBLIC.name())
                .addValue(PARAM_UID, userId)
                .addValue(PARAM_UNIT_ID, unitId),
            ErrorCode.DOCUMENT_NOT_FOUND.name(),
            MSG_DOCUMENT_NOT_FOUND
        );
        return enrichDocumentRow(row);
    }

    public Map<String, Object> insertDocumentWithInitialVersion(
            UUID docId,
            UUID societyId,
            UUID unitId,
            UUID ownerUserId,
            UUID uploadedByUserId,
            boolean uploadedOnBehalf,
            String title,
            String category,
            String fileName,
            String mimeType,
            long sizeBytes,
            String sha256Hash,
            String storageKey,
            String visibility,
            boolean encrypted,
            String encryptionVersion) {
        db.update(
            SQL_INSERT_DOCUMENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, docId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("owner", ownerUserId)
                .addValue("uploadedBy", uploadedByUserId)
                .addValue("onBehalf", uploadedOnBehalf)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("cat", category)
                .addValue("fname", fileName)
                .addValue("mime", mimeType)
                .addValue("sz", sizeBytes)
                .addValue("hash", sha256Hash)
                .addValue("skey", storageKey)
                .addValue("vis", visibility)
                .addValue("vStatus", DocumentVerificationStatus.PENDING_VERIFICATION.name())
                .addValue("vFlag", DocumentVerificationFlag.BACKGROUND_CHECK_PENDING.name())
                .addValue("encrypted", encrypted)
                .addValue("encVer", encryptionVersion)
        );
        db.update(
            SQL_INSERT_DOCUMENT_VERSION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_DID, docId)
                .addValue("fname", fileName)
                .addValue("hash", sha256Hash)
                .addValue("skey", storageKey)
                .addValue("by", uploadedByUserId != null ? uploadedByUserId : ownerUserId)
        );
        var created = db.queryOneOrThrow(
            SQL_FIND_DOCUMENT_BY_ID,
            Map.of(ApiConstants.KEY_ID, docId),
            ErrorCode.DOCUMENT_NOT_FOUND.name(),
            MSG_DOCUMENT_NOT_FOUND
        );
        return enrichDocumentRow(created);
    }

    public void updateVerificationResult(
            UUID documentId,
            UUID societyId,
            String verificationStatus,
            String verificationFlag,
            int score,
            String summary,
            Map<String, Object> checks,
            String status) {
        db.update(
            SQL_UPDATE_VERIFICATION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, documentId)
                .addValue(PARAM_SID, societyId)
                .addValue("vStatus", verificationStatus)
                .addValue("vFlag", verificationFlag)
                .addValue("score", score)
                .addValue("summary", summary)
                .addValue("checks", db.toJsonb(checks))
                .addValue(ApiConstants.KEY_STATUS, status)
        );
    }

    public void syncUnitDocumentStatus(UUID unitId, UUID societyId, String docStatus) {
        db.update(
            SQL_SYNC_UNIT_DOCUMENT_STATUS,
            DbSupport.params()
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_SID, societyId)
                .addValue("docStatus", docStatus)
        );
    }

    public List<UUID> findFlatOwnerUserIds(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_FIND_FLAT_OWNERS,
            Map.of(PARAM_SID, societyId, PARAM_UID, unitId),
            UUID.class
        );
    }

    public Optional<Map<String, Object>> resolveMemberTarget(UUID societyId, UUID targetId) {
        return db.queryOptional(
            SQL_RESOLVE_MEMBER_TARGET,
            Map.of(PARAM_SID, societyId, "targetId", targetId)
        );
    }

    public Map<String, Object> enrichDocumentRow(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>(row);
        String wing = DbSupport.str(row.get("wing"));
        String unitNo = DbSupport.str(row.get("unit_number"));
        String unitLabel = unitNo != null ? (wing != null ? wing + "-" + unitNo : unitNo) : null;
        long bytes = DbSupport.longVal(row.get("file_size_bytes"), 0L);

        out.put("id", DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put("societyId", DbSupport.str(row.get("society_id")));
        out.put("unitId", DbSupport.str(row.get("unit_id")));
        out.put("flatNumber", unitLabel);
        out.put("unitLabel", unitLabel);
        out.put("ownerUserId", DbSupport.str(row.get("owner_user_id")));
        out.put("ownerName", DbSupport.strOrDefault(row.get("owner_name"), "Resident"));
        out.put("uploadedByUserId", DbSupport.str(row.get("uploaded_by_user_id")));
        out.put("uploadedBy", DbSupport.strOrDefault(row.get("uploaded_by_name"), DbSupport.strOrDefault(row.get("owner_name"), "Member")));
        out.put("uploadedOnBehalf", Boolean.TRUE.equals(row.get("uploaded_on_behalf")));
        out.put("fileName", DbSupport.str(row.get("file_name")));
        out.put("mimeType", DbSupport.str(row.get("mime_type")));
        out.put("fileType", DbSupport.strOrDefault(row.get("mime_type"), "application/pdf"));
        out.put("fileSizeBytes", bytes);
        out.put("fileSize", bytes >= 1024 ? Math.max(1, bytes / 1024) + " KB" : bytes + " B");
        out.put("sha256Hash", DbSupport.str(row.get("sha256_hash")));
        out.put("storageKey", DbSupport.str(row.get("storage_key")));
        out.put("visibility", DbSupport.strOrDefault(row.get("visibility"), DocumentVisibility.UNIT_PRIVATE.name()));
        out.put("verificationStatus", DbSupport.strOrDefault(row.get("verification_status"), DocumentVerificationStatus.PENDING_VERIFICATION.name()));
        out.put("verificationFlag", DbSupport.strOrDefault(row.get("verification_flag"), DocumentVerificationFlag.BACKGROUND_CHECK_PENDING.name()));
        out.put("verificationScore", DbSupport.intVal(row.get("verification_score"), 0));
        out.put("verificationSummary", DbSupport.strOrDefault(row.get("verification_summary"), ""));
        out.put("verificationCheckedAt", DbSupport.iso(row.get("verification_checked_at")));
        out.put("verificationChecks", db.parseJsonMap(row.get("verification_checks")));
        out.put("isEncrypted", Boolean.TRUE.equals(row.get("is_encrypted")));
        out.put("encryptionVersion", DbSupport.strOrDefault(row.get("encryption_version"), ""));
        out.put("uploadedDate", DbSupport.iso(row.get("created_at")));
        out.put("verifiedDate", DbSupport.iso(row.get("verification_checked_at")));
        return out;
    }

    public List<Map<String, Object>> findDocumentVersions(UUID documentId) {
        return db.queryList(SQL_FIND_DOCUMENT_VERSIONS, Map.of(PARAM_DID, documentId));
    }

    public List<Map<String, Object>> findDocumentAccessLogs(UUID documentId, UUID societyId) {
        return db.queryList(SQL_FIND_DOCUMENT_ACCESS_LOGS, Map.of(PARAM_DID, documentId, PARAM_SID, societyId));
    }

    public void deleteDocument(UUID documentId, UUID societyId, boolean isAdmin, UUID userId) {
        int deleted = db.update(
            SQL_DELETE_DOCUMENT,
            Map.of(ApiConstants.KEY_ID, documentId, PARAM_SID, societyId, PARAM_IS_ADMIN, isAdmin, PARAM_UID, userId)
        );
        DbSupport.requireUpdated(deleted, ErrorCode.DOCUMENT_NOT_FOUND.name(), MSG_DOCUMENT_NOT_FOUND);
    }

    public UUID insertDocumentAccessRequest(UUID societyId, UUID documentId, UUID requesterUserId, String requesterName, String reason) {
        UUID reqId = UUID.randomUUID();
        db.update(
            SQL_INSERT_ACCESS_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, reqId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_DID, documentId)
                .addValue("ruid", requesterUserId)
                .addValue("rn", requesterName)
                .addValue("rsn", reason)
        );
        return reqId;
    }

    public void insertDocumentAccessLog(UUID documentId, UUID societyId, UUID actorUserId, String actorName) {
        db.update(
            SQL_INSERT_ACCESS_LOG,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_DID, documentId)
                .addValue(PARAM_SID, societyId)
                .addValue("aid", actorUserId)
                .addValue("an", actorName)
                .addValue("action", DocumentAccessAction.VIEW.name())
        );
    }
}
