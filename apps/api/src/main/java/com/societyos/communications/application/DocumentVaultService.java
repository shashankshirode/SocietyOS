package com.societyos.communications.application;

import com.societyos.communications.domain.CommunicationEnums.DocumentVisibility;
import com.societyos.communications.infrastructure.DocumentVaultRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import com.societyos.shared.storage.ObjectStorageService;
import com.societyos.shared.storage.ObjectStorageService.StoredObject;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for the SHA-256 Document Vault, versions, access logs, and access requests.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class DocumentVaultService {

    private static final String PARAM_DOCUMENT_ID = "documentId";

    private final DocumentVaultRepository repository;
    private final ObjectStorageService storageService;

    public DocumentVaultService(DocumentVaultRepository repository, ObjectStorageService storageService) {
        this.repository = repository;
        this.storageService = storageService;
    }

    public List<Map<String, Object>> listDocuments() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        return repository.findAccessibleDocuments(
            sid, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> uploadDocument(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String fileName = DbSupport.strOrDefault(payload.get("fileName"), "document.pdf");
        DocumentVisibility visibility = DbSupport.enumOrDefault(
            payload.get("visibility"), DocumentVisibility.class, DocumentVisibility.UNIT_PRIVATE
        );
        StoredObject stored = storageService.storeBase64OrText(sid, fileName, DbSupport.str(payload.get("contentBase64")));
        return repository.insertDocumentWithInitialVersion(
            UUID.randomUUID(),
            sid,
            actor.unitId(),
            actor.userId(),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), fileName),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "PERSONAL"),
            fileName,
            DbSupport.strOrDefault(payload.get("mimeType"), "application/pdf"),
            stored.sizeBytes(),
            stored.sha256Hash(),
            stored.storageKey(),
            visibility.name()
        );
    }

    public Map<String, Object> getDocumentDetailOrDownload(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID docId = DbSupport.requireUuid(id, PARAM_DOCUMENT_ID);
        Map<String, Object> doc = repository.requireAuthorizedDocument(
            sid, docId, actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES), actor.userId(), actor.unitId()
        );
        Map<String, Object> out = new LinkedHashMap<>(doc);
        out.put("downloadUrl", "/api/v1/public/verify/" + id);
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
}
