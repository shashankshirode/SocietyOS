package com.societyos.communications.application;

import com.societyos.communications.domain.CommunicationEnums.MoveRequestStatus;
import com.societyos.communications.domain.CommunicationEnums.MoveRequestType;
import com.societyos.communications.domain.CommunicationEnums.NocStatus;
import com.societyos.communications.domain.CommunicationEnums.NocType;
import com.societyos.communications.infrastructure.NocAndMoveRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Dues-Gated NOC Certificates, Public Certificate Verification,
 * and Move-In / Move-Out Lifecycle Workflows.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class NocAndMoveService {

    private static final String PARAM_REQUEST_ID = "requestId";

    private final NocAndMoveRepository repository;
    private final NocDuesFailureRecorder duesFailureRecorder;
    private final DocumentVaultService documentVaultService;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;

    public NocAndMoveService(
            NocAndMoveRepository repository,
            NocDuesFailureRecorder duesFailureRecorder,
            DocumentVaultService documentVaultService,
            TenantScopeSupport tenantScope,
            AuditService auditService) {
        this.repository = repository;
        this.duesFailureRecorder = duesFailureRecorder;
        this.documentVaultService = documentVaultService;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
    }

    public List<Map<String, Object>> listNocs() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean isFinance = actor.hasAnyRole(ApiConstants.FINANCE_ROLES);
        return repository.findNocs(sid, isFinance ? null : actor.unitId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> createNoc(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID unitId = payload.get(ApiConstants.KEY_UNIT_ID) != null && actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES)
            ? tenantScope.resolveUnitIdNullable(sid, DbSupport.str(payload.get(ApiConstants.KEY_UNIT_ID)))
            : actor.unitId();
        if (unitId == null) {
            throw SocietyOsException.of(ErrorCode.UNIT_REQUIRED, "Unit is required for NOC");
        }
        Map<String, Object> unit = repository.findUnitDuesSnapshot(unitId, sid);
        BigDecimal dues = DbSupport.dec(unit.get("outstanding_amount"));
        boolean duesClear = dues.compareTo(BigDecimal.ZERO) <= 0;
        NocType nocType = DbSupport.enumOrDefault(payload.get("nocType"), NocType.class, NocType.PASSPORT_AND_ADDRESS);
        Map<String, Object> created = repository.insertNocRequest(
            UUID.randomUUID(),
            sid,
            unitId,
            DbSupport.str(unit.get("unit_number")),
            actor.userId(),
            actor.fullName(),
            nocType.name(),
            DbSupport.strOrDefault(payload.get("purpose"), "Verification / Residence NOC"),
            DbSupport.str(payload.get("recipientName")),
            duesClear ? NocStatus.PENDING : NocStatus.BLOCKED_BY_DUES,
            duesClear,
            dues
        );
        if (payload.get("fileName") != null || payload.get("contentBase64") != null || payload.get("fileBase64") != null) {
            Map<String, Object> docPayload = new LinkedHashMap<>(payload);
            docPayload.putIfAbsent(ApiConstants.KEY_UNIT_ID, unitId.toString());
            docPayload.putIfAbsent(ApiConstants.KEY_CATEGORY, "SOCIETY_NOC");
            Map<String, Object> out = new LinkedHashMap<>(created);
            out.put("attachedDocument", documentVaultService.uploadDocument(docPayload));
            return out;
        }
        return created;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> approveNoc(String requestId) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(requestId, PARAM_REQUEST_ID);
        Map<String, Object> noc = repository.lockNocOrThrow(id, sid);
        UUID unitId = (UUID) noc.get(ApiConstants.COL_UNIT_ID);
        BigDecimal unpaid = repository.sumUnpaidBillsForUnit(unitId);
        if (unpaid.compareTo(BigDecimal.ZERO) > 0) {
            duesFailureRecorder.recordBlockedByDues(id, unpaid);
            throw SocietyOsException.of(
                ErrorCode.DUES_CLEARANCE_REQUIRED,
                "Cannot issue NOC: Unit " + noc.get(ApiConstants.COL_UNIT_LABEL) + " has unpaid maintenance dues of INR " + unpaid
            );
        }
        String verifyCode = CodeGenerator.nextReference(CodeGenerator.CodePrefix.NOC);
        Map<String, Object> updated = repository.issueNocAndToken(
            id, sid, actor.userId(), verifyCode, DbSupport.sha256Hex(verifyCode), noc
        );
        auditService.record(
            sid, AuditAction.NOC_ISSUED, AuditResourceType.NOC_REQUEST, id.toString(),
            "Issued verifiable NOC " + verifyCode, Map.of("verificationCode", verifyCode)
        );
        return updated;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> rejectNoc(String requestId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(requestId, PARAM_REQUEST_ID);
        String reason = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_REASON), "Rejected by management");
        repository.rejectNoc(id, sid, reason);
        return Map.of(ApiConstants.KEY_STATUS, ApiConstants.STATUS_REJECTED);
    }

    public Map<String, Object> publicVerifyDocument(String token) {
        String normalized = token.trim().toUpperCase();
        String hash = DbSupport.sha256Hex(normalized);
        Map<String, Object> record = repository.findVerificationTokenOrThrow(hash, normalized);
        boolean revoked = DbSupport.boolVal(record.get("revoked"), false);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("valid", !revoked);
        out.put("revoked", revoked);
        out.put("publicCode", DbSupport.str(record.get("public_code")));
        out.put("entityType", DbSupport.str(record.get("entity_type")));
        out.put(ApiConstants.KEY_TITLE, DbSupport.str(record.get(ApiConstants.KEY_TITLE)));
        out.put("issuedTo", DbSupport.str(record.get("issued_to")));
        out.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.str(record.get(ApiConstants.COL_UNIT_LABEL)));
        out.put("societyName", DbSupport.str(record.get("society_name")));
        out.put("societyCity", DbSupport.str(record.get("society_city")));
        out.put("issuedAt", DbSupport.iso(record.get(ApiConstants.COL_CREATED_AT)));
        return out;
    }

    public List<Map<String, Object>> listMoveRequests(MoveRequestType type) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean isAdmin = actor.hasAnyRole(
            ApiConstants.ROLE_SOCIETY_ADMIN,
            ApiConstants.ROLE_FACILITY_MANAGER,
            ApiConstants.ROLE_SECURITY_GUARD,
            ApiConstants.ROLE_SECRETARY,
            ApiConstants.ROLE_SUPER_ADMIN
        );
        return repository.findMoveRequests(sid, type, isAdmin ? null : actor.unitId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createMoveRequest(MoveRequestType type, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID unitId = tenantScope.requireActorUnitId(actor);
        LocalDate scheduledDate = DbSupport.parseLocalDateOrDefault(payload.get("scheduledDate"), LocalDate.now().plusDays(2));
        Map<String, Object> created = repository.insertMoveRequest(
            UUID.randomUUID(),
            sid,
            unitId,
            actor.unitLabel() != null ? actor.unitLabel() : ApiConstants.DEFAULT_UNIT_LABEL,
            actor.userId(),
            actor.fullName(),
            type,
            scheduledDate,
            DbSupport.strOrDefault(payload.get("timeSlot"), "10:00 - 14:00"),
            DbSupport.str(payload.get("moverCompany")),
            DbSupport.str(payload.get("vehicleNumber")),
            DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
        if (payload.get("fileName") != null || payload.get("contentBase64") != null || payload.get("fileBase64") != null) {
            Map<String, Object> docPayload = new LinkedHashMap<>(payload);
            docPayload.putIfAbsent(ApiConstants.KEY_UNIT_ID, unitId.toString());
            docPayload.putIfAbsent(ApiConstants.KEY_CATEGORY, "MOVE_IN_FORM");
            Map<String, Object> out = new LinkedHashMap<>(created);
            out.put("attachedDocument", documentVaultService.uploadDocument(docPayload));
            return out;
        }
        return created;
    }

    public Map<String, Object> getMoveOrNocDetail(String id, boolean nocLookup) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID reqId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        boolean isAdmin = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        List<Map<String, Object>> rows = repository.findMoveOrNocDetailRows(reqId, sid, isAdmin, actor.unitId(), nocLookup);
        return rows.isEmpty() ? Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, ApiConstants.STATUS_PENDING) : rows.getFirst();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> transitionMove(String id, MoveRequestStatus status) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID reqId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        boolean isAdmin = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        repository.updateMoveRequestStatus(reqId, sid, isAdmin, actor.unitId(), status.name());
        return Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, status.name());
    }

    public List<Map<String, Object>> getMoveOutChecklist(String requestId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID reqId = DbSupport.tryParseUuid(requestId);
        UUID targetUnitId = actor.unitId();
        if (reqId != null) {
            boolean isAdmin = actor.hasAnyRole(ApiConstants.FACILITY_OPS_ROLES);
            List<Map<String, Object>> rows = repository.findMoveOrNocDetailRows(reqId, sid, isAdmin, actor.unitId(), false);
            if (!rows.isEmpty()) {
                UUID reqUnitId = DbSupport.tryParseUuid(DbSupport.str(rows.getFirst().get("unit_id")));
                if (reqUnitId != null) {
                    targetUnitId = reqUnitId;
                }
            }
        }
        boolean duesClear = targetUnitId == null || repository.sumUnpaidBillsForUnit(targetUnitId).compareTo(BigDecimal.ZERO) <= 0;
        return List.of(
            Map.of("itemKey", "dues", "label", "Society Maintenance Dues Cleared", "cleared", duesClear),
            Map.of("itemKey", "keys", "label", "Access RFID & Parking Tag Return", "cleared", false)
        );
    }
}
