package com.societyos.residences.application;

import com.societyos.residences.domain.ResidenceEnums.OccupancyKind;
import com.societyos.residences.infrastructure.ResidenceAccessRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.NotificationEnums.NotificationCategory;
import com.societyos.shared.domain.NotificationEnums.NotificationPriority;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.notifications.NotificationService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service handling residence unit listings, link/onboarding submissions,
 * committee approvals/rejections, and active home context switching.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class ResidenceAccessService {

    private final ResidenceAccessRepository residenceRepository;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public ResidenceAccessService(
            ResidenceAccessRepository residenceRepository,
            TenantScopeSupport tenantScope,
            AuditService auditService,
            NotificationService notificationService) {
        this.residenceRepository = residenceRepository;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    public Map<String, Object> listResidences(String statusFilter) {
        ActorPrincipal actor = TenantContext.requireActor();
        var memberships = residenceRepository.listMembershipResidences(actor.userId(), actor.unitId());
        var requests = residenceRepository.listAccessRequests(actor.userId());

        List<Map<String, Object>> combined = new ArrayList<>(memberships.size() + requests.size());
        combined.addAll(memberships);
        combined.addAll(requests);
        if (statusFilter != null && !statusFilter.isBlank()) {
            combined = combined.stream()
                .filter(i -> statusFilter.equalsIgnoreCase(DbSupport.str(i.get(ApiConstants.KEY_STATUS))))
                .toList();
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("items", combined);
        payload.put("residences", memberships);
        payload.put("requests", requests);
        payload.put("totalCount", combined.size());
        return payload;
    }

    public Map<String, Object> getResidenceDetail(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID uuid = DbSupport.tryParseUuid(id);
        if (uuid == null) {
            throw SocietyOsException.of(ErrorCode.RESIDENCE_NOT_FOUND, "Residence record not found");
        }
        boolean isSocietyAdmin = actor.hasAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SUPER_ADMIN);
        return residenceRepository.findResidenceOrRequestDetail(uuid, actor, isSocietyAdmin)
            .orElseThrow(() -> SocietyOsException.of(ErrorCode.RESIDENCE_NOT_FOUND, "Residence record not found"));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> submitLinkRequest(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID societyId = tenantScope.resolveAndAuthorizeSociety(DbSupport.strOrDefault(
            payload.get(ApiConstants.KEY_SOCIETY_ID),
            actor.societyId() != null ? actor.societyId().toString() : null
        ));
        String unitLabel = DbSupport.strOrDefault(
            payload.get("unitNumber"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL)
        );
        String towerName = DbSupport.strOrDefault(payload.get("towerName"), DbSupport.str(payload.get("wing")));
        String role = DbSupport.strOrDefault(
            payload.get("requestedRole"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_ROLE), ApiConstants.ROLE_RESIDENT_OWNER)
        ).toUpperCase();
        if (!ApiConstants.SELF_REGISTRATION_ROLES.contains(role)) {
            throw SocietyOsException.forbidden("Residence access requests can only request resident roles");
        }
        UUID unitId = tenantScope.resolveUnitIdNullable(societyId, unitLabel);
        UUID reqId = UUID.randomUUID();
        OccupancyKind occ = role.contains("TENANT") ? OccupancyKind.TENANT : OccupancyKind.OWNER;

        residenceRepository.insertAccessRequest(
            reqId, actor.userId(), societyId, unitId, role, occ, unitLabel, towerName, DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );

        String approvalNumber = CodeGenerator.nextReference(CodeGenerator.CodePrefix.APR);
        residenceRepository.insertApprovalItem(
            societyId,
            approvalNumber,
            actor.fullName(),
            actor.activeRole(),
            unitId,
            unitLabel,
            towerName,
            "Residence onboarding request for unit " + unitLabel + " (" + role + ")",
            reqId
        );

        notificationService.broadcastSocietyRole(
            societyId,
            List.of(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY),
            "New Residence Verification Request",
            actor.fullName() + " requested verification for unit " + unitLabel,
            NotificationCategory.ONBOARDING,
            NotificationPriority.HIGH
        );
        auditService.record(
            societyId,
            AuditAction.RESIDENCE_REQUEST_SUBMITTED,
            AuditResourceType.RESIDENCE_ACCESS_REQUEST,
            reqId.toString(),
            "Submitted request for unit " + unitLabel,
            Map.of(ApiConstants.KEY_UNIT_LABEL, unitLabel)
        );

        return Map.of(
            ApiConstants.KEY_ID, reqId.toString(),
            ApiConstants.KEY_SOCIETY_ID, societyId.toString(),
            ApiConstants.KEY_UNIT_LABEL, unitLabel,
            "requestedRole", role,
            ApiConstants.KEY_STATUS, ApiConstants.STATUS_PENDING
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> activateResidence(String pathId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        String targetRef = pathId != null ? pathId : DbSupport.str(DbSupport.safeBody(body).get(ApiConstants.KEY_UNIT_ID));
        UUID societyId = TenantContext.requireSocietyId();
        UUID unitId = tenantScope.resolveUnitIdNullable(societyId, targetRef);
        UUID parsedTarget = DbSupport.tryParseUuid(targetRef);
        if (unitId == null && parsedTarget != null) {
            var scope = residenceRepository.findActiveMembershipScope(parsedTarget, actor.userId());
            if (scope.isPresent()) {
                societyId = (UUID) scope.get().get(ApiConstants.COL_SOCIETY_ID);
                unitId = (UUID) scope.get().get(ApiConstants.COL_UNIT_ID);
            }
        }
        return Map.of(
            "activated", true,
            ApiConstants.KEY_SOCIETY_ID, societyId.toString(),
            ApiConstants.KEY_UNIT_ID, unitId != null ? unitId.toString() : ""
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public void approveRequest(String id) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID societyId = TenantContext.requireSocietyId();
        UUID reqId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        var reqRow = residenceRepository.lockRequestForDecision(societyId, reqId);
        UUID unitId = (UUID) reqRow.get(ApiConstants.COL_UNIT_ID);
        if (unitId == null) {
            unitId = tenantScope.resolveUnitIdNullable(societyId, DbSupport.str(reqRow.get(ApiConstants.COL_UNIT_LABEL)));
        }
        residenceRepository.approveRequestAndUpsertMembership(
            societyId,
            reqId,
            TenantContext.requireActor().userId(),
            (UUID) reqRow.get(ApiConstants.COL_USER_ID),
            unitId,
            DbSupport.str(reqRow.get("requested_role"))
        );
        auditService.record(
            societyId,
            AuditAction.RESIDENCE_REQUEST_APPROVED,
            AuditResourceType.RESIDENCE_ACCESS_REQUEST,
            reqId.toString(),
            "Approved residence request",
            Map.of()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public void rejectRequest(String id, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID societyId = TenantContext.requireSocietyId();
        UUID reqId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        residenceRepository.lockRequestForDecision(societyId, reqId);
        String reason = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_REASON), "Verification incomplete");
        residenceRepository.rejectRequest(societyId, reqId, reason, TenantContext.requireActor().userId());
        auditService.record(
            societyId,
            AuditAction.RESIDENCE_REQUEST_REJECTED,
            AuditResourceType.RESIDENCE_ACCESS_REQUEST,
            reqId.toString(),
            "Rejected residence request",
            Map.of(ApiConstants.KEY_REASON, reason)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public void withdraw(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID reqId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        residenceRepository.withdrawRequest(reqId, actor.userId());
    }
}
