package com.societyos.admin.application;

import com.societyos.admin.domain.AdminEnums;
import com.societyos.admin.infrastructure.SocietyAdminRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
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

    private final SocietyAdminRepository adminRepository;
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public SocietyAdminService(
            SocietyAdminRepository adminRepository,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.adminRepository = adminRepository;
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

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateFeature(String societyId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = resolveAndAuthorizeSociety(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String key = DbSupport.strOrDefault(payload.get("flagKey"), DbSupport.str(payload.get("key")));
        if (key == null || key.isBlank()) {
            throw SocietyOsException.badRequest("FLAG_KEY_REQUIRED", "Feature flag key is required");
        }
        boolean enabled = DbSupport.boolVal(payload.get("enabled"), true);
        String note = DbSupport.str(payload.get("auditNote"));
        return featureFlagService.upsertFlag(
            sid, key, enabled, DbSupport.str(payload.get(ApiConstants.KEY_CATEGORY)), note, TenantContext.requireActor().userId()
        );
    }

    public List<Map<String, Object>> getHierarchy(String societyId) {
        UUID sid = resolveAndAuthorizeSociety(societyId);
        return adminRepository.listHierarchy(sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addHierarchyNode(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String name = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "Tower");
        String code = DbSupport.strOrDefault(payload.get("code"), "NODE-" + (System.currentTimeMillis() % 10000));
        AdminEnums.SocietyNodeType nodeType = DbSupport.enumOrDefault(
            payload.get("nodeType"),
            AdminEnums.SocietyNodeType.class,
            AdminEnums.SocietyNodeType.TOWER
        );
        adminRepository.insertHierarchyNode(
            sid,
            id,
            DbSupport.tryParseUuid(DbSupport.str(payload.get("parentNodeId"))),
            nodeType,
            name,
            code,
            DbSupport.intVal(payload.get("sortOrder"), 1)
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_NAME, name, "code", code);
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
