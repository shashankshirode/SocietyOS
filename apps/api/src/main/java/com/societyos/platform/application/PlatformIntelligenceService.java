package com.societyos.platform.application;

import com.societyos.auth.infrastructure.AuthRepository;
import com.societyos.platform.domain.PlatformEnums.BillingCycle;
import com.societyos.platform.domain.PlatformEnums.OnboardingDraftStatus;
import com.societyos.platform.domain.PlatformEnums.PackageTemplate;
import com.societyos.platform.domain.PlatformEnums.ServiceTier;
import com.societyos.platform.domain.PlatformEnums.SubscriptionStatus;
import com.societyos.platform.domain.PlatformEnums.TriagePriority;
import com.societyos.platform.infrastructure.PlatformRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.domain.UserRole;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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

    @Transactional
    public Map<String, Object> getSocietyDetail(String societyId) {
        UUID sid = repository.resolveSocietyId(societyId);
        TenantContext.assertSocietyAccess(sid);
        Map<String, Object> society = repository.findSocietyByIdOrThrow(sid);
        Map<String, Object> out = new LinkedHashMap<>(society);
        out.put("admins", repository.findSocietyAdmins(sid, ADMIN_LIST_ROLES));
        out.put("features", featureFlagService.listFlags(sid));
        out.put("entitlements", featureFlagService.getSocietyEntitlements(sid));
        out.put("subscription", ensureSubscriptionForSociety(sid, society));
        out.put("subscriptionEvents", repository.findSubscriptionEvents(sid));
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
        List<String> buildingNames = extractBuildingNames(payload);
        int plannedTowers = buildingNames.isEmpty()
            ? Math.clamp(DbSupport.intVal(payload.get("numberOfTowersWings"), 2), 1, 25)
            : Math.clamp(buildingNames.size(), 1, 25);
        return repository.insertOnboardingDraft(
            UUID.randomUUID(),
            societyName,
            DbSupport.strOrDefault(payload.get("societyType"), "RESIDENTIAL_APARTMENT"),
            city,
            state,
            DbSupport.str(payload.get("address")),
            plannedTowers,
            Math.max(1, DbSupport.intVal(payload.get("approximateUnitCount"), 100)),
            contactName,
            normalizedMobile,
            DbSupport.strOrDefault(payload.get("primaryContactEmail"), email),
            email,
            DbSupport.strOrDefault(payload.get("launchMode"), PackageTemplate.FREE_LAUNCH.planCode()),
            DbSupport.strOrDefault(payload.get("defaultLanguage"), "en-IN"),
            DbSupport.strOrDefault(payload.get("enabledModuleTemplate"), PackageTemplate.FULL_ENTERPRISE.name()),
            buildingNames,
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
        List<String> buildingNames = extractBuildingNames(payload);
        int plannedTowers = buildingNames.isEmpty()
            ? Math.clamp(DbSupport.intVal(payload.get("numberOfTowersWings"), 2), 1, 25)
            : Math.clamp(buildingNames.size(), 1, 25);
        return repository.insertOnboardingDraft(
            UUID.randomUUID(),
            DbSupport.strOrDefault(payload.get(KEY_SOCIETY_NAME), "New Society"),
            DbSupport.strOrDefault(payload.get("societyType"), "RESIDENTIAL_APARTMENT"),
            DbSupport.strOrDefault(payload.get(KEY_CITY), "Pune"),
            DbSupport.strOrDefault(payload.get(KEY_STATE), "Maharashtra"),
            DbSupport.str(payload.get("address")),
            plannedTowers,
            Math.max(1, DbSupport.intVal(payload.get("approximateUnitCount"), 100)),
            DbSupport.strOrDefault(payload.get(KEY_CONTACT_NAME), "President"),
            normalizedMobile,
            DbSupport.strOrDefault(payload.get("primaryContactEmail"), "contact@society.example"),
            DbSupport.strOrDefault(payload.get(KEY_ADMIN_EMAIL), "admin@society.example"),
            DbSupport.strOrDefault(payload.get("launchMode"), PackageTemplate.FREE_LAUNCH.planCode()),
            DbSupport.strOrDefault(payload.get("defaultLanguage"), "en-IN"),
            DbSupport.strOrDefault(payload.get("enabledModuleTemplate"), PackageTemplate.FULL_ENTERPRISE.name()),
            buildingNames,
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

        List<String> customBuildingNames = repository.parseStringList(draft.get("building_names_json"));
        int towersCreated = repository.seedDefaultTowers(
            societyId,
            DbSupport.intVal(draft.get("number_of_towers_wings"), 2),
            customBuildingNames
        );
        int glAccountsSeeded = repository.seedDefaultChartAndChargeHeads(societyId);

        UUID actorUserId = TenantContext.requireActor().userId();
        for (var entry : featureFlagService.resolveFlagsForTier(template.catalogTier()).entrySet()) {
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
        repository.ensureSocietySubscription(
            societyId,
            template.planCode(),
            DbSupport.intVal(draft.get("approximate_unit_count"), 100) + 50,
            defaultMonthlyFeeForPlan(template)
        );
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
            for (var entry : featureFlagService.resolveFlagsForTier(tpl.catalogTier()).entrySet()) {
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

    @Transactional
    public Map<String, Object> getSocietySubscription(String societyId) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        Map<String, Object> society = repository.findSocietyByIdOrThrow(sid);
        Map<String, Object> subscription = ensureSubscriptionForSociety(sid, society);
        return Map.of(
            "subscription", subscription,
            "events", repository.findSubscriptionEvents(sid),
            "entitlements", featureFlagService.getSocietyEntitlements(sid)
        );
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateSocietySubscription(String societyId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        Map<String, Object> society = repository.findSocietyByIdOrThrow(sid);
        Map<String, Object> current = ensureSubscriptionForSociety(sid, society);

        String prevPlan = DbSupport.str(current.get("plan_code"));
        String prevStatus = DbSupport.str(current.get("subscription_status"));
        PackageTemplate nextTemplate = payload.containsKey("planCode")
            ? PackageTemplate.fromRaw(DbSupport.str(payload.get("planCode")))
            : PackageTemplate.fromRaw(prevPlan);

        SubscriptionStatus nextStatus = payload.containsKey("subscriptionStatus")
            ? SubscriptionStatus.fromRawOrDefault(DbSupport.str(payload.get("subscriptionStatus")), SubscriptionStatus.ACTIVE)
            : SubscriptionStatus.fromRawOrDefault(prevStatus, SubscriptionStatus.ACTIVE);
        BillingCycle nextCycle = BillingCycle.fromRawOrDefault(
            DbSupport.str(payload.get("billingCycle")),
            BillingCycle.fromRawOrDefault(DbSupport.str(current.get("billing_cycle")), BillingCycle.ANNUAL)
        );
        ServiceTier nextTier = ServiceTier.fromRawOrDefault(
            DbSupport.str(payload.get("serviceTier")),
            ServiceTier.fromRawOrDefault(DbSupport.str(current.get("service_tier")), ServiceTier.STANDARD)
        );
        BigDecimal nextFee = parseNonNegativeDecimal(
            payload.get("monthlyFeeInr"),
            parseNonNegativeDecimal(current.get("monthly_fee_inr"), defaultMonthlyFeeForPlan(nextTemplate))
        );
        int nextQuota = payload.containsKey("maxUnitsQuota")
            ? Math.max(1, DbSupport.intVal(payload.get("maxUnitsQuota"), 100))
            : DbSupport.intVal(current.get("max_units_quota"), 250);
        boolean nextAutoRenew = payload.containsKey("autoRenew")
            ? DbSupport.boolVal(payload.get("autoRenew"), true)
            : DbSupport.boolVal(current.get("auto_renew"), true);

        LocalDate existingEnd = DbSupport.parseLocalDateOrDefault(current.get("current_period_end"), LocalDate.now().plusYears(1));
        LocalDate nextPeriodEnd = DbSupport.parseLocalDateOrDefault(payload.get("currentPeriodEnd"), existingEnd);
        String nextNotes = payload.containsKey(ApiConstants.KEY_NOTES)
            ? DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
            : DbSupport.str(current.get("notes"));

        if (payload.containsKey("publiclyDiscoverable") || payload.containsKey("verified") || payload.containsKey("planCode")) {
            Boolean discoverable = payload.containsKey("publiclyDiscoverable")
                ? DbSupport.boolVal(payload.get("publiclyDiscoverable"), true)
                : null;
            repository.updateSocietyDetails(sid, null, null, null, null, null, null, null, null, discoverable, nextTemplate.planCode());
        }

        List<String> cancelledMods = repository.parseStringList(current.get("cancelled_modules_json"));
        List<String> suspendedMods = repository.parseStringList(current.get("suspended_modules_json"));
        Map<String, Object> updated = repository.updateSocietySubscription(
            sid,
            nextTemplate.planCode(),
            nextStatus.name(),
            nextCycle.name(),
            nextTier.name(),
            nextFee,
            nextQuota,
            nextAutoRenew,
            nextPeriodEnd,
            DbSupport.str(current.get("scheduled_cancel_mode")),
            DbSupport.parseLocalDateOrDefault(current.get("scheduled_cancel_at"), null),
            cancelledMods,
            suspendedMods,
            DbSupport.str(current.get("cancellation_reason")),
            DbSupport.str(current.get("cancelled_by")),
            null,
            nextNotes
        );

        String reason = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_REASON), "Updated subscription terms");
        repository.insertSubscriptionEvent(
            sid,
            UUID.fromString(updated.get(ApiConstants.KEY_ID).toString()),
            "PLAN_UPDATED",
            prevStatus,
            nextStatus.name(),
            prevPlan,
            nextTemplate.planCode(),
            List.of(),
            "IMMEDIATE",
            reason,
            TenantContext.requireActor().fullName()
        );
        return getSocietySubscription(sid.toString());
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> partialCancelSubscription(String societyId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String reason = requireNonBlank(payload.get(ApiConstants.KEY_REASON), "Cancellation reason is required");
        String effectiveMode = "END_OF_PERIOD".equalsIgnoreCase(DbSupport.str(payload.get("effectiveMode")))
            ? "END_OF_PERIOD"
            : "IMMEDIATE";

        List<String> requestedModules = extractModuleList(payload.get("moduleKeys"));
        String targetPlanRaw = DbSupport.str(payload.get("targetPlanCode"));
        if (requestedModules.isEmpty() && (targetPlanRaw == null || targetPlanRaw.isBlank())) {
            throw SocietyOsException.badRequest(
                "PARTIAL_CANCEL_SELECTION_REQUIRED",
                "Select at least one service/module to cancel or specify a downgrade package"
            );
        }

        Map<String, Object> society = repository.findSocietyByIdOrThrow(sid);
        Map<String, Object> current = ensureSubscriptionForSociety(sid, society);
        String prevStatus = DbSupport.str(current.get("subscription_status"));
        String prevPlan = DbSupport.str(current.get("plan_code"));
        UUID actorId = TenantContext.requireActor().userId();
        String actorName = TenantContext.requireActor().fullName();

        PackageTemplate nextTemplate = (targetPlanRaw != null && !targetPlanRaw.isBlank())
            ? PackageTemplate.fromRaw(targetPlanRaw)
            : PackageTemplate.fromRaw(prevPlan);

        Set<String> mergedCancelled = new LinkedHashSet<>(repository.parseStringList(current.get("cancelled_modules_json")));
        mergedCancelled.addAll(requestedModules);

        if ("IMMEDIATE".equals(effectiveMode)) {
            if (targetPlanRaw != null && !targetPlanRaw.isBlank()) {
                repository.updateSocietyDetails(sid, null, null, null, null, null, null, null, null, null, nextTemplate.planCode());
                for (var entry : nextTemplate.resolveFlagMap().entrySet()) {
                    featureFlagService.upsertFlag(sid, entry.getKey(), entry.getValue(), "MODULE", "Partial cancel downgrade: " + reason, actorId);
                    if (!Boolean.TRUE.equals(entry.getValue())) {
                        mergedCancelled.add(entry.getKey());
                    }
                }
            }
            for (String key : requestedModules) {
                featureFlagService.upsertFlag(sid, key, false, "MODULE", "Partially cancelled: " + reason, actorId);
            }
        }

        LocalDate periodEnd = DbSupport.parseLocalDateOrDefault(current.get("current_period_end"), LocalDate.now().plusYears(1));
        BigDecimal nextFee = payload.containsKey("adjustedMonthlyFeeInr")
            ? parseNonNegativeDecimal(payload.get("adjustedMonthlyFeeInr"), defaultMonthlyFeeForPlan(nextTemplate))
            : parseNonNegativeDecimal(current.get("monthly_fee_inr"), defaultMonthlyFeeForPlan(nextTemplate));

        Map<String, Object> updated = repository.updateSocietySubscription(
            sid,
            "IMMEDIATE".equals(effectiveMode) ? nextTemplate.planCode() : prevPlan,
            SubscriptionStatus.PARTIAL_CANCEL.name(),
            DbSupport.strOrDefault(current.get("billing_cycle"), BillingCycle.ANNUAL.name()),
            DbSupport.strOrDefault(current.get("service_tier"), ServiceTier.STANDARD.name()),
            nextFee,
            DbSupport.intVal(current.get("max_units_quota"), 250),
            DbSupport.boolVal(current.get("auto_renew"), true),
            periodEnd,
            "END_OF_PERIOD".equals(effectiveMode) ? "PARTIAL" : DbSupport.str(current.get("scheduled_cancel_mode")),
            "END_OF_PERIOD".equals(effectiveMode) ? periodEnd : null,
            new ArrayList<>(mergedCancelled),
            repository.parseStringList(current.get("suspended_modules_json")),
            reason,
            actorName,
            Instant.now(),
            DbSupport.str(current.get("notes"))
        );

        repository.insertSubscriptionEvent(
            sid,
            UUID.fromString(updated.get(ApiConstants.KEY_ID).toString()),
            "PARTIAL_CANCEL",
            prevStatus,
            SubscriptionStatus.PARTIAL_CANCEL.name(),
            prevPlan,
            nextTemplate.planCode(),
            requestedModules,
            effectiveMode,
            reason,
            actorName
        );
        auditService.record(sid, "SUBSCRIPTION_PARTIAL_CANCEL", "SOCIETY_SUBSCRIPTION", sid.toString(),
            "Partial cancellation (" + effectiveMode + "): " + reason, Map.of("modules", requestedModules));
        return getSocietySubscription(sid.toString());
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> cancelSubscription(String societyId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String reason = requireNonBlank(payload.get(ApiConstants.KEY_REASON), "Cancellation reason is required");
        String effectiveMode = "END_OF_PERIOD".equalsIgnoreCase(DbSupport.str(payload.get("effectiveMode")))
            ? "END_OF_PERIOD"
            : "IMMEDIATE";
        boolean suspendPortals = DbSupport.boolVal(payload.get("suspendSocietyPortal"), false);

        Map<String, Object> society = repository.findSocietyByIdOrThrow(sid);
        Map<String, Object> current = ensureSubscriptionForSociety(sid, society);
        String prevStatus = DbSupport.str(current.get("subscription_status"));
        String prevPlan = DbSupport.str(current.get("plan_code"));
        String actorName = TenantContext.requireActor().fullName();
        UUID actorId = TenantContext.requireActor().userId();

        SubscriptionStatus nextStatus = "END_OF_PERIOD".equals(effectiveMode)
            ? SubscriptionStatus.CANCEL_SCHEDULED
            : SubscriptionStatus.CANCELLED;

        List<String> affectedKeys = new ArrayList<>();
        if ("IMMEDIATE".equals(effectiveMode)) {
            for (FeatureCatalog item : FeatureCatalog.values()) {
                featureFlagService.upsertFlag(sid, item.flagKey(), false, item.category().name(), "Full subscription cancelled: " + reason, actorId);
                affectedKeys.add(item.flagKey());
            }
            if (suspendPortals) {
                repository.updateSocietyStatus(sid, "SUSPENDED");
            }
        }

        LocalDate periodEnd = DbSupport.parseLocalDateOrDefault(current.get("current_period_end"), LocalDate.now().plusYears(1));
        Map<String, Object> updated = repository.updateSocietySubscription(
            sid,
            prevPlan,
            nextStatus.name(),
            DbSupport.strOrDefault(current.get("billing_cycle"), BillingCycle.ANNUAL.name()),
            DbSupport.strOrDefault(current.get("service_tier"), ServiceTier.STANDARD.name()),
            "IMMEDIATE".equals(effectiveMode) ? BigDecimal.ZERO : parseNonNegativeDecimal(current.get("monthly_fee_inr"), BigDecimal.ZERO),
            DbSupport.intVal(current.get("max_units_quota"), 250),
            false,
            periodEnd,
            "END_OF_PERIOD".equals(effectiveMode) ? "FULL" : null,
            "END_OF_PERIOD".equals(effectiveMode) ? periodEnd : null,
            affectedKeys.isEmpty() ? repository.parseStringList(current.get("cancelled_modules_json")) : affectedKeys,
            repository.parseStringList(current.get("suspended_modules_json")),
            reason,
            actorName,
            Instant.now(),
            DbSupport.str(current.get("notes"))
        );

        repository.insertSubscriptionEvent(
            sid,
            UUID.fromString(updated.get(ApiConstants.KEY_ID).toString()),
            "END_OF_PERIOD".equals(effectiveMode) ? "CANCEL_SCHEDULED" : "FULL_CANCEL",
            prevStatus,
            nextStatus.name(),
            prevPlan,
            prevPlan,
            affectedKeys,
            effectiveMode,
            reason,
            actorName
        );
        auditService.record(sid, "SUBSCRIPTION_CANCELLED", "SOCIETY_SUBSCRIPTION", sid.toString(),
            "Subscription cancellation (" + effectiveMode + "): " + reason, Map.of("suspendPortals", suspendPortals));
        return getSocietySubscription(sid.toString());
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> reactivateSubscription(String societyId, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        UUID sid = repository.resolveSocietyId(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        Map<String, Object> society = repository.findSocietyByIdOrThrow(sid);
        Map<String, Object> current = ensureSubscriptionForSociety(sid, society);

        String prevStatus = DbSupport.str(current.get("subscription_status"));
        String prevPlan = DbSupport.str(current.get("plan_code"));
        PackageTemplate nextTemplate = payload.containsKey("planCode")
            ? PackageTemplate.fromRaw(DbSupport.str(payload.get("planCode")))
            : PackageTemplate.fromRaw(prevPlan);
        boolean restoreModules = DbSupport.boolVal(payload.get("restorePackageModules"), true);
        String reason = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_REASON), "Subscription & services reactivated by Product Owner");
        String actorName = TenantContext.requireActor().fullName();
        UUID actorId = TenantContext.requireActor().userId();

        repository.updateSocietyStatus(sid, ApiConstants.STATUS_ACTIVE);
        repository.updateSocietyDetails(sid, null, null, null, null, null, null, null, null, null, nextTemplate.planCode());
        if (restoreModules) {
            for (var entry : nextTemplate.resolveFlagMap().entrySet()) {
                featureFlagService.upsertFlag(sid, entry.getKey(), entry.getValue(), "MODULE", "Restored on subscription reactivation", actorId);
            }
        }

        LocalDate currentEnd = DbSupport.parseLocalDateOrDefault(current.get("current_period_end"), LocalDate.now().plusYears(1));
        LocalDate nextEnd = currentEnd.isBefore(LocalDate.now()) ? LocalDate.now().plusYears(1) : currentEnd;

        Map<String, Object> updated = repository.updateSocietySubscription(
            sid,
            nextTemplate.planCode(),
            SubscriptionStatus.ACTIVE.name(),
            DbSupport.strOrDefault(current.get("billing_cycle"), BillingCycle.ANNUAL.name()),
            DbSupport.strOrDefault(current.get("service_tier"), ServiceTier.STANDARD.name()),
            parseNonNegativeDecimal(payload.get("monthlyFeeInr"), defaultMonthlyFeeForPlan(nextTemplate)),
            DbSupport.intVal(current.get("max_units_quota"), 250),
            true,
            nextEnd,
            null,
            null,
            List.of(),
            List.of(),
            null,
            null,
            null,
            DbSupport.str(current.get("notes"))
        );

        repository.insertSubscriptionEvent(
            sid,
            UUID.fromString(updated.get(ApiConstants.KEY_ID).toString()),
            "REACTIVATED",
            prevStatus,
            SubscriptionStatus.ACTIVE.name(),
            prevPlan,
            nextTemplate.planCode(),
            List.of(),
            "IMMEDIATE",
            reason,
            actorName
        );
        auditService.record(sid, "SUBSCRIPTION_REACTIVATED", "SOCIETY_SUBSCRIPTION", sid.toString(),
            "Reactivated subscription on " + nextTemplate.planCode(), Map.of());
        return getSocietySubscription(sid.toString());
    }

    private Map<String, Object> ensureSubscriptionForSociety(UUID sid, Map<String, Object> society) {
        Map<String, Object> existing = repository.findSocietySubscriptionOrNull(sid);
        if (existing != null) {
            return repository.enrichSubscriptionRow(existing);
        }
        PackageTemplate tpl = PackageTemplate.fromRaw(DbSupport.str(society.get("plan_code")));
        int units = DbSupport.intVal(society.get("total_units"), 100);
        Map<String, Object> created = repository.ensureSocietySubscription(
            sid, tpl.planCode(), units + 50, defaultMonthlyFeeForPlan(tpl)
        );
        return repository.enrichSubscriptionRow(created);
    }

    private static BigDecimal defaultMonthlyFeeForPlan(PackageTemplate template) {
        return switch (template) {
            case FREE_LAUNCH -> BigDecimal.ZERO;
            case STARTER -> BigDecimal.valueOf(999);
            case GROWTH -> BigDecimal.valueOf(2499);
            case PRO -> BigDecimal.valueOf(4999);
            case FULL_ENTERPRISE -> BigDecimal.valueOf(9999);
        };
    }

    private static BigDecimal parseNonNegativeDecimal(Object raw, BigDecimal fallback) {
        if (raw == null || raw.toString().isBlank()) {
            return fallback;
        }
        try {
            BigDecimal val = new BigDecimal(raw.toString().trim());
            return val.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : val;
        } catch (NumberFormatException _) {
            return fallback;
        }
    }

    private static List<String> extractModuleList(Object raw) {
        if (!(raw instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object item : list) {
            if (item != null && !item.toString().isBlank()) {
                out.add(item.toString().trim());
            }
        }
        return out;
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
    public List<Map<String, Object>> listFeatureCatalog() {
        TenantContext.requirePlatformAdmin();
        return featureFlagService.listCatalogFeatures();
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> saveFeatureCatalogItem(String existingFlagKey, Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String key = existingFlagKey != null && !existingFlagKey.isBlank()
            ? existingFlagKey
            : DbSupport.str(payload.get("flagKey"));
        String title = DbSupport.strOrDefault(payload.get("title"), "");
        String description = DbSupport.strOrDefault(payload.get("description"), "");
        String category = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "MODULE");
        String minimumTier = DbSupport.strOrDefault(payload.get("minimumTier"), "STARTER");
        boolean syncExisting = DbSupport.boolVal(payload.get("syncExistingSocieties"), false);
        List<String> aliases = extractModuleList(payload.get("clientAliases"));
        return featureFlagService.upsertCatalogFeature(
            key,
            title,
            description,
            category,
            minimumTier,
            aliases,
            syncExisting,
            TenantContext.requireActor().userId()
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

    @Transactional(readOnly = true)
    public Map<String, Object> getSupportTicket(String ticketId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID id = DbSupport.requireUuid(ticketId, "ticketId");
        Map<String, Object> ticket = repository.findSupportTicketOrThrow(id, false);
        assertTicketAccess(actor, ticket);
        return ticket;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createSupportTicket(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        if (!actor.platformAdmin()) {
            TenantContext.requireAnyRole(
                ApiConstants.ROLE_SOCIETY_ADMIN,
                ApiConstants.ROLE_SECRETARY,
                ApiConstants.ROLE_CHAIRPERSON,
                ApiConstants.ROLE_TREASURER,
                ApiConstants.ROLE_FACILITY_MANAGER
            );
        }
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
        String subject = DbSupport.strOrDefault(payload.get("subject"), "Support Assistance Request").trim();
        String issueType = DbSupport.strOrDefault(payload.get("issueType"), "ESCALATION").toUpperCase(Locale.ROOT);
        String description = DbSupport.strOrDefault(payload.get("description"), subject);
        String stepsToReproduce = DbSupport.str(payload.get("stepsToReproduce"));
        String moduleArea = DbSupport.strOrDefault(payload.get("moduleArea"), "GENERAL").toUpperCase(Locale.ROOT);
        String environmentInfo = DbSupport.str(payload.get("environmentInfo"));
        List<Map<String, Object>> evidences = sanitizeEvidences(payload.get("evidences"), actor.fullName());
        List<Map<String, Object>> initialComments = new ArrayList<>();
        initialComments.add(Map.of(
            "id", UUID.randomUUID().toString(),
            "authorName", actor.fullName(),
            "authorRole", actor.activeRole() != null ? actor.activeRole() : "SOCIETY_ADMIN",
            "message", "Ticket raised: " + subject,
            "createdAt", Instant.now().toString()
        ));
        return repository.insertSupportTicket(
            UUID.randomUUID(),
            "SUP-" + (10000 + (Math.abs((int) (System.currentTimeMillis() % 89999)))),
            sid,
            sname,
            actor.userId(),
            actor.fullName(),
            subject,
            issueType,
            description,
            stepsToReproduce,
            moduleArea,
            environmentInfo,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), issueType),
            DbSupport.strOrDefault(payload.get("priority"), "HIGH").toUpperCase(Locale.ROOT),
            evidences,
            initialComments
        );
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> addSupportTicketComment(String ticketId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID id = DbSupport.requireUuid(ticketId, "ticketId");
        Map<String, Object> ticket = repository.findSupportTicketOrThrow(id, true);
        assertTicketAccess(actor, ticket);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String message = requireNonBlank(payload.get("message"), "Comment message is required");
        List<Map<String, Object>> comments = new ArrayList<>(repository.parseMapList(ticket.get("comments_json")));
        comments.add(Map.of(
            "id", UUID.randomUUID().toString(),
            "authorName", actor.fullName(),
            "authorRole", actor.platformAdmin() ? ApiConstants.ROLE_SUPER_ADMIN : (actor.activeRole() != null ? actor.activeRole() : "SOCIETY_ADMIN"),
            "message", message,
            "createdAt", Instant.now().toString()
        ));
        return repository.updateTicketComments(id, comments);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> addSupportTicketEvidences(String ticketId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID id = DbSupport.requireUuid(ticketId, "ticketId");
        Map<String, Object> ticket = repository.findSupportTicketOrThrow(id, true);
        assertTicketAccess(actor, ticket);
        Map<String, Object> payload = DbSupport.safeBody(body);
        List<Map<String, Object>> incoming = sanitizeEvidences(payload.get("evidences"), actor.fullName());
        if (incoming.isEmpty()) {
            throw SocietyOsException.badRequest("EVIDENCE_REQUIRED", "Provide at least one evidence attachment");
        }
        List<Map<String, Object>> existing = new ArrayList<>(repository.parseMapList(ticket.get("evidences_json")));
        if (existing.size() + incoming.size() > 8) {
            throw SocietyOsException.badRequest("TOO_MANY_EVIDENCES", "Maximum 8 evidence items per ticket");
        }
        existing.addAll(incoming);
        return repository.updateTicketEvidences(id, existing);
    }

    private static void assertTicketAccess(ActorPrincipal actor, Map<String, Object> ticket) {
        if (actor.platformAdmin()) {
            return;
        }
        UUID ticketSocietyId = DbSupport.tryParseUuid(DbSupport.str(ticket.get("society_id")));
        if (ticketSocietyId == null || actor.societyId() == null || !ticketSocietyId.equals(actor.societyId())) {
            throw SocietyOsException.forbidden("You can only access tickets raised by your society");
        }
    }

    private static List<String> extractBuildingNames(Map<String, Object> payload) {
        List<String> out = new ArrayList<>();
        Object rawList = payload.get("buildingNames");
        if (rawList instanceof List<?> items) {
            for (Object item : items) {
                if (item != null && !item.toString().trim().isEmpty()) {
                    out.add(item.toString().trim());
                }
            }
        }
        String rawText = DbSupport.str(payload.get("buildingNamesText"));
        if (rawText != null && !rawText.isBlank()) {
            for (String token : rawText.split("[,\\n]+")) {
                String clean = token.trim();
                if (!clean.isEmpty() && !out.contains(clean)) {
                    out.add(clean);
                }
            }
        }
        return out;
    }

    private static List<Map<String, Object>> sanitizeEvidences(Object raw, String actorName) {
        if (!(raw instanceof List<?> items)) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : items) {
            if (out.size() >= 6) {
                break;
            }
            if (!(item instanceof Map<?, ?> m)) {
                continue;
            }
            String fileName = DbSupport.strOrDefault(m.get("fileName"), "evidence-" + (out.size() + 1));
            String mimeType = DbSupport.strOrDefault(m.get("mimeType"), "application/octet-stream");
            String dataUri = DbSupport.str(m.get("dataUri"));
            if (dataUri != null && dataUri.length() > 1_600_000) {
                throw SocietyOsException.badRequest("EVIDENCE_TOO_LARGE", "Evidence attachment " + fileName + " exceeds 1.2 MB limit");
            }
            Map<String, Object> clean = new LinkedHashMap<>();
            clean.put("id", UUID.randomUUID().toString());
            clean.put("fileName", fileName);
            clean.put("mimeType", mimeType);
            clean.put("sizeBytes", DbSupport.intVal(m.get("sizeBytes"), 0));
            clean.put("caption", DbSupport.str(m.get("caption")));
            clean.put("dataUri", dataUri);
            clean.put("uploadedBy", actorName);
            clean.put("uploadedAt", Instant.now().toString());
            out.add(clean);
        }
        return out;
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
