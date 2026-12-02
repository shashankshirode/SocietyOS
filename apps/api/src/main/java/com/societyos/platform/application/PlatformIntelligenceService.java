package com.societyos.platform.application;

import com.societyos.auth.infrastructure.AuthRepository;
import com.societyos.platform.domain.PlatformEnums.OnboardingDraftStatus;
import com.societyos.platform.domain.PlatformEnums.PackageTemplate;
import com.societyos.platform.domain.PlatformEnums.TriagePriority;
import com.societyos.platform.infrastructure.PlatformRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.UserRole;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Application service for SuperAdmin Telemetry, Onboarding Provisioning, Feature Flags, Support Tickets,
 * DR Backups, Data Exports, Global Search, CSV Data Migration, and Deterministic Workflow Automation.
 *
 * <p>Provisioning ({@link #activateDraft}) and ticket/migration transitions lock target rows ({@code FOR UPDATE})
 * inside {@link Isolation#REPEATABLE_READ} / {@link Isolation#SERIALIZABLE} to guarantee idempotent single-tenant creation.
 */
@Service
public class PlatformIntelligenceService {

    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_CITY = "city";
    private static final String KEY_STATE = "state";
    private static final String KEY_SOCIETY_NAME = "societyName";
    private static final String KEY_CONTACT_NAME = "primaryContactName";
    private static final String KEY_CONTACT_MOBILE = "primaryContactMobile";
    private static final String KEY_ADMIN_EMAIL = "initialAdminEmail";
    private static final String KEY_DRAFT_ID = "draftId";
    private static final List<String> ADMIN_LIST_ROLES = List.of(
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_CHAIRPERSON,
        ApiConstants.ROLE_TREASURER
    );
    private static final Set<String> ALLOWED_INVITE_ADMIN_ROLES = Set.of(
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_CHAIRPERSON,
        ApiConstants.ROLE_TREASURER
    );
    private static final String[] SEARCH_STAFF_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_TREASURER,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String[] MIGRATION_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_TREASURER,
        ApiConstants.ROLE_SUPER_ADMIN
    };

    private final PlatformRepository repository;
    private final AuthRepository authRepository;
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public PlatformIntelligenceService(
            PlatformRepository repository,
            AuthRepository authRepository,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.repository = repository;
        this.authRepository = authRepository;
        this.auditService = auditService;
        this.featureFlagService = featureFlagService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPlatformDashboard() {
        TenantContext.requirePlatformAdmin();
        Map<String, Object> kpis = repository.computeDashboardKpis();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalSocieties", DbSupport.intVal(kpis.get("total_societies"), 0));
        out.put("activeSocieties", DbSupport.intVal(kpis.get("active_societies"), 0));
        out.put("activeUsers", DbSupport.intVal(kpis.get("active_users"), 0));
        out.put("openSupportTickets", DbSupport.intVal(kpis.get("open_tickets"), 0));
        out.put("activeAlerts", DbSupport.intVal(kpis.get("active_alerts"), 0));
        out.put("pendingOnboardingDrafts", DbSupport.intVal(kpis.get("pending_drafts"), 0));
        out.put("systemHealth", "HEALTHY");
        out.put("lastUpdatedAt", Instant.now().toString());
        return out;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPlatformSocieties() {
        TenantContext.requirePlatformAdmin();
        return repository.findAllSocieties();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSocietyDetail(String societyId) {
        UUID sid = repository.resolveSocietyId(societyId);
        TenantContext.assertSocietyAccess(sid);
        Map<String, Object> out = new LinkedHashMap<>(repository.findSocietyByIdOrThrow(sid));
        out.put("admins", repository.findSocietyAdmins(sid, ADMIN_LIST_ROLES));
        out.put("features", featureFlagService.listFlags(sid));
        out.put("entitlements", featureFlagService.getSocietyEntitlements(sid));
        return out;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> updateSociety(String societyId, Map<String, Object> body) {
        UUID sid = repository.resolveSocietyId(societyId);
        ActorPrincipal actor = TenantContext.requireActor();
        if (!actor.platformAdmin()) {
            TenantContext.assertSocietyAccess(sid);
            TenantContext.requireAnyRole(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY);
        }
        Map<String, Object> payload = DbSupport.safeBody(body);
        Integer totalUnits = payload.containsKey("totalUnits")
            ? Math.max(0, DbSupport.intVal(payload.get("totalUnits"), 0))
            : null;
        Boolean discoverable = payload.containsKey("publiclyDiscoverable")
            ? DbSupport.boolVal(payload.get("publiclyDiscoverable"), true)
            : null;
        String planCode = actor.platformAdmin() ? DbSupport.str(payload.get("planCode")) : null;
        Map<String, Object> updated = repository.updateSocietyDetails(
            sid,
            DbSupport.str(payload.get(ApiConstants.KEY_NAME)),
            DbSupport.str(payload.get("legalName")),
            DbSupport.str(payload.get(ApiConstants.KEY_CATEGORY)),
            DbSupport.str(payload.get("addressLine1")),
            DbSupport.str(payload.get(KEY_CITY)),
            DbSupport.str(payload.get(KEY_STATE)),
            DbSupport.str(payload.get("pincode")),
            totalUnits,
            discoverable,
            planCode
        );
        auditService.record(sid, "SOCIETY_UPDATED", "SOCIETY", sid.toString(), "Updated society configuration", Map.of());
        return updated;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> updateSocietyStatus(String societyId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        String status = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_STATUS), ApiConstants.STATUS_ACTIVE);
        repository.updateSocietyStatus(sid, status);
        auditService.record(sid, "SOCIETY_STATUS_CHANGED", "SOCIETY", sid.toString(), "Platform status set to " + status, Map.of());
        return Map.of(ApiConstants.KEY_SOCIETY_ID, sid.toString(), ApiConstants.KEY_STATUS, status);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listOnboardingDrafts() {
        TenantContext.requirePlatformAdmin();
        return repository.findOnboardingDrafts();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOnboardingDraft(String draftId) {
        TenantContext.requirePlatformAdmin();
        return repository.findOnboardingDraftOrThrow(DbSupport.requireUuid(draftId, KEY_DRAFT_ID), false);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createPublicOnboardingRequest(Map<String, Object> body) {
        Map<String, Object> payload = DbSupport.safeBody(body);
        String societyName = requireNonBlank(payload.get(KEY_SOCIETY_NAME), "Society name is required");
        String city = requireNonBlank(payload.get(KEY_CITY), "City is required");
        String state = requireNonBlank(payload.get(KEY_STATE), "State is required");
        String contactName = requireNonBlank(payload.get(KEY_CONTACT_NAME), "Primary contact name is required");
        String normalizedMobile = requireValidE164(DbSupport.str(payload.get(KEY_CONTACT_MOBILE)));
        String email = DbSupport.strOrDefault(
            payload.get(KEY_ADMIN_EMAIL),
            DbSupport.strOrDefault(payload.get("primaryContactEmail"), "admin@societyos.in")
        );
        return repository.insertOnboardingDraft(
            UUID.randomUUID(),
            societyName,
            DbSupport.strOrDefault(payload.get("societyType"), "RESIDENTIAL_APARTMENT"),
            city,
            state,
            DbSupport.str(payload.get("address")),
            Math.clamp(DbSupport.intVal(payload.get("numberOfTowersWings"), 2), 1, 20),
            Math.max(1, DbSupport.intVal(payload.get("approximateUnitCount"), 100)),
            contactName,
            normalizedMobile,
            DbSupport.strOrDefault(payload.get("primaryContactEmail"), email),
            email,
            DbSupport.strOrDefault(payload.get("launchMode"), PackageTemplate.FREE_LAUNCH.planCode()),
            DbSupport.strOrDefault(payload.get("defaultLanguage"), "en-IN"),
            DbSupport.strOrDefault(payload.get("enabledModuleTemplate"), PackageTemplate.FULL_ENTERPRISE.name()),
            DbSupport.str(payload.get(ApiConstants.KEY_NOTES)),
            OnboardingDraftStatus.REVIEW
        );
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createOnboardingDraft(Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String mobileRaw = DbSupport.strOrDefault(payload.get(KEY_CONTACT_MOBILE), "+919000000010");
        String normalizedMobile = DbSupport.normalizePhoneE164(mobileRaw);
        return repository.insertOnboardingDraft(
            UUID.randomUUID(),
            DbSupport.strOrDefault(payload.get(KEY_SOCIETY_NAME), "New Society"),
            DbSupport.strOrDefault(payload.get("societyType"), "RESIDENTIAL_APARTMENT"),
            DbSupport.strOrDefault(payload.get(KEY_CITY), "Pune"),
            DbSupport.strOrDefault(payload.get(KEY_STATE), "Maharashtra"),
            DbSupport.str(payload.get("address")),
            Math.clamp(DbSupport.intVal(payload.get("numberOfTowersWings"), 2), 1, 20),
            Math.max(1, DbSupport.intVal(payload.get("approximateUnitCount"), 100)),
            DbSupport.strOrDefault(payload.get(KEY_CONTACT_NAME), "President"),
            normalizedMobile,
            DbSupport.strOrDefault(payload.get("primaryContactEmail"), "contact@society.example"),
            DbSupport.strOrDefault(payload.get(KEY_ADMIN_EMAIL), "admin@society.example"),
            DbSupport.strOrDefault(payload.get("launchMode"), PackageTemplate.FREE_LAUNCH.planCode()),
            DbSupport.strOrDefault(payload.get("defaultLanguage"), "en-IN"),
            DbSupport.strOrDefault(payload.get("enabledModuleTemplate"), PackageTemplate.FULL_ENTERPRISE.name()),
            DbSupport.str(payload.get(ApiConstants.KEY_NOTES)),
            OnboardingDraftStatus.READY_TO_ACTIVATE
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.SERIALIZABLE)
    public Map<String, Object> activateDraft(String draftId) {
        TenantContext.requirePlatformAdmin();
        UUID id = DbSupport.requireUuid(draftId, KEY_DRAFT_ID);
        Map<String, Object> draft = repository.findOnboardingDraftOrThrow(id, true);
        String currentStatus = DbSupport.str(draft.get(ApiConstants.KEY_STATUS));
        if (OnboardingDraftStatus.ACTIVATED.name().equals(currentStatus)) {
            throw SocietyOsException.conflict("Onboarding draft is already activated");
        }
        if (OnboardingDraftStatus.REJECTED.name().equals(currentStatus)) {
            throw SocietyOsException.conflict("Rejected onboarding draft cannot be activated");
        }

        UUID societyId = UUID.randomUUID();
        String name = DbSupport.strOrDefault(draft.get("society_name"), "Society");
        String slugBase = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        String slug = (slugBase.isEmpty() ? "society" : slugBase) + "-" + societyId.toString().substring(0, 4);
        String category = DbSupport.strOrDefault(draft.get("society_type"), "Residential Community");
        String address = DbSupport.str(draft.get("address"));
        PackageTemplate template = PackageTemplate.fromRaw(DbSupport.str(draft.get("enabled_module_template")));

        repository.insertActivatedSociety(
            societyId, slug, name, category, address,
            draft.get(KEY_CITY), draft.get(KEY_STATE), draft.get("approximate_unit_count"),
            template.planCode()
        );

        String adminMobile = DbSupport.normalizePhoneE164(DbSupport.strOrDefault(draft.get("primary_contact_mobile"), "+919000000010"));
        String adminName = DbSupport.strOrDefault(draft.get("primary_contact_name"), name + " Admin");
        String adminEmail = DbSupport.strOrDefault(draft.get("initial_admin_email"), DbSupport.str(draft.get("primary_contact_email")));
        UUID adminUserId = authRepository.resolveOrCreateUserAccount(adminMobile, adminName, adminEmail);
        repository.upsertSocietyAdminMembership(adminUserId, societyId, ApiConstants.ROLE_SOCIETY_ADMIN);

        int towersCreated = repository.seedDefaultTowers(societyId, DbSupport.intVal(draft.get("number_of_towers_wings"), 2));
        int glAccountsSeeded = repository.seedDefaultChartAndChargeHeads(societyId);

        UUID actorUserId = TenantContext.requireActor().userId();
        for (var entry : template.resolveFlagMap().entrySet()) {
            featureFlagService.upsertFlag(
                societyId,
                entry.getKey(),
                entry.getValue(),
                "MODULE",
                "Provisioned from package " + template.name(),
                actorUserId
            );
        }

        repository.markDraftActivated(id, societyId);
        auditService.record(
            societyId,
            "SOCIETY_PROVISIONED",
            "SOCIETY",
            societyId.toString(),
            "Provisioned " + name + " with initial SOCIETY_ADMIN " + adminMobile,
            Map.of("draftId", id.toString(), "packageTemplate", template.name())
        );

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("activated", true);
        out.put(ApiConstants.KEY_SOCIETY_ID, societyId.toString());
        out.put("slug", slug);
        out.put(ApiConstants.KEY_NAME, name);
        out.put("adminUserId", adminUserId.toString());
        out.put("adminMobile", adminMobile);
        out.put("adminRole", ApiConstants.ROLE_SOCIETY_ADMIN);
        out.put("packageTemplate", template.name());
        out.put("towersCreated", towersCreated);
        out.put("glAccountsSeeded", glAccountsSeeded);
        return out;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> rejectDraft(String draftId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID id = DbSupport.requireUuid(draftId, KEY_DRAFT_ID);
        Map<String, Object> draft = repository.findOnboardingDraftOrThrow(id, true);
        if (OnboardingDraftStatus.ACTIVATED.name().equals(draft.get(ApiConstants.KEY_STATUS))) {
            throw SocietyOsException.conflict("Activated society draft cannot be rejected");
        }
        String reason = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_REASON), "Rejected by platform team");
        repository.markDraftRejected(id, reason);
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, OnboardingDraftStatus.REJECTED.name(), ApiConstants.KEY_REASON, reason);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSocietyAdmins(String societyId) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        return repository.findSocietyAdmins(sid, ADMIN_LIST_ROLES);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> inviteSocietyAdmin(String societyId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String mobile = requireValidE164(DbSupport.strOrDefault(payload.get("mobileNumber"), DbSupport.str(payload.get("phone"))));
        String fullName = requireNonBlank(payload.getOrDefault("fullName", payload.get(ApiConstants.KEY_NAME)), "Admin name is required");
        String email = DbSupport.str(payload.get("email"));
        String requestedRole = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_ROLE), ApiConstants.ROLE_SOCIETY_ADMIN).toUpperCase(Locale.ROOT);
        if (!ALLOWED_INVITE_ADMIN_ROLES.contains(requestedRole) || UserRole.tryParse(requestedRole).isEmpty()) {
            throw SocietyOsException.badRequest("INVALID_ADMIN_ROLE", "Supported admin roles: " + ALLOWED_INVITE_ADMIN_ROLES);
        }
        UUID userId = authRepository.resolveOrCreateUserAccount(mobile, fullName, email);
        UUID membershipId = repository.upsertSocietyAdminMembership(userId, sid, requestedRole);
        auditService.record(
            sid,
            "SOCIETY_ADMIN_ASSIGNED",
            "SOCIETY_MEMBERSHIP",
            membershipId.toString(),
            "Assigned " + requestedRole + " to " + mobile,
            Map.of(ApiConstants.KEY_USER_ID, userId.toString(), ApiConstants.KEY_ROLE, requestedRole)
        );
        return Map.of(
            "membershipId", membershipId.toString(),
            ApiConstants.KEY_USER_ID, userId.toString(),
            ApiConstants.KEY_SOCIETY_ID, sid.toString(),
            "phone", mobile,
            "fullName", fullName,
            ApiConstants.KEY_ROLE, requestedRole,
            ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> updateSocietyAdminStatus(String societyId, String userIdRaw, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        UUID uid = DbSupport.requireUuid(userIdRaw, ApiConstants.KEY_USER_ID);
        String status = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_STATUS), "SUSPENDED").toUpperCase(Locale.ROOT);
        int updated = repository.updateSocietyAdminStatus(sid, uid, ADMIN_LIST_ROLES, status);
        DbSupport.requireUpdated(updated, "ADMIN_MEMBERSHIP_NOT_FOUND", "Society admin membership not found");
        return Map.of(ApiConstants.KEY_SOCIETY_ID, sid.toString(), ApiConstants.KEY_USER_ID, uid.toString(), ApiConstants.KEY_STATUS, status);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSocietyFeatures(String societyId) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        return featureFlagService.listFlags(sid);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSocietyEntitlements(String societyId) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        return featureFlagService.getSocietyEntitlements(sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateSocietyFeatures(String societyId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID actorId = TenantContext.requireActor().userId();

        String packageTemplateRaw = DbSupport.str(payload.get("packageTemplate"));
        if (packageTemplateRaw != null && !packageTemplateRaw.isBlank()) {
            PackageTemplate tpl = PackageTemplate.fromRaw(packageTemplateRaw);
            repository.updateSocietyDetails(sid, null, null, null, null, null, null, null, null, null, tpl.planCode());
            for (var entry : tpl.resolveFlagMap().entrySet()) {
                featureFlagService.upsertFlag(
                    sid, entry.getKey(), entry.getValue(), "MODULE",
                    "Applied package template " + tpl.name(), actorId
                );
            }
            return Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_SOCIETY_ID, sid.toString(), "packageTemplate", tpl.name());
        }

        String key = DbSupport.strOrDefault(payload.get("flagKey"), DbSupport.str(payload.get("key")));
        if (key == null || key.isBlank()) {
            throw SocietyOsException.badRequest("FLAG_KEY_REQUIRED", "flagKey or packageTemplate is required");
        }
        boolean enabled = DbSupport.boolVal(payload.getOrDefault("newValue", payload.get(KEY_ENABLED)), false);
        String note = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_REASON), DbSupport.str(payload.get("auditNote")));
        return featureFlagService.upsertFlag(sid, key, enabled, DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "MODULE"), note, actorId);
    }

    private static String requireNonBlank(Object raw, String message) {
        String value = DbSupport.str(raw);
        if (value == null || value.isBlank()) {
            throw SocietyOsException.badRequest("VALIDATION_ERROR", message);
        }
        return value.trim();
    }

    private static String requireValidE164(String raw) {
        String normalized = DbSupport.normalizePhoneE164(raw);
        if (normalized.replaceAll("\\D", "").length() < 10) {
            throw SocietyOsException.badRequest("INVALID_MOBILE_NUMBER", "Valid 10-digit mobile number is required");
        }
        return normalized;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPlatformFlags() {
        TenantContext.requirePlatformAdmin();
        return featureFlagService.listFlags(null);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> updatePlatformFlag(Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID sid = payload.get(ApiConstants.KEY_SOCIETY_ID) != null
            ? repository.resolveSocietyId(DbSupport.str(payload.get(ApiConstants.KEY_SOCIETY_ID)))
            : null;
        String key = DbSupport.strOrDefault(payload.get("flagKey"), DbSupport.str(payload.get("key")));
        if (key == null || key.isBlank()) {
            throw SocietyOsException.badRequest("FLAG_KEY_REQUIRED", "Feature flag key is required");
        }
        boolean val = DbSupport.boolVal(payload.getOrDefault("newValue", payload.get(KEY_ENABLED)), false);
        String note = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_REASON), DbSupport.str(payload.get("auditNote")));
        return featureFlagService.upsertFlag(
            sid, key, val, DbSupport.str(payload.get(ApiConstants.KEY_CATEGORY)), note, TenantContext.requireActor().userId()
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSupportTickets() {
        ActorPrincipal actor = TenantContext.requireActor();
        if (actor.platformAdmin()) {
            return repository.findAllSupportTickets();
        }
        return repository.findSocietySupportTickets(TenantContext.requireSocietyId());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createSupportTicket(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID sid = payload.get(ApiConstants.KEY_SOCIETY_ID) != null
            ? repository.resolveSocietyId(DbSupport.str(payload.get(ApiConstants.KEY_SOCIETY_ID)))
            : actor.societyId();
        if (sid != null) {
            TenantContext.assertSocietyAccess(sid);
        }
        String sname = actor.societyName() != null
            ? actor.societyName()
            : DbSupport.strOrDefault(payload.get("societyName"), "Platform Society");
        return repository.insertSupportTicket(
            UUID.randomUUID(),
            "SUP-" + (System.currentTimeMillis() % 100000),
            sid,
            sname,
            actor.userId(),
            actor.fullName(),
            DbSupport.strOrDefault(payload.get("subject"), "Support Assistance Request"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "TECHNICAL"),
            DbSupport.strOrDefault(payload.get("priority"), "HIGH")
        );
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> escalateSupportTicket(String ticketId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID id = DbSupport.requireUuid(ticketId, "ticketId");
        repository.findSupportTicketOrThrow(id, true);
        Map<String, Object> payload = DbSupport.safeBody(body);
        return repository.escalateSupportTicket(
            id,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_REASON), "SLA escalation"),
            DbSupport.str(payload.get("assignedTo"))
        );
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> resolveSupportTicket(String ticketId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID id = DbSupport.requireUuid(ticketId, "ticketId");
        repository.findSupportTicketOrThrow(id, true);
        Map<String, Object> payload = DbSupport.safeBody(body);
        return repository.resolveSupportTicket(
            id,
            DbSupport.strOrDefault(payload.get("resolutionSummary"), "Issue resolved")
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPlatformAlerts() {
        TenantContext.requirePlatformAdmin();
        return repository.findPlatformAlerts();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listBackups() {
        TenantContext.requirePlatformAdmin();
        return repository.findBackups();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createAndVerifyBackup() {
        TenantContext.requirePlatformAdmin();
        String label = "prod-snapshot-" + Instant.now().toString().substring(0, 19);
        return repository.insertAndVerifyBackup(
            UUID.randomUUID(), label, DbSupport.sha256Hex(label), TenantContext.requireActor().fullName()
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDataExports() {
        TenantContext.requirePlatformAdmin();
        return repository.findDataExports();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createDataExport(Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        Map<String, Object> payload = DbSupport.safeBody(body);
        LocalDate start = DbSupport.parseLocalDateOrDefault(payload.get("dateRangeStart"), LocalDate.now().minusMonths(1));
        LocalDate end = DbSupport.parseLocalDateOrDefault(payload.get("dateRangeEnd"), LocalDate.now());
        return repository.insertDataExport(
            UUID.randomUUID(),
            DbSupport.tryParseUuid(DbSupport.str(payload.get(ApiConstants.KEY_SOCIETY_ID))),
            DbSupport.strOrDefault(payload.get("type"), "SOCIETY_AUDIT_BUNDLE"),
            start,
            end,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_REASON), "Compliance Audit"),
            TenantContext.requireActor().fullName()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> globalSearch(String query) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        String like = "%" + (query == null ? "" : query.trim().toLowerCase()) + "%";
        List<Map<String, Object>> notices = repository.searchNotices(sid, like);
        List<Map<String, Object>> rules = repository.searchRules(sid, like);
        boolean isStaff = actor.hasAnyRole(SEARCH_STAFF_ROLES);
        List<Map<String, Object>> complaints = repository.searchComplaints(sid, isStaff ? null : actor.unitId(), like);
        return Map.of("notices", notices, "rules", rules, "complaints", complaints);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> importMigrationBatch(Map<String, Object> body) {
        TenantContext.requireAnyRole(MIGRATION_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        List<?> rows = payload.get("rows") instanceof List<?> rawRows ? rawRows : List.of();
        return repository.insertMigrationBatch(
            UUID.randomUUID(),
            sid,
            DbSupport.strOrDefault(payload.get("entityType"), "UNITS"),
            DbSupport.strOrDefault(payload.get("fileName"), "import.csv"),
            rows,
            TenantContext.requireActor().fullName()
        );
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> rollbackMigration(String batchId) {
        TenantContext.requireAnyRole(MIGRATION_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        repository.rollbackMigrationBatch(DbSupport.requireUuid(batchId, "batchId"), sid);
        return Map.of("rolledBack", true, ApiConstants.KEY_ID, batchId);
    }

    public Map<String, Object> triageComplaint(Map<String, Object> body) {
        TenantContext.requireActor();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String text = (DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "")
            + " " + DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), "")).toLowerCase();
        String category = "GENERAL";
        TriagePriority priority = TriagePriority.MEDIUM;
        String assignedRole = ApiConstants.ROLE_FACILITY_MANAGER;
        if (containsAny(text, "leak", "water", "pipe", "plumb")) {
            category = "PLUMBING";
        } else if (containsAny(text, "power", "light", "wire", "trip")) {
            category = "ELECTRICAL";
        } else if (containsAny(text, "lift", "elevator")) {
            category = "ELEVATOR";
            priority = TriagePriority.HIGH;
        } else if (containsAny(text, "gate", "security", "cctv")) {
            category = "SECURITY";
            assignedRole = ApiConstants.ROLE_SECURITY_SUPERVISOR;
        }
        if (containsAny(text, "fire", "spark", "trapped", "flood")) {
            priority = TriagePriority.CRITICAL;
        }
        return Map.of(
            ApiConstants.KEY_CATEGORY, category,
            "priority", priority.name(),
            "suggestedRole", assignedRole,
            "engine", "DETERMINISTIC_RULES_V1"
        );
    }

    public Map<String, Object> draftNotice(Map<String, Object> body) {
        TenantContext.requireActor();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String topic = DbSupport.strOrDefault(payload.get("topic"), "Scheduled Maintenance");
        String window = DbSupport.strOrDefault(payload.get("window"), "tomorrow between 10:00 AM and 1:00 PM");
        String title = "Important Notice: " + topic;
        String draft = "Dear Residents,\n\nPlease be informed regarding " + topic + " scheduled " + window
            + ". Management Committee and Facility Team are coordinating to minimize inconvenience.\n\n"
            + "Thank you for your cooperation.\nManaging Committee";
        return Map.of(ApiConstants.KEY_TITLE, title, "content", draft, "engine", "TEMPLATE_ENGINE_V1");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAutomationRules() {
        UUID sid = TenantContext.requireSocietyId();
        List<Map<String, Object>> flagRows = featureFlagService.listFlags(sid);
        return List.of(
            Map.of(ApiConstants.KEY_ID, "auto-sla-escalation", ApiConstants.KEY_NAME, "Auto-escalate CRITICAL complaints after 4h", KEY_ENABLED, true, "flagsCount", flagRows.size()),
            Map.of(ApiConstants.KEY_ID, "auto-noc-dues-guard", ApiConstants.KEY_NAME, "Block NOC approval when unit has overdue bills", KEY_ENABLED, true),
            Map.of(ApiConstants.KEY_ID, "auto-gl-posting", ApiConstants.KEY_NAME, "Post balanced GL journal automatically on payment receipt", KEY_ENABLED, true),
            Map.of(ApiConstants.KEY_ID, "auto-anpr-gate", ApiConstants.KEY_NAME, "Open entry boom barrier automatically for >=85% ANPR confidence registered vehicles", KEY_ENABLED, true)
        );
    }

    private static boolean containsAny(String text, String... tokens) {
        for (String token : tokens) {
            if (text.contains(token)) {
                return true;
            }
        }
        return false;
    }
}
