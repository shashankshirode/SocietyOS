package com.societyos.platform.application;

import com.societyos.platform.domain.PlatformEnums.OnboardingDraftStatus;
import com.societyos.platform.domain.PlatformEnums.TriagePriority;
import com.societyos.platform.infrastructure.PlatformRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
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
import java.util.Map;
import java.util.UUID;

/**
 * Application service for SuperAdmin Telemetry, Onboarding Provisioning, Feature Flags, Support Tickets,
 * DR Backups, Data Exports, Global Search, CSV Data Migration, and Deterministic Workflow Automation.
 *
 * <p>Provisioning ({@link #activateDraft}) and ticket/migration transitions lock target rows ({@code FOR UPDATE})
 * inside {@link Isolation#REPEATABLE_READ} to guarantee idempotent single-tenant creation and clean state transitions.
 */
@Service
public class PlatformIntelligenceService {

    private static final String KEY_ENABLED = "enabled";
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
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public PlatformIntelligenceService(
            PlatformRepository repository,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.repository = repository;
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

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createOnboardingDraft(Map<String, Object> body) {
        TenantContext.requirePlatformAdmin();
        Map<String, Object> payload = DbSupport.safeBody(body);
        return repository.insertOnboardingDraft(
            UUID.randomUUID(),
            DbSupport.strOrDefault(payload.get("societyName"), "New Society"),
            DbSupport.strOrDefault(payload.get("societyType"), "RESIDENTIAL_APARTMENT"),
            DbSupport.strOrDefault(payload.get("city"), "Pune"),
            DbSupport.strOrDefault(payload.get("state"), "Maharashtra"),
            DbSupport.str(payload.get("address")),
            DbSupport.intVal(payload.get("numberOfTowersWings"), 2),
            DbSupport.intVal(payload.get("approximateUnitCount"), 100),
            DbSupport.strOrDefault(payload.get("primaryContactName"), "President"),
            DbSupport.strOrDefault(payload.get("primaryContactMobile"), "+919000000010"),
            DbSupport.strOrDefault(payload.get("primaryContactEmail"), "contact@society.example"),
            DbSupport.strOrDefault(payload.get("initialAdminEmail"), "admin@society.example"),
            DbSupport.strOrDefault(payload.get("launchMode"), "FREE_LAUNCH"),
            DbSupport.strOrDefault(payload.get("defaultLanguage"), "en-IN"),
            DbSupport.strOrDefault(payload.get("enabledModuleTemplate"), "FULL_ENTERPRISE"),
            DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> activateDraft(String draftId) {
        TenantContext.requirePlatformAdmin();
        UUID id = DbSupport.requireUuid(draftId, "draftId");
        Map<String, Object> draft = repository.findOnboardingDraftOrThrow(id, true);
        if (OnboardingDraftStatus.ACTIVATED.name().equals(draft.get(ApiConstants.KEY_STATUS))) {
            throw SocietyOsException.conflict("Onboarding draft is already activated");
        }
        UUID societyId = UUID.randomUUID();
        String name = DbSupport.strOrDefault(draft.get("society_name"), "society");
        String slug = name.toLowerCase().replaceAll("[^a-z0-9]+", "-") + "-" + societyId.toString().substring(0, 4);
        repository.insertActivatedSociety(
            societyId, slug, name, draft.get("city"), draft.get("state"), draft.get("approximate_unit_count")
        );
        repository.markDraftActivated(id, societyId);
        return Map.of("activated", true, ApiConstants.KEY_SOCIETY_ID, societyId.toString(), "slug", slug);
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
