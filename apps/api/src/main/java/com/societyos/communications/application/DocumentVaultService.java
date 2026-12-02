package com.societyos.communications.application;

import com.societyos.communications.domain.CommunicationEnums.DocumentVisibility;
import com.societyos.communications.infrastructure.DocumentVaultRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import com.societyos.shared.storage.ObjectStorageService;
import com.societyos.shared.storage.ObjectStorageService.DecodedUpload;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for the Multi-Layer Encrypted Document Vault, admin-on-behalf uploads,
 * background verification orchestration, versions, access logs, and access requests.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class DocumentVaultService {

    private static final String PARAM_DOCUMENT_ID = "documentId";

    private final DocumentVaultRepository repository;
    private final ObjectStorageService storageService;
    private final DocumentVerificationService verificationService;

    public DocumentVaultService(
            DocumentVaultRepository repository,
            ObjectStorageService storageService,
            DocumentVerificationService verificationService) {
        this.repository = repository;
        this.storageService = storageService;
        this.verificationService = verificationService;
    }

    public List<Map<String, Object>> listDocuments() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        return repository.findAccessibleDocuments(
            sid, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId()
        );
    }

    public List<Map<String, Object>> listVerificationQueue(String verificationStatusFilter) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        String filter = verificationStatusFilter != null && !verificationStatusFilter.isBlank()
            ? verificationStatusFilter.trim().toUpperCase(Locale.ROOT)
            : null;
        return repository.findSocietyVerificationQueue(sid, filter);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> uploadDocument(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);

        UUID targetOwnerUserId = actor.userId();
        UUID targetUnitId = actor.unitId();
        boolean onBehalf = false;

        if (actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES)) {
            String targetRef = DbSupport.strOrDefault(
                payload.get("onBehalfOfUserId"),
                DbSupport.strOrDefault(payload.get("memberId"), DbSupport.str(payload.get("ownerUserId")))
            );
            UUID parsedTarget = DbSupport.tryParseUuid(targetRef);
            if (parsedTarget != null) {
                var member = repository.resolveMemberTarget(sid, parsedTarget)
                    .orElseThrow(() -> SocietyOsException.notFound("Target society member not found in active society"));
                targetOwnerUserId = (UUID) member.get("user_id");
                if (member.get("unit_id") != null) {
                    targetUnitId = (UUID) member.get("unit_id");
                }
                onBehalf = !targetOwnerUserId.equals(actor.userId());
            }
            UUID explicitUnit = DbSupport.tryParseUuid(DbSupport.str(payload.get(ApiConstants.KEY_UNIT_ID)));
            if (explicitUnit != null) {
                targetUnitId = explicitUnit;
            }
        }

        return createAndTriggerVerification(
            sid, actor.userId(), targetOwnerUserId, targetUnitId, onBehalf, payload
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> uploadDocumentOnBehalfOfMember(String residentOrUserId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID targetUuid = DbSupport.requireUuid(residentOrUserId, "residentId");
        var member = repository.resolveMemberTarget(sid, targetUuid)
            .orElseThrow(() -> SocietyOsException.notFound("Society member not found"));
        UUID ownerUserId = (UUID) member.get("user_id");
        UUID unitId = (UUID) member.get("unit_id");
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID explicitUnit = DbSupport.tryParseUuid(DbSupport.str(payload.get(ApiConstants.KEY_UNIT_ID)));
        if (explicitUnit != null) {
            unitId = explicitUnit;
        }
        return createAndTriggerVerification(sid, actor.userId(), ownerUserId, unitId, true, payload);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> verifyDocumentNow(String documentId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID docId = DbSupport.requireUuid(documentId, PARAM_DOCUMENT_ID);
        Map<String, Object> doc = repository.requireAuthorizedDocument(
            sid, docId, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId()
        );
        UUID unitId = DbSupport.tryParseUuid(DbSupport.str(doc.get("unitId")));
        UUID ownerId = DbSupport.tryParseUuid(DbSupport.str(doc.get("ownerUserId")));
        return verificationService.verifyDocumentSynchronously(
            sid,
            docId,
            unitId,
            ownerId,
            DbSupport.strOrDefault(doc.get(ApiConstants.KEY_TITLE), "Document"),
            DbSupport.strOrDefault(doc.get("fileName"), "document.bin"),
            DbSupport.strOrDefault(doc.get("mimeType"), "application/octet-stream"),
            DbSupport.str(doc.get("storageKey")),
            null
        );
    }

    public DecryptedDownload downloadDecryptedDocument(String documentId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID docId = DbSupport.requireUuid(documentId, PARAM_DOCUMENT_ID);
        Map<String, Object> doc = repository.requireAuthorizedDocument(
            sid, docId, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId()
        );
        byte[] plaintext = storageService.loadDecryptedBytes(sid, DbSupport.str(doc.get("storageKey")));
        org.springframework.http.MediaType mediaType = DbSupport.nonNull(
            org.springframework.http.MediaType.parseMediaType(DbSupport.strOrDefault(doc.get("mimeType"), "application/octet-stream"))
        );
        return new DecryptedDownload(
            DbSupport.strOrDefault(doc.get("fileName"), "document.bin"),
            mediaType,
            plaintext
        );
    }

    private Map<String, Object> createAndTriggerVerification(
            UUID sid,
            UUID uploadedByUserId,
            UUID ownerUserId,
            UUID unitId,
            boolean onBehalf,
            Map<String, Object> payload) {
        String fileName = DbSupport.strOrDefault(payload.get("fileName"), "document.pdf");
        String title = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), fileName);
        String mimeType = DbSupport.strOrDefault(payload.get("mimeType"), "application/pdf");
        DocumentVisibility visibility = DbSupport.enumOrDefault(
            payload.get("visibility"), DocumentVisibility.class, DocumentVisibility.UNIT_PRIVATE
        );
        String rawContent = DbSupport.strOrDefault(payload.get("contentBase64"), DbSupport.str(payload.get("fileBase64")));
        DecodedUpload stored = storageService.inspectAndStoreEncrypted(sid, fileName, rawContent);

        UUID docId = UUID.randomUUID();
        Map<String, Object> created = repository.insertDocumentWithInitialVersion(
            docId,
            sid,
            unitId,
            ownerUserId,
            uploadedByUserId,
            onBehalf,
            title,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "PERSONAL"),
            fileName,
            mimeType,
            stored.sizeBytes(),
            stored.sha256Hash(),
            stored.storageKey(),
            visibility.name(),
            stored.encrypted(),
            stored.encryptionAlgorithm()
        );

        byte[] snapshot = stored.plaintextBytes();
        boolean runSync = DbSupport.boolVal(payload.get("verifySynchronously"), false);
        if (runSync) {
            Map<String, Object> verified = verificationService.verifyDocumentSynchronously(
                sid, docId, unitId, ownerUserId, title, fileName, mimeType, stored.storageKey(), snapshot
            );
            Map<String, Object> refreshed = new LinkedHashMap<>(created);
            refreshed.putAll(verified);
            return refreshed;
        }

        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    verificationService.verifyDocumentAsync(
                        sid, docId, unitId, ownerUserId, title, fileName, mimeType, stored.storageKey(), snapshot
                    );
                }
            });
        } else {
            verificationService.verifyDocumentAsync(
                sid, docId, unitId, ownerUserId, title, fileName, mimeType, stored.storageKey(), snapshot
            );
        }

        return created;
    }

    public Map<String, Object> getDocumentDetailOrDownload(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID docId = DbSupport.requireUuid(id, PARAM_DOCUMENT_ID);
        Map<String, Object> doc = repository.requireAuthorizedDocument(
            sid, docId, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId()
        );
        Map<String, Object> out = new LinkedHashMap<>(doc);
        out.put("downloadUrl", "/api/v1/documents/" + id + "/download");
        return out;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> deleteDocument(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID docId = DbSupport.requireUuid(id, PARAM_DOCUMENT_ID);
        repository.deleteDocument(docId, sid, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId());
        return Map.of("deleted", true, ApiConstants.KEY_ID, id);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> logOrRequestDocAccess(String id, Map<String, Object> body, boolean isRequest) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID did = DbSupport.requireUuid(id, PARAM_DOCUMENT_ID);
        if (isRequest) {
            UUID rid = repository.insertDocumentAccessRequest(
                sid, did, actor.userId(), actor.fullName(),
                body != null ? DbSupport.str(body.get(ApiConstants.KEY_REASON)) : "Verification"
            );
            return Map.of(ApiConstants.KEY_ID, rid.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_PENDING);
        }
        repository.insertDocumentAccessLog(did, sid, actor.userId(), actor.fullName());
        return Map.of("logged", true);
    }

    public List<Map<String, Object>> getDocumentVersions(String documentId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID docId = DbSupport.requireUuid(documentId, PARAM_DOCUMENT_ID);
        repository.requireAuthorizedDocument(sid, docId, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId());
        return repository.findDocumentVersions(docId);
    }

    public List<Map<String, Object>> getDocumentAccessLogs(String documentId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID docId = DbSupport.requireUuid(documentId, PARAM_DOCUMENT_ID);
        repository.requireAuthorizedDocument(sid, docId, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId());
        return repository.findDocumentAccessLogs(docId, sid);
    }

    public record DecryptedDownload(String fileName, org.springframework.http.MediaType mediaType, byte[] bytes) {}
}
