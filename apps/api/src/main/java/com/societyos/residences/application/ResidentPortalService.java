package com.societyos.residences.application;

import com.societyos.accounting.domain.AccountingEnums.BillStatus;
import com.societyos.residences.domain.ResidenceEnums.OccupancyKind;
import com.societyos.residences.domain.ResidenceEnums.RequestStatus;
import com.societyos.residences.infrastructure.ResidenceAccessRepository;
import com.societyos.residences.infrastructure.ResidentPortalRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Application service aggregating the resident home dashboard, multi-home context switching,
 * notifications inbox, app settings, contextual insights, and membership onboarding steps.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class ResidentPortalService {

    private static final String DEFAULT_CITY = "Bengaluru";
    private static final String DEFAULT_SOCIETY_FALLBACK = "Society";
    private static final String KEY_HOME_CONTEXT_ID = "homeContextId";
    private static final String KEY_ICON_NAME = "iconName";
    private static final String KEY_URGENCY = "urgency";
    private static final String KEY_LABEL = "label";
    private static final String KEY_PRIORITY = "priority";
    private static final String KEY_AREA_ID = "areaId";
    private static final String KEY_SOCIETY_NAME = "societyName";
    private static final String KEY_IS_CURRENT = "isCurrent";
    private static final String KEY_UNREAD_COUNT = "unreadCount";
    private static final String KEY_STEP_ID = "stepId";
    private static final String VAL_NORMAL = "normal";

    private final ResidentPortalRepository portalRepository;
    private final ResidenceAccessRepository accessRepository;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;

    public ResidentPortalService(
            ResidentPortalRepository portalRepository,
            ResidenceAccessRepository accessRepository,
            TenantScopeSupport tenantScope,
            AuditService auditService) {
        this.portalRepository = portalRepository;
        this.accessRepository = accessRepository;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
    }

    public Map<String, Object> getMe() {
        ActorPrincipal actor = TenantContext.requireActor();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, actor.userId().toString());
        out.put(ApiConstants.KEY_USER_ID, actor.userId().toString());
        out.put(ApiConstants.KEY_NAME, actor.fullName());
        out.put("fullName", actor.fullName());
        out.put("mobile", actor.phoneE164());
        out.put("email", actor.email());
        out.put(ApiConstants.KEY_ROLE, actor.activeRole());
        out.put(ApiConstants.KEY_SOCIETY_ID, actor.societyId() != null ? actor.societyId().toString() : null);
        out.put(KEY_SOCIETY_NAME, actor.societyName());
        out.put(ApiConstants.KEY_UNIT_ID, actor.unitId() != null ? actor.unitId().toString() : null);
        out.put(ApiConstants.KEY_UNIT_LABEL, actor.unitLabel());
        return out;
    }

    public List<Map<String, Object>> getHomeContexts() {
        return portalRepository.buildHomeContexts(TenantContext.requireActor());
    }

    public Map<String, Object> getActiveHomeContext() {
        ActorPrincipal actor = TenantContext.requireActor();
        var contexts = portalRepository.buildHomeContexts(actor);
        Map<String, Object> active = contexts.stream()
            .filter(c -> Boolean.TRUE.equals(c.get(KEY_IS_CURRENT)))
            .findFirst()
            .orElse(contexts.isEmpty() ? fallbackActiveContext(actor) : contexts.getFirst());
        return toActiveContext(actor, active);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> switchActiveHomeContext(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        String targetContextId = DbSupport.str(DbSupport.safeBody(body).get(KEY_HOME_CONTEXT_ID));
        var contexts = portalRepository.buildHomeContexts(actor);
        Map<String, Object> matched = contexts.stream()
            .filter(c -> Objects.equals(DbSupport.str(c.get(KEY_HOME_CONTEXT_ID)), targetContextId)
                || Objects.equals(DbSupport.str(c.get(ApiConstants.KEY_UNIT_ID)), targetContextId))
            .findFirst()
            .orElse(contexts.isEmpty() ? fallbackActiveContext(actor) : contexts.getFirst());
        for (var c : contexts) {
            c.put(KEY_IS_CURRENT, Objects.equals(c.get(KEY_HOME_CONTEXT_ID), matched.get(KEY_HOME_CONTEXT_ID)));
        }
        UUID sid = DbSupport.tryParseUuid(DbSupport.str(matched.get(ApiConstants.KEY_SOCIETY_ID)));
        if (sid != null) {
            auditService.record(
                sid,
                AuditAction.HOME_CONTEXT_SWITCHED,
                AuditResourceType.USER_SESSION,
                actor.userId().toString(),
                "Switched home context",
                Map.of(KEY_HOME_CONTEXT_ID, DbSupport.str(matched.get(KEY_HOME_CONTEXT_ID)))
            );
        }
        return Map.of(
            "activeContext", toActiveContext(actor, matched),
            "availableContexts", contexts
        );
    }

    public Map<String, Object> getResidentDashboard() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID uid = actor.unitId();
        var societyOpt = portalRepository.findSocietyMeta(sid);
        String societyName = societyOpt.isEmpty()
            ? DbSupport.strOrDefault(actor.societyName(), DEFAULT_SOCIETY_FALLBACK)
            : DbSupport.str(societyOpt.get().get(ApiConstants.KEY_NAME));
        String city = societyOpt.isEmpty()
            ? DEFAULT_CITY
            : DbSupport.strOrDefault(societyOpt.get().get("city"), DEFAULT_CITY);

        var bills = portalRepository.listRecentBills(sid, uid);
        BigDecimal totalOutstanding = bills.stream()
            .filter(b -> !BillStatus.PAID.name().equalsIgnoreCase(DbSupport.str(b.get(ApiConstants.KEY_STATUS))))
            .map(b -> DbSupport.dec(b.get("balance_amount")))
            .reduce(BigDecimal.ZERO, (a, b) -> a.add(b));

        Map<String, Object> maintenancePayment = buildMaintenanceSummary(bills, totalOutstanding);
        var visitors = portalRepository.fetchRecentVisitors(sid, uid);
        Map<String, Object> complaintProgress = portalRepository.fetchLatestComplaintProgress(sid, uid);
        var notices = portalRepository.fetchRecentNotices(sid);
        var docs = portalRepository.fetchRecentDocuments(sid, uid);
        var facilities = portalRepository.fetchAmenityCards(sid);
        int unreadNotifications = portalRepository.countUnreadNotifications(actor.userId(), sid);

        List<Map<String, Object>> reminders = buildReminders(totalOutstanding);
        List<Map<String, Object>> activities = buildActivityTimeline(visitors);

        Map<String, Object> dashboard = new LinkedHashMap<>();
        dashboard.put("contextKey", sid + ":" + (uid != null ? uid : "society"));
        dashboard.put("residentName", actor.fullName());
        dashboard.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL));
        dashboard.put(KEY_SOCIETY_NAME, societyName);
        dashboard.put("roleLabel", actor.activeRole().replace("_", " "));
        dashboard.put("unreadNoticeCount", notices.size() + unreadNotifications);
        dashboard.put("pendingActionCount", reminders.size() + (totalOutstanding.compareTo(BigDecimal.ZERO) > 0 ? 1 : 0));
        dashboard.put("reminders", reminders);
        dashboard.put("priorityActions", buildPriorityActions(totalOutstanding));
        dashboard.put("visitorTimeline", visitors);
        dashboard.put("maintenancePayment", maintenancePayment);
        if (complaintProgress != null) {
            dashboard.put("complaintProgress", complaintProgress);
        }
        dashboard.put("departmentChats", List.of(
            Map.of(ApiConstants.KEY_ID, "society-gv-securityGate", KEY_LABEL, "Security Gate", KEY_UNREAD_COUNT, 0, KEY_ICON_NAME, "shield-checkmark-outline"),
            Map.of(ApiConstants.KEY_ID, "society-gv-facilityHelpdesk", KEY_LABEL, "Facility Desk", KEY_UNREAD_COUNT, 0, KEY_ICON_NAME, "build-outline"),
            Map.of(ApiConstants.KEY_ID, "society-gv-accounts", KEY_LABEL, "Accounts", KEY_UNREAD_COUNT, 0, KEY_ICON_NAME, "receipt-outline")
        ));
        dashboard.put("notices", notices);
        dashboard.put("documents", docs);
        dashboard.put("amenities", facilities);
        dashboard.put("emergencyActions", List.of(
            Map.of(ApiConstants.KEY_ID, "sos", KEY_LABEL, "SOS Emergency", KEY_ICON_NAME, "alert-circle-outline"),
            Map.of(ApiConstants.KEY_ID, "medical", KEY_LABEL, "Medical Alert", KEY_ICON_NAME, "medkit-outline"),
            Map.of(ApiConstants.KEY_ID, "security", KEY_LABEL, "Security Call", KEY_ICON_NAME, "shield-outline")
        ));
        dashboard.put("communityServices", List.of(
            Map.of(ApiConstants.KEY_ID, "srv-plumber", KEY_LABEL, "Verified Plumber", KEY_ICON_NAME, "water-outline", "societyVerified", true, "availabilityLabel", "Available today"),
            Map.of(ApiConstants.KEY_ID, "srv-elec", KEY_LABEL, "Verified Electrician", KEY_ICON_NAME, "flash-outline", "societyVerified", true, "availabilityLabel", "On call")
        ));
        dashboard.put("activities", activities);
        dashboard.put("residenceDetails", Map.of(
            "city", city,
            "familyMembers", List.of(),
            "tenants", List.of(),
            "parking", List.of(),
            "featureFlags", List.of("VISITOR_PASSES", "BILLING", "GOVERNANCE", "EMERGENCY"),
            "localAdvisorySummary", "All campus systems and gates operational."
        ));
        return dashboard;
    }

    public List<Map<String, Object>> listMyNotifications() {
        ActorPrincipal actor = TenantContext.requireActor();
        return portalRepository.listUserNotifications(actor.userId(), actor.societyId());
    }

    public Map<String, Object> getNotificationsSummary() {
        ActorPrincipal actor = TenantContext.requireActor();
        return Map.of(KEY_UNREAD_COUNT, portalRepository.countUnreadNotifications(actor.userId(), null));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> markNotificationRead(String notificationId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID id = DbSupport.requireUuid(notificationId, "notificationId");
        portalRepository.markNotificationRead(id, actor.userId());
        return Map.of(ApiConstants.KEY_SUCCESS, true, "notificationId", notificationId);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> markAllNotificationsRead() {
        ActorPrincipal actor = TenantContext.requireActor();
        int count = portalRepository.markAllNotificationsRead(actor.userId());
        return Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_COUNT, count);
    }

    public Map<String, Object> getUserSettings() {
        ActorPrincipal actor = TenantContext.requireActor();
        return portalRepository.loadUserSettings(actor.userId()).orElseGet(this::defaultUserSettings);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateUserSettings(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        Map<String, Object> merged = new LinkedHashMap<>(
            portalRepository.loadUserSettings(actor.userId()).orElseGet(this::defaultUserSettings)
        );
        merged.putAll(DbSupport.safeBody(body));
        portalRepository.saveUserSettings(actor.userId(), merged);
        return merged;
    }

    public List<Map<String, Object>> listContextualInsights() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = actor.societyId();
        var dismissed = sid != null
            ? portalRepository.listDismissedInsightIds(actor.userId(), sid)
            : List.<String>of();
        List<Map<String, Object>> all = List.of(
            Map.of(ApiConstants.KEY_ID, "ins-fastag", ApiConstants.KEY_TITLE, "Link RFID / FASTag Sticker", ApiConstants.KEY_DESCRIPTION, "Enable touchless boom barrier entry at Main Gate.", ApiConstants.KEY_CATEGORY, "PARKING", KEY_PRIORITY, "MEDIUM", "actionRoute", "Parking"),
            Map.of(ApiConstants.KEY_ID, "ins-dues", ApiConstants.KEY_TITLE, "Review Monthly Maintenance Summary", ApiConstants.KEY_DESCRIPTION, "Check current dues and enable receipt archival.", ApiConstants.KEY_CATEGORY, "BILLING", KEY_PRIORITY, "HIGH", "actionRoute", "Billing")
        );
        return all.stream().filter(i -> !dismissed.contains(i.get(ApiConstants.KEY_ID))).toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> dismissInsight(String suggestionId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        portalRepository.insertInsightDismissal(actor.userId(), sid, suggestionId);
        return Map.of("dismissed", true, "suggestionId", suggestionId);
    }

    public Map<String, Object> getWeatherSnapshot(String areaId) {
        TenantContext.requireActor();
        return Map.of(KEY_AREA_ID, areaId, "temperatureC", 27, "condition", "Clear", "humidityPercent", 54, "updatedAt", Instant.now().toString());
    }

    public List<Map<String, Object>> getLocalAdvisories(String areaId) {
        TenantContext.requireActor();
        return List.of(Map.of(
            ApiConstants.KEY_ID, "adv-1",
            KEY_AREA_ID, areaId,
            "severity", "INFO",
            ApiConstants.KEY_TITLE, "Scheduled Water Tank Cleaning",
            "summary", "Overhead tank cleaning Sunday 10:00 AM - 1:00 PM"
        ));
    }

    public Map<String, Object> getMembershipDetail(String membershipId) {
        ActorPrincipal actor = TenantContext.requireActor();
        var all = portalRepository.buildHomeContexts(actor);
        return all.stream()
            .filter(c -> Objects.equals(membershipId, c.get(KEY_HOME_CONTEXT_ID)))
            .findFirst()
            .orElse(all.stream().findFirst().orElse(fallbackActiveContext(actor)));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createMembershipRequest(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID sid = tenantScope.resolveAndAuthorizeSociety(DbSupport.strOrDefault(
            payload.get(ApiConstants.KEY_SOCIETY_ID),
            actor.societyId() != null ? actor.societyId().toString() : null
        ));
        String unitLabel = DbSupport.strOrDefault(payload.get("unitNumber"), ApiConstants.DEFAULT_UNIT_LABEL);
        String requestedRole = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_ROLE), ApiConstants.ROLE_RESIDENT_OWNER).toUpperCase();
        if (!ApiConstants.SELF_REGISTRATION_ROLES.contains(requestedRole)) {
            throw SocietyOsException.forbidden("Membership access requests support resident roles only");
        }
        UUID id = UUID.randomUUID();
        OccupancyKind occ = requestedRole.contains("TENANT") ? OccupancyKind.TENANT : OccupancyKind.OWNER;
        accessRepository.insertAccessRequest(
            id, actor.userId(), sid, tenantScope.resolveUnitIdNullable(sid, unitLabel),
            requestedRole, occ, unitLabel, null, DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_PENDING, "unitNumber", unitLabel);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> membershipLifecycleAction(String id, RequestStatus status) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID uuid = DbSupport.tryParseUuid(id);
        if (uuid != null && (status == RequestStatus.WITHDRAWN || status == RequestStatus.PENDING)) {
            accessRepository.updateMembershipRequestLifecycle(uuid, actor.userId(), status);
        }
        return Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, status.name());
    }

    public Map<String, Object> getMembershipOnboardingInfo(String id) {
        TenantContext.requireActor();
        return Map.of(
            "membershipId", id,
            ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE,
            "steps", List.of(Map.of(KEY_STEP_ID, "profile", "completed", true), Map.of(KEY_STEP_ID, "documents", "completed", true))
        );
    }

    public Map<String, Object> saveMembershipOnboardingStep(String id, String stepId) {
        TenantContext.requireActor();
        return Map.of("saved", true, "membershipId", id, KEY_STEP_ID, stepId);
    }

    private List<Map<String, Object>> buildReminders(BigDecimal totalOutstanding) {
        if (totalOutstanding.compareTo(BigDecimal.ZERO) <= 0) {
            return List.of();
        }
        return List.of(Map.of(
            ApiConstants.KEY_ID, "rem-dues",
            "actionId", "billing",
            ApiConstants.KEY_TITLE, "Maintenance bill due",
            ApiConstants.KEY_DESCRIPTION, "Outstanding dues of Rs " + totalOutstanding.toPlainString(),
            "severity", "warning",
            "actionLabel", "Pay now"
        ));
    }

    private List<Map<String, Object>> buildActivityTimeline(List<Map<String, Object>> visitors) {
        List<Map<String, Object>> activities = new ArrayList<>(visitors.size());
        for (var v : visitors) {
            activities.add(Map.of(
                ApiConstants.KEY_ID, "act-" + v.get(ApiConstants.KEY_ID),
                ApiConstants.KEY_TITLE, "Visitor Pass: " + v.get("visitorName"),
                ApiConstants.KEY_DESCRIPTION, "Status: " + v.get(ApiConstants.KEY_STATUS),
                "module", "visitor",
                "timestampLabel", "Today"
            ));
        }
        return activities;
    }

    private List<Map<String, Object>> buildPriorityActions(BigDecimal totalOutstanding) {
        return List.of(
            Map.of(ApiConstants.KEY_ID, "invite", KEY_LABEL, "Pre-approve Visitor", ApiConstants.KEY_DESCRIPTION, "Instant OTP & QR gate pass", KEY_ICON_NAME, "person-add-outline", KEY_URGENCY, "important"),
            Map.of(ApiConstants.KEY_ID, "pay", KEY_LABEL, "Maintenance Dues", ApiConstants.KEY_DESCRIPTION, "Pay bill & download receipt", KEY_ICON_NAME, "card-outline", KEY_URGENCY, totalOutstanding.compareTo(BigDecimal.ZERO) > 0 ? "critical" : VAL_NORMAL),
            Map.of(ApiConstants.KEY_ID, "complaint", KEY_LABEL, "Raise Ticket", ApiConstants.KEY_DESCRIPTION, "Helpdesk & SLA repair", KEY_ICON_NAME, "construct-outline", KEY_URGENCY, VAL_NORMAL),
            Map.of(ApiConstants.KEY_ID, "facility", KEY_LABEL, "Book Amenity", ApiConstants.KEY_DESCRIPTION, "Clubhouse, gym & court", KEY_ICON_NAME, "calendar-outline", KEY_URGENCY, VAL_NORMAL)
        );
    }

    private Map<String, Object> buildMaintenanceSummary(List<Map<String, Object>> bills, BigDecimal totalOutstanding) {
        var latestBill = bills.isEmpty() ? null : bills.getFirst();
        Map<String, Object> maintenancePayment = new LinkedHashMap<>();
        maintenancePayment.put("billingMonth", latestBill != null ? DbSupport.strOrDefault(latestBill.get("period_label"), "Current Month") : "Current Month");
        maintenancePayment.put("billAmount", latestBill != null ? DbSupport.dec(latestBill.get("total_amount")) : BigDecimal.ZERO);
        maintenancePayment.put("paidAmount", latestBill != null ? DbSupport.dec(latestBill.get("paid_amount")) : BigDecimal.ZERO);
        maintenancePayment.put("totalOutstanding", totalOutstanding);
        maintenancePayment.put("dueInDays", 5);
        maintenancePayment.put(ApiConstants.KEY_STATUS, totalOutstanding.compareTo(BigDecimal.ZERO) > 0 ? "unpaid" : "paid");
        maintenancePayment.put("chargeTags", List.of("Maintenance", "Water", "Common Area"));
        maintenancePayment.put("pendingBillsCount", (int) bills.stream().filter(b -> !BillStatus.PAID.name().equalsIgnoreCase(DbSupport.str(b.get(ApiConstants.KEY_STATUS)))).count());
        if (latestBill != null) {
            maintenancePayment.put("billId", DbSupport.str(latestBill.get(ApiConstants.KEY_ID)));
            maintenancePayment.put("dueDateLabel", DbSupport.str(latestBill.get("due_date")));
        }
        return maintenancePayment;
    }

    private Map<String, Object> fallbackActiveContext(ActorPrincipal actor) {
        String socId = actor.societyId() != null ? actor.societyId().toString() : "";
        Map<String, Object> c = new LinkedHashMap<>();
        c.put(KEY_HOME_CONTEXT_ID, "ctx-primary");
        c.put(ApiConstants.KEY_SOCIETY_ID, socId);
        c.put(KEY_SOCIETY_NAME, DbSupport.strOrDefault(actor.societyName(), DEFAULT_SOCIETY_FALLBACK));
        c.put("societyAreaId", "area-bengaluru");
        c.put("societyAreaName", DEFAULT_CITY);
        c.put("city", DEFAULT_CITY);
        c.put(ApiConstants.KEY_UNIT_ID, actor.unitId() != null ? actor.unitId().toString() : "unit-common");
        c.put("flatNumber", DbSupport.strOrDefault(actor.unitLabel(), "Office"));
        c.put("displayUnitName", DbSupport.strOrDefault(actor.unitLabel(), actor.activeRole()));
        c.put("residentRole", "owner");
        c.put(ApiConstants.KEY_STATUS, "active");
        c.put("featureFlagScopeId", socId);
        c.put("permissionScopeId", actor.activeRole());
        c.put(KEY_IS_CURRENT, true);
        return c;
    }

    private Map<String, Object> toActiveContext(ActorPrincipal actor, Map<String, Object> c) {
        Map<String, Object> out = new LinkedHashMap<>(c);
        out.put("residentId", actor.userId().toString());
        out.put("dataScopeKey", c.get(ApiConstants.KEY_SOCIETY_ID) + ":" + c.get(ApiConstants.KEY_UNIT_ID));
        return out;
    }

    private Map<String, Object> defaultUserSettings() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("themeMode", "system");
        m.put("languageCode", "en");
        m.put("dateFormat", "DD/MM/YYYY");
        m.put("timeFormat", "12h");
        m.put("timezoneMode", "society");
        m.put("hidePhoneInDirectory", false);
        return m;
    }
}
