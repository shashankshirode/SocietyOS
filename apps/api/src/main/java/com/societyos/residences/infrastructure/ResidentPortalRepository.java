package com.societyos.residences.infrastructure;

import com.societyos.accounting.domain.AccountingEnums.BillStatus;
import com.societyos.communications.domain.CommunicationEnums.DocumentVisibility;
import com.societyos.communications.domain.CommunicationEnums.NoticeStatus;
import com.societyos.residences.domain.ResidenceEnums.NotificationStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.security.ActorPrincipal;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence and read-model repository for resident portal dashboard feeds,
 * home contexts, notifications, insights, and app settings.
 */
@Repository
public class ResidentPortalRepository {

    private static final String KEY_UNIT_NUMBER_COL = "unit_number";
    private static final String KEY_SOCIETY_NAME = "society_name";
    private static final String KEY_HOME_CONTEXT_ID = "homeContextId";
    private static final String KEY_LABEL = "label";
    private static final String KEY_PRIORITY = "priority";
    private static final String KEY_SOCIETY_NAME_CAMEL = "societyName";
    private static final String KEY_SETTINGS_JSON = "settings_json";
    private static final String DEFAULT_CITY = "Bengaluru";
    private static final String PARAM_UID = "uid";
    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_STATUS = "status";

    private static final String SQL_SOCIETY_META =
        "SELECT name, city FROM society WHERE id = :sid";

    private static final String SQL_RECENT_BILLS =
        "SELECT * FROM bill WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) AND status != :excludedStatus ORDER BY due_date DESC LIMIT 5";

    private static final String SQL_UNREAD_NOTIFICATION_COUNT_SOCIETY =
        "SELECT COUNT(*) FROM notification_item WHERE user_id = :uid AND society_id = :sid AND status = :status";

    private static final String SQL_UNREAD_NOTIFICATION_COUNT_ALL =
        "SELECT COUNT(*) FROM notification_item WHERE user_id = :uid AND status = :status";

    private static final String SQL_LIST_NOTIFICATIONS =
        "SELECT * FROM notification_item WHERE user_id = :uid AND (CAST(:sid AS uuid) IS NULL OR society_id = :sid) ORDER BY created_at DESC LIMIT 50";

    private static final String SQL_MARK_NOTIFICATION_READ =
        "UPDATE notification_item SET status = :status, read_at = now() WHERE id = :id AND user_id = :uid";

    private static final String SQL_MARK_ALL_NOTIFICATIONS_READ =
        "UPDATE notification_item SET status = :nextStatus, read_at = now() WHERE user_id = :uid AND status = :prevStatus";

    private static final String SQL_USER_SETTINGS =
        "SELECT settings_json FROM user_app_setting WHERE user_id = :uid";

    private static final String SQL_UPSERT_USER_SETTINGS =
        "INSERT INTO user_app_setting (user_id, settings_json, updated_at) VALUES (:uid, :json, now()) ON CONFLICT (user_id) DO UPDATE SET settings_json = EXCLUDED.settings_json, updated_at = now()";

    private static final String SQL_DISMISSED_INSIGHTS =
        "SELECT insight_id FROM contextual_insight_dismissal WHERE user_id = :uid AND society_id = :sid";

    private static final String SQL_INSERT_DISMISSAL =
        "INSERT INTO contextual_insight_dismissal (id, user_id, society_id, insight_id) VALUES (:id, :uid, :sid, :iid) ON CONFLICT DO NOTHING";

    private static final String SQL_RECENT_VISITORS =
        "SELECT * FROM visitor_pass WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC LIMIT 6";

    private static final String SQL_RECENT_COMPLAINTS =
        "SELECT * FROM complaint WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC LIMIT 3";

    private static final String SQL_RECENT_NOTICES =
        "SELECT * FROM notice WHERE society_id = :sid AND status = :status ORDER BY published_at DESC LIMIT 5";

    private static final String SQL_RECENT_DOCUMENTS =
        "SELECT * FROM document_record WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid OR visibility = :publicVis) ORDER BY created_at DESC LIMIT 5";

    private static final String SQL_AMENITIES =
        "SELECT * FROM facility WHERE society_id = :sid ORDER BY name LIMIT 6";

    private static final String SQL_HOME_CONTEXTS = """
        SELECT m.id, m.society_id, s.code AS society_code, s.name AS society_name, s.city,
               m.unit_id, un.unit_number, un.wing, m.role, m.status, m.is_household_admin, m.created_at
        FROM society_membership m
        JOIN society s ON s.id = m.society_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE m.user_id = :uid AND m.status = :status
        ORDER BY m.created_at ASC
        """;

    private final DbSupport db;

    public ResidentPortalRepository(DbSupport db) {
        this.db = db;
    }

    public Optional<Map<String, Object>> findSocietyMeta(UUID societyId) {
        return db.queryOptional(SQL_SOCIETY_META, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> listRecentBills(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_RECENT_BILLS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("excludedStatus", BillStatus.DRAFT.name())
        );
    }

    public int countUnreadNotifications(UUID userId, UUID societyId) {
        if (societyId != null) {
            return DbSupport.intVal(db.queryObject(
                SQL_UNREAD_NOTIFICATION_COUNT_SOCIETY,
                Map.of(PARAM_UID, userId, PARAM_SID, societyId, PARAM_STATUS, NotificationStatus.UNREAD.name()),
                Integer.class
            ), 0);
        }
        return DbSupport.intVal(db.queryObject(
            SQL_UNREAD_NOTIFICATION_COUNT_ALL,
            Map.of(PARAM_UID, userId, PARAM_STATUS, NotificationStatus.UNREAD.name()),
            Integer.class
        ), 0);
    }

    public List<Map<String, Object>> listUserNotifications(UUID userId, UUID societyId) {
        return db.queryList(
            SQL_LIST_NOTIFICATIONS,
            DbSupport.params().addValue(PARAM_UID, userId).addValue(PARAM_SID, societyId)
        ).stream().map(this::mapNotificationRow).toList();
    }

    public void markNotificationRead(UUID notificationId, UUID userId) {
        db.update(
            SQL_MARK_NOTIFICATION_READ,
            Map.of(PARAM_STATUS, NotificationStatus.READ.name(), ApiConstants.KEY_ID, notificationId, PARAM_UID, userId)
        );
    }

    public int markAllNotificationsRead(UUID userId) {
        return db.update(
            SQL_MARK_ALL_NOTIFICATIONS_READ,
            Map.of("nextStatus", NotificationStatus.READ.name(), "prevStatus", NotificationStatus.UNREAD.name(), PARAM_UID, userId)
        );
    }

    public Optional<Map<String, Object>> loadUserSettings(UUID userId) {
        return db.queryOptional(SQL_USER_SETTINGS, Map.of(PARAM_UID, userId))
            .map(row -> db.parseJsonMap(row.get(KEY_SETTINGS_JSON)));
    }

    public void saveUserSettings(UUID userId, Map<String, Object> merged) {
        db.update(
            SQL_UPSERT_USER_SETTINGS,
            DbSupport.params().addValue(PARAM_UID, userId).addValue("json", db.toJsonb(merged))
        );
    }

    public List<String> listDismissedInsightIds(UUID userId, UUID societyId) {
        return db.queryList(SQL_DISMISSED_INSIGHTS, Map.of(PARAM_UID, userId, PARAM_SID, societyId), String.class);
    }

    public void insertInsightDismissal(UUID userId, UUID societyId, String suggestionId) {
        db.update(
            SQL_INSERT_DISMISSAL,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_UID, userId)
                .addValue(PARAM_SID, societyId)
                .addValue("iid", suggestionId)
        );
    }

    public List<Map<String, Object>> fetchRecentVisitors(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_RECENT_VISITORS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        ).stream().map(this::mapVisitorCard).toList();
    }

    public Map<String, Object> fetchLatestComplaintProgress(UUID societyId, UUID unitId) {
        var complaints = db.queryList(
            SQL_RECENT_COMPLAINTS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        );
        if (complaints.isEmpty()) {
            return null;
        }
        var c = complaints.getFirst();
        String st = DbSupport.strOrDefault(c.get(ApiConstants.KEY_STATUS), ApiConstants.STATUS_OPEN);
        boolean isClosed = ApiConstants.STATUS_RESOLVED.equals(st) || ApiConstants.STATUS_CLOSED.equals(st);
        Map<String, Object> progress = new LinkedHashMap<>();
        progress.put("complaintId", DbSupport.str(c.get(ApiConstants.KEY_ID)));
        progress.put(ApiConstants.KEY_TITLE, DbSupport.str(c.get(ApiConstants.KEY_TITLE)));
        progress.put(KEY_PRIORITY, DbSupport.strOrDefault(c.get(KEY_PRIORITY), "MEDIUM").toLowerCase());
        progress.put("assignedTo", DbSupport.strOrDefault(c.get("assignee_name"), "Facility Desk"));
        progress.put("slaRemainingLabel", "Within SLA");
        progress.put("slaProgressPercent", isClosed ? 100 : ("IN_PROGRESS".equals(st) ? 65 : 30));
        progress.put("steps", List.of(
            Map.of(ApiConstants.KEY_ID, "s1", KEY_LABEL, "Logged", ApiConstants.KEY_STATUS, "done"),
            Map.of(ApiConstants.KEY_ID, "s2", KEY_LABEL, "Assigned", ApiConstants.KEY_STATUS, ApiConstants.STATUS_OPEN.equals(st) ? "current" : "done"),
            Map.of(ApiConstants.KEY_ID, "s3", KEY_LABEL, "Resolved", ApiConstants.KEY_STATUS, isClosed ? "done" : "pending")
        ));
        progress.put("additionalActiveCount", Math.max(0, complaints.size() - 1));
        return progress;
    }

    public List<Map<String, Object>> fetchRecentNotices(UUID societyId) {
        return db.queryList(SQL_RECENT_NOTICES, Map.of(PARAM_SID, societyId, PARAM_STATUS, NoticeStatus.PUBLISHED.name()))
            .stream().map(n -> Map.<String, Object>of(
                ApiConstants.KEY_ID, DbSupport.str(n.get(ApiConstants.KEY_ID)),
                ApiConstants.KEY_TITLE, DbSupport.str(n.get(ApiConstants.KEY_TITLE)),
                ApiConstants.KEY_CATEGORY, DbSupport.strOrDefault(n.get(ApiConstants.KEY_CATEGORY), "general").toLowerCase(),
                "publishedAtLabel", DbSupport.iso(n.get("published_at")),
                "acknowledgementStatus", "pending",
                "summary", DbSupport.strOrDefault(n.get("content"), ""),
                "publishedBy", DbSupport.strOrDefault(n.get("created_by_name"), "Management Committee"),
                "acknowledgementRequired", false
            )).toList();
    }

    public List<Map<String, Object>> fetchRecentDocuments(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_RECENT_DOCUMENTS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("publicVis", DocumentVisibility.SOCIETY_PUBLIC.name())
        ).stream().map(d -> Map.<String, Object>of(
            ApiConstants.KEY_ID, DbSupport.str(d.get(ApiConstants.KEY_ID)),
            ApiConstants.KEY_TITLE, DbSupport.str(d.get(ApiConstants.KEY_TITLE)),
            ApiConstants.KEY_CATEGORY, "certificate",
            ApiConstants.KEY_STATUS, "verified",
            "sensitive", !DocumentVisibility.SOCIETY_PUBLIC.name().equalsIgnoreCase(DbSupport.str(d.get("visibility"))),
            "readinessLabel", "Verified"
        )).toList();
    }

    public List<Map<String, Object>> fetchAmenityCards(UUID societyId) {
        return db.queryList(SQL_AMENITIES, Map.of(PARAM_SID, societyId))
            .stream().map(f -> Map.<String, Object>of(
                ApiConstants.KEY_ID, DbSupport.str(f.get(ApiConstants.KEY_ID)),
                ApiConstants.KEY_NAME, DbSupport.str(f.get(ApiConstants.KEY_NAME)),
                "timingLabel", DbSupport.strOrDefault(f.get("open_time"), "06:00") + " - " + DbSupport.strOrDefault(f.get("close_time"), "22:00"),
                "priceLabel", DbSupport.dec(f.get("hourly_rate")).compareTo(BigDecimal.ZERO) > 0 ? "Rs " + DbSupport.dec(f.get("hourly_rate")).toPlainString() : "Complimentary",
                "capacityLabel", DbSupport.intVal(f.get("capacity"), 20) + " guests",
                "availabilityStatus", "AVAILABLE".equalsIgnoreCase(DbSupport.str(f.get(ApiConstants.KEY_STATUS))) ? "available" : "limited",
                "nextSlotLabel", "Today 6:00 PM"
            )).toList();
    }

    public List<Map<String, Object>> buildHomeContexts(ActorPrincipal actor) {
        var rows = db.queryList(
            SQL_HOME_CONTEXTS,
            Map.of(PARAM_UID, actor.userId(), PARAM_STATUS, ApiConstants.STATUS_ACTIVE)
        );
        List<Map<String, Object>> list = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            var r = rows.get(i);
            UUID unitId = (UUID) r.get(ApiConstants.COL_UNIT_ID);
            String roleStr = DbSupport.strOrDefault(r.get(ApiConstants.KEY_ROLE), ApiConstants.ROLE_RESIDENT_OWNER);
            String city = DbSupport.strOrDefault(r.get("city"), DEFAULT_CITY);
            String sidStr = DbSupport.str(r.get(ApiConstants.COL_SOCIETY_ID));
            Map<String, Object> c = new LinkedHashMap<>();
            c.put(KEY_HOME_CONTEXT_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
            c.put(ApiConstants.KEY_SOCIETY_ID, sidStr);
            c.put(KEY_SOCIETY_NAME_CAMEL, DbSupport.str(r.get(KEY_SOCIETY_NAME)));
            c.put("societyAreaId", "area-" + city.toLowerCase());
            c.put("societyAreaName", city);
            c.put("city", city);
            c.put(ApiConstants.KEY_UNIT_ID, unitId != null ? unitId.toString() : "unit-common");
            c.put("wingName", DbSupport.strOrDefault(r.get("wing"), "A"));
            c.put("flatNumber", DbSupport.strOrDefault(r.get(KEY_UNIT_NUMBER_COL), "Office"));
            c.put("displayUnitName", DbSupport.strOrDefault(r.get(KEY_UNIT_NUMBER_COL), roleStr));
            c.put("residentRole", resolveResidentRoleLabel(roleStr));
            c.put(ApiConstants.KEY_STATUS, "active");
            c.put("isPrimary", i == 0);
            c.put("isCurrent", (actor.unitId() != null && actor.unitId().equals(unitId)) || (actor.unitId() == null && i == 0));
            c.put("pendingCount", 0);
            c.put("unreadNotificationCount", 0);
            c.put("activeVisitorCount", 0);
            c.put("featureFlagScopeId", sidStr);
            c.put("permissionScopeId", roleStr);
            c.put("featureCoverage", "full");
            c.put("effectiveFrom", DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
            list.add(c);
        }
        return list;
    }

    private Map<String, Object> mapNotificationRow(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(ApiConstants.KEY_TITLE, DbSupport.str(r.get(ApiConstants.KEY_TITLE)));
        m.put("body", DbSupport.str(r.get("body")));
        m.put(ApiConstants.KEY_MESSAGE, DbSupport.str(r.get("body")));
        m.put(ApiConstants.KEY_CATEGORY, DbSupport.strOrDefault(r.get(ApiConstants.KEY_CATEGORY), "GENERAL").toLowerCase());
        m.put(KEY_PRIORITY, DbSupport.strOrDefault(r.get(KEY_PRIORITY), "NORMAL").toLowerCase());
        m.put("read", NotificationStatus.READ.name().equalsIgnoreCase(DbSupport.str(r.get(ApiConstants.KEY_STATUS))));
        m.put(ApiConstants.KEY_CREATED_AT, DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        return m;
    }

    private Map<String, Object> mapVisitorCard(Map<String, Object> v) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put(ApiConstants.KEY_ID, DbSupport.str(v.get(ApiConstants.KEY_ID)));
        item.put("visitorName", DbSupport.str(v.get("visitor_name")));
        item.put("visitorType", normalizeLowerVisitorType(DbSupport.str(v.get("visitor_type"))));
        item.put("accessType", "oneDay");
        item.put("purpose", DbSupport.strOrDefault(v.get("purpose"), "Visit"));
        item.put("validFrom", DbSupport.iso(v.get("valid_from")));
        item.put("validTill", DbSupport.iso(v.get("valid_until")));
        item.put(ApiConstants.KEY_STATUS, normalizeLowerVisitorStatus(DbSupport.str(v.get(ApiConstants.KEY_STATUS))));
        item.put("gateName", DbSupport.strOrDefault(v.get("checked_in_gate"), ApiConstants.DEFAULT_GATE_NAME));
        item.put("otpAvailable", v.get("pass_code") != null);
        return item;
    }

    private String resolveResidentRoleLabel(String roleStr) {
        if (roleStr.contains("TENANT")) {
            return "tenant";
        }
        return roleStr.contains("FAMILY") ? "familyMember" : "owner";
    }

    private String normalizeLowerVisitorType(String raw) {
        if (raw == null) {
            return "guest";
        }
        String u = raw.toUpperCase();
        if (u.contains("DELIV")) {
            return "delivery";
        }
        if (u.contains("CAB")) {
            return "cab";
        }
        if (u.contains("VEND")) {
            return "vendor";
        }
        return (u.contains("HELP") || u.contains("MAID")) ? "domesticHelp" : "guest";
    }

    private String normalizeLowerVisitorStatus(String raw) {
        if (raw == null) {
            return "upcoming";
        }
        return switch (raw.toUpperCase()) {
            case "CHECKED_IN" -> "inside";
            case "CHECKED_OUT", "PAID", "COMPLETED" -> "completed";
            case "CANCELLED" -> "cancelled";
            case "EXPIRED" -> "expired";
            default -> "upcoming";
        };
    }
}
