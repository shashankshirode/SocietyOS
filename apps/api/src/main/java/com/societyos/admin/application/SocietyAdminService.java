package com.societyos.admin.application;

import com.societyos.admin.domain.AdminEnums;
import com.societyos.admin.infrastructure.SocietyAdminRepository;
import com.societyos.auth.infrastructure.AuthRepository;
import com.societyos.communications.application.DocumentVaultService;
import com.societyos.communications.infrastructure.DocumentVaultRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Core application service for Society Admin KPIs, unit management, resident directory, approvals,
 * physical hierarchy configuration, feature toggles, and operational settings.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class SocietyAdminService {

    private static final String ACTION_APPROVAL = "APPROVAL";
    private static final String PARAM_APPROVAL_ID = "approvalId";
    private static final Set<String> ADMIN_CREATABLE_MEMBER_ROLES = Set.of(
        ApiConstants.ROLE_RESIDENT_OWNER,
        ApiConstants.ROLE_RESIDENT_TENANT,
        ApiConstants.ROLE_FAMILY_MEMBER,
        ApiConstants.ROLE_SECURITY_GUARD,
        ApiConstants.ROLE_SECURITY_SUPERVISOR,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_TREASURER,
        ApiConstants.ROLE_SECRETARY
    );

    private final SocietyAdminRepository adminRepository;
    private final AuthRepository authRepository;
    private final DocumentVaultService documentVaultService;
    private final DocumentVaultRepository documentVaultRepository;
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public SocietyAdminService(
            SocietyAdminRepository adminRepository,
            AuthRepository authRepository,
            DocumentVaultService documentVaultService,
            DocumentVaultRepository documentVaultRepository,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.adminRepository = adminRepository;
        this.authRepository = authRepository;
        this.documentVaultService = documentVaultService;
        this.documentVaultRepository = documentVaultRepository;
        this.auditService = auditService;
        this.featureFlagService = featureFlagService;
    }

    public Map<String, Object> getDashboard() {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        UUID societyId = TenantContext.requireSocietyId();
        return adminRepository.fetchDashboardMetrics(societyId);
    }

    public List<Map<String, Object>> listUnits(String societyIdRef) {
        UUID sid = resolveAndAuthorizeSociety(societyIdRef);
        return adminRepository.listUnits(sid);
    }

    public Map<String, Object> getUnitDetail(String unitIdRef) {
        UUID sid = TenantContext.requireSocietyId();
        UUID uid = adminRepository.resolveUnitId(sid, unitIdRef);
        if (uid == null) {
            throw SocietyOsException.notFound("Unit not found");
        }
        return adminRepository.getUnit(sid, uid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> createUnit(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String unitNumber = DbSupport.strOrDefault(payload.get("unitNumber"), DbSupport.str(payload.get("unit_number")));
        if (unitNumber == null || unitNumber.isBlank()) {
            throw SocietyOsException.badRequest("UNIT_NUMBER_REQUIRED", "unitNumber is required");
        }
        String normalizedUnit = unitNumber.trim();
        UUID id = UUID.randomUUID();
        String wing = DbSupport.strOrDefault(payload.get("wing"), "A");
        int floor = DbSupport.intVal(payload.get("floor"), 1);
        String unitType = DbSupport.strOrDefault(payload.get("unitType"), "2BHK");
        int areaSqFt = DbSupport.intVal(payload.get("areaSqFt"), 1200);
        AdminEnums.UnitOccupancyStatus occupancy = DbSupport.enumOrDefault(
            payload.get("occupancyStatus"),
            AdminEnums.UnitOccupancyStatus.class,
            AdminEnums.UnitOccupancyStatus.VACANT
        );
        String ownerName = DbSupport.str(payload.get("ownerName"));

        var created = adminRepository.insertUnit(sid, id, normalizedUnit, wing, floor, unitType, areaSqFt, occupancy, ownerName);
        auditService.record(sid, "UNIT_CREATED", "UNIT", id.toString(), "Added unit " + normalizedUnit, Map.of());
        return created;
    }

    public List<Map<String, Object>> listResidents() {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        return adminRepository.listResidents(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getResidentDetail(String residentId) {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID targetId = DbSupport.requireUuid(residentId, "residentId");
        Map<String, Object> resident = adminRepository.findResidentDetail(sid, targetId);
        UUID userId = DbSupport.tryParseUuid(DbSupport.str(resident.get(ApiConstants.KEY_USER_ID)));
        UUID unitId = DbSupport.tryParseUuid(DbSupport.str(resident.get(ApiConstants.KEY_UNIT_ID)));
        List<Map<String, Object>> docs = documentVaultRepository.findAccessibleDocuments(sid, false, userId, unitId);
        Map<String, Object> out = new LinkedHashMap<>(resident);
        out.put("documents", docs);
        return out;
    }

    /**
     * Allows Society Admin / Secretary to generate a resident/member user account in their society
     * (with unit assignment &amp; optional initial document uploaded on their behalf).
     */
    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> createResident(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);

        String rawMobile = DbSupport.strOrDefault(
            payload.get("mobileNumber"),
            DbSupport.strOrDefault(payload.get("phone"), DbSupport.str(payload.get("mobile")))
        );
        if (rawMobile == null || rawMobile.isBlank()) {
            throw SocietyOsException.badRequest("MOBILE_REQUIRED", "Valid 10-digit mobileNumber is required");
        }
        String normalizedPhone = DbSupport.normalizePhoneE164(rawMobile);
        if (normalizedPhone.replaceAll("\\D", "").length() < 10) {
            throw SocietyOsException.badRequest("INVALID_MOBILE", "Valid 10-digit mobileNumber is required");
        }
        String fullName = DbSupport.strOrDefault(
            payload.get("fullName"),
            DbSupport.str(payload.get(ApiConstants.KEY_NAME))
        );
        if (fullName == null || fullName.isBlank()) {
            throw SocietyOsException.badRequest("NAME_REQUIRED", "Resident fullName is required");
        }
        String email = DbSupport.str(payload.get("email"));
        String normalizedRole = normalizeCreatableMemberRole(
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_ROLE), DbSupport.str(payload.get("relationshipType")))
        );
        if (!ADMIN_CREATABLE_MEMBER_ROLES.contains(normalizedRole)) {
            throw SocietyOsException.forbidden("Society Admin cannot create users with role: " + normalizedRole);
        }

        UUID unitId = null;
        String unitRef = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_UNIT_ID), DbSupport.str(payload.get("unitNumber")));
        if (unitRef != null && !unitRef.isBlank()) {
            unitId = adminRepository.resolveUnitId(sid, unitRef);
            if (unitId == null) {
                throw SocietyOsException.notFound("Target unit not found in active society: " + unitRef);
            }
        }
        boolean householdAdmin = DbSupport.boolVal(
            payload.get("isHouseholdAdmin"),
            ApiConstants.ROLE_RESIDENT_OWNER.equals(normalizedRole)
        );

        UUID userId = authRepository.resolveOrCreateUserAccount(normalizedPhone, fullName.trim(), email);
        UUID membershipId = adminRepository.upsertMemberMembership(
            sid, userId, unitId, normalizedRole, householdAdmin, ApiConstants.STATUS_ACTIVE, fullName.trim()
        );

        auditService.record(
            sid,
            "SOCIETY_MEMBER_CREATED",
            "SOCIETY_MEMBERSHIP",
            membershipId.toString(),
            "Generated " + normalizedRole + " user " + fullName.trim() + " (" + DbSupport.maskPhone(normalizedPhone) + ")",
            Map.of(ApiConstants.KEY_USER_ID, userId.toString(), ApiConstants.KEY_ROLE, normalizedRole)
        );

        Map<String, Object> result = new LinkedHashMap<>(adminRepository.findResidentDetail(sid, membershipId));
        result.put("membershipId", membershipId.toString());
        result.put(ApiConstants.KEY_USER_ID, userId.toString());
        result.put("phone", normalizedPhone);
        result.put("loginReadyForOtp", true);

        if (payload.get("fileName") != null || payload.get("contentBase64") != null || payload.get("fileBase64") != null) {
            Map<String, Object> doc = documentVaultService.uploadDocumentOnBehalfOfMember(userId.toString(), payload);
            result.put("initialDocument", doc);
        }
        return result;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> uploadMemberDocument(String residentId, Map<String, Object> body) {
        return documentVaultService.uploadDocumentOnBehalfOfMember(residentId, body);
    }

    private static String normalizeCreatableMemberRole(String raw) {
        if (raw == null || raw.isBlank()) {
            return ApiConstants.ROLE_RESIDENT_OWNER;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "OWNER", "CO_OWNER", "RESIDENT_OWNER" -> ApiConstants.ROLE_RESIDENT_OWNER;
            case "TENANT", "RESIDENT_TENANT" -> ApiConstants.ROLE_RESIDENT_TENANT;
            case "FAMILY", "FAMILY_MEMBER" -> ApiConstants.ROLE_FAMILY_MEMBER;
            case "GUARD", "SECURITY_GUARD" -> ApiConstants.ROLE_SECURITY_GUARD;
            case "SUPERVISOR", "SECURITY_SUPERVISOR" -> ApiConstants.ROLE_SECURITY_SUPERVISOR;
            case "STAFF", "FACILITY_MANAGER" -> ApiConstants.ROLE_FACILITY_MANAGER;
            case "TREASURER" -> ApiConstants.ROLE_TREASURER;
            case "SECRETARY" -> ApiConstants.ROLE_SECRETARY;
            default -> raw.trim().toUpperCase(Locale.ROOT);
        };
    }

    public List<Map<String, Object>> listApprovals() {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        return adminRepository.listApprovals(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public void approveItem(String approvalId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(approvalId, PARAM_APPROVAL_ID);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String notes = DbSupport.str(payload.get(ApiConstants.KEY_NOTES));

        var current = adminRepository.lockApprovalForDecision(sid, id);
        if (AdminEnums.ApprovalDecision.APPROVED.name().equalsIgnoreCase(DbSupport.str(current.get(ApiConstants.KEY_STATUS)))) {
            throw new SocietyOsException("ALREADY_APPROVED", "Approval item is already approved", HttpStatus.CONFLICT);
        }
        adminRepository.updateApprovalDecision(sid, id, AdminEnums.ApprovalDecision.APPROVED, notes, TenantContext.requireActor().userId());
        auditService.record(sid, "APPROVAL_APPROVED", ACTION_APPROVAL, id.toString(), "Approved request " + id, Map.of());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public void rejectItem(String approvalId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(approvalId, PARAM_APPROVAL_ID);
        String reason = DbSupport.str(DbSupport.safeBody(body).get(ApiConstants.KEY_REASON));

        adminRepository.lockApprovalForDecision(sid, id);
        adminRepository.updateApprovalDecision(sid, id, AdminEnums.ApprovalDecision.REJECTED, reason, TenantContext.requireActor().userId());
        auditService.record(sid, "APPROVAL_REJECTED", ACTION_APPROVAL, id.toString(), "Rejected request " + id, Map.of());
    }

    public Map<String, Object> getApprovalDetail(String approvalId) {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(approvalId, PARAM_APPROVAL_ID);
        return adminRepository.getApprovalDetail(sid, id);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public void requestMoreInfo(String approvalId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(approvalId, PARAM_APPROVAL_ID);
        String info = DbSupport.str(DbSupport.safeBody(body).get("infoRequired"));
        adminRepository.requestApprovalInfo(sid, id, info);
    }

    public List<Map<String, Object>> listAuditLogs(int limit) {
        TenantContext.requireAnyRole(ApiConstants.FINANCE_ROLES);
        return auditService.listAuditLogs(TenantContext.requireSocietyId(), limit);
    }

    public List<Map<String, Object>> listFeatures(String societyId) {
        UUID sid = resolveAndAuthorizeSociety(societyId);
        return featureFlagService.listFlags(sid);
    }

    public Map<String, Object> getEntitlements(String societyId) {
        UUID sid = resolveAndAuthorizeSociety(societyId);
        return featureFlagService.getSocietyEntitlements(sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateFeature(String societyId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = resolveAndAuthorizeSociety(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String key = DbSupport.strOrDefault(payload.get("flagKey"), DbSupport.str(payload.get("key")));
        if (key == null || key.isBlank()) {
            throw SocietyOsException.badRequest("FLAG_KEY_REQUIRED", "Feature flag key is required");
        }
        String category = DbSupport.str(payload.get(ApiConstants.KEY_CATEGORY));
        ActorPrincipal actor = TenantContext.requireActor();
        boolean isSuperAdmin = actor.platformAdmin() || ApiConstants.ROLE_SUPER_ADMIN.equalsIgnoreCase(actor.activeRole());
        if (FeatureCatalog.isPlatformManagedKey(key, category) && !isSuperAdmin) {
            throw SocietyOsException.forbidden(
                "Only Product Owner (SUPER_ADMIN) can enable or modify society package features: " + key
            );
        }
        boolean enabled = DbSupport.boolVal(payload.get("enabled"), true);
        String note = DbSupport.str(payload.get("auditNote"));
        return featureFlagService.upsertFlag(
            sid, key, enabled, category, note, actor.userId()
        );
    }

    public List<Map<String, Object>> getHierarchy(String societyId) {
        UUID sid = resolveAndAuthorizeSociety(societyId);
        return adminRepository.listHierarchy(sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addHierarchyNode(String societyId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = resolveAndAuthorizeSociety(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String name = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "Tower");
        String code = DbSupport.strOrDefault(payload.get("code"), "NODE-" + (System.currentTimeMillis() % 10000));
        AdminEnums.SocietyNodeType nodeType = DbSupport.enumOrDefault(
            payload.get("nodeType"),
            AdminEnums.SocietyNodeType.class,
            AdminEnums.SocietyNodeType.TOWER
        );
        int sortOrder = DbSupport.intVal(payload.get("sortOrder"), 1);
        adminRepository.insertHierarchyNode(
            sid,
            id,
            DbSupport.tryParseUuid(DbSupport.str(payload.get("parentNodeId"))),
            nodeType,
            name,
            code,
            sortOrder
        );
        return Map.of(
            ApiConstants.KEY_ID, id.toString(),
            ApiConstants.KEY_NAME, name,
            "code", code,
            "nodeType", nodeType.name(),
            "sortOrder", sortOrder
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> updateHierarchyNode(String societyId, String nodeId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = resolveAndAuthorizeSociety(societyId);
        UUID nid = DbSupport.requireUuid(nodeId, "nodeId");
        Map<String, Object> payload = DbSupport.safeBody(body);
        String name = DbSupport.str(payload.get(ApiConstants.KEY_NAME));
        String code = DbSupport.str(payload.get("code"));
        AdminEnums.SocietyNodeType nodeType = payload.get("nodeType") != null
            ? DbSupport.enumOrDefault(payload.get("nodeType"), AdminEnums.SocietyNodeType.class, null)
            : null;
        Integer sortOrder = payload.containsKey("sortOrder")
            ? DbSupport.intVal(payload.get("sortOrder"), 1)
            : null;
        return adminRepository.updateHierarchyNode(sid, nid, name, nodeType, code, sortOrder);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> deleteHierarchyNode(String societyId, String nodeId) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = resolveAndAuthorizeSociety(societyId);
        UUID nid = DbSupport.requireUuid(nodeId, "nodeId");
        adminRepository.deleteHierarchyNode(sid, nid);
        return Map.of("deleted", true, ApiConstants.KEY_ID, nid.toString());
    }

    public Map<String, Object> getSettings(String societyId) {
        UUID sid = resolveAndAuthorizeSociety(societyId);
        return adminRepository.getSettings(sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> saveSetting(String societyId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = resolveAndAuthorizeSociety(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String key = DbSupport.strOrDefault(payload.get("settingKey"), "general");
        Object value = payload.containsKey("settingValue") ? payload.get("settingValue") : payload;
        adminRepository.saveSetting(sid, key, value, TenantContext.requireActor().userId());
        return Map.of("saved", true, "settingKey", key);
    }

    private UUID resolveAndAuthorizeSociety(String societyId) {
        UUID sid = societyId != null ? adminRepository.resolveSocietyId(societyId) : TenantContext.requireSocietyId();
        TenantContext.assertSocietyAccess(sid);
        return sid;
    }
}
