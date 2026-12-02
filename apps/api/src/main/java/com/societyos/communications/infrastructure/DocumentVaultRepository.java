package com.societyos.communications.infrastructure;

import com.societyos.communications.domain.CommunicationEnums.DocumentAccessAction;
import com.societyos.communications.domain.CommunicationEnums.DocumentVisibility;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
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

    private static final String SQL_FIND_ACCESSIBLE_DOCUMENTS = """
        SELECT * FROM document_record
        WHERE society_id = :sid AND status != 'DELETED'
          AND (
            :isAdmin = TRUE
            OR visibility = :publicVis
            OR owner_user_id = :uid
            OR (CAST(:unitId AS uuid) IS NOT NULL AND unit_id = :unitId)
          )
        ORDER BY created_at DESC
        """;

    private static final String SQL_FIND_AUTHORIZED_DOCUMENT = """
        SELECT * FROM document_record
        WHERE id = :id AND society_id = :sid AND status != 'DELETED'
          AND (
            :isAdmin = TRUE
            OR visibility = :publicVis
            OR owner_user_id = :uid
            OR (CAST(:unitId AS uuid) IS NOT NULL AND unit_id = :unitId)
          )
        """;

    private static final String SQL_INSERT_DOCUMENT = """
        INSERT INTO document_record (
            id, society_id, unit_id, owner_user_id, title, category,
            file_name, mime_type, file_size_bytes, sha256_hash, storage_key, visibility
        )
        VALUES (:id, :sid, :uid, :owner, :title, :cat, :fname, :mime, :sz, :hash, :skey, :vis)
        """;

    private static final String SQL_INSERT_DOCUMENT_VERSION = """
        INSERT INTO document_version (id, document_id, version_number, file_name, sha256_hash, storage_key, uploaded_by, change_note)
        VALUES (:id, :did, 1, :fname, :hash, :skey, :by, 'Initial upload')
        """;

    private static final String SQL_FIND_DOCUMENT_BY_ID =
        "SELECT * FROM document_record WHERE id = :id";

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
        );
    }

    public Map<String, Object> requireAuthorizedDocument(UUID societyId, UUID documentId, boolean isAdmin, UUID userId, UUID unitId) {
        return db.queryOneOrThrow(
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
    }

    public Map<String, Object> insertDocumentWithInitialVersion(
            UUID docId,
            UUID societyId,
            UUID unitId,
            UUID ownerUserId,
            String title,
            String category,
            String fileName,
            String mimeType,
            long sizeBytes,
            String sha256Hash,
            String storageKey,
            String visibility) {
        db.update(
            SQL_INSERT_DOCUMENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, docId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("owner", ownerUserId)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("cat", category)
                .addValue("fname", fileName)
                .addValue("mime", mimeType)
                .addValue("sz", sizeBytes)
                .addValue("hash", sha256Hash)
                .addValue("skey", storageKey)
                .addValue("vis", visibility)
        );
        db.update(
            SQL_INSERT_DOCUMENT_VERSION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_DID, docId)
                .addValue("fname", fileName)
                .addValue("hash", sha256Hash)
                .addValue("skey", storageKey)
                .addValue("by", ownerUserId)
        );
        return db.queryOneOrThrow(
            SQL_FIND_DOCUMENT_BY_ID,
            Map.of(ApiConstants.KEY_ID, docId),
            ErrorCode.DOCUMENT_NOT_FOUND.name(),
            MSG_DOCUMENT_NOT_FOUND
        );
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
