package com.societyos.communications.infrastructure;

import com.societyos.communications.domain.CommunicationEnums.NoticeStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.NotificationEnums.NotificationStatus;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC repository for Society Notices, Notice Acknowledgements, Notifications, and Preferences.
 */
@Repository
public class NoticeAndNotificationRepository {

    private static final String PARAM_SID = "sid";
    private static final String PARAM_UID = "uid";
    private static final String PARAM_NID = "nid";
    private static final String KEY_CONTENT = "content";
    private static final String KEY_TARGET = "target";
    private static final String COL_CREATED_AT = ApiConstants.COL_CREATED_AT;
    private static final String COL_PRIORITY = "priority";
    private static final String MSG_NOTICE_NOT_FOUND = "Notice not found";

    private static final String SQL_FIND_NOTICES =
        "SELECT * FROM notice WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_NOTICE_BY_ID =
        "SELECT * FROM notice WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_NOTICE = """
        INSERT INTO notice (
            id, society_id, title, content, category, priority, target, target_wing,
            status, requires_acknowledgement, published_at, created_by_user_id, created_by_name, total_target_count
        )
        VALUES (
            :id, :sid, :title, :content, :cat, :prio, :target, :wing,
            :status, :ack, CASE WHEN :status = :publishedStatus THEN now() ELSE NULL END, :byId, :byName, :tcnt
        )
        """;

    private static final String SQL_ACK_NOTICE =
        "INSERT INTO notice_acknowledgement (id, notice_id, society_id, user_id, unit_id) VALUES (:id, :nid, :sid, :uid, :unid) ON CONFLICT DO NOTHING";

    private static final String SQL_PUBLISH_NOTICE =
        "UPDATE notice SET status = :status, published_at = now(), updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_NOTIFICATIONS =
        "SELECT * FROM notification_item WHERE society_id = :sid AND user_id = :uid ORDER BY created_at DESC LIMIT :lim";

    private static final String SQL_MARK_NOTIFICATION_READ =
        "UPDATE notification_item SET status = :status, read_at = now() WHERE id = :id AND user_id = :uid";

    private static final String SQL_UPSERT_NOTIFICATION_PREFS =
        "INSERT INTO notification_preference (id, user_id, society_id) VALUES (:id, :uid, :sid) ON CONFLICT DO NOTHING";

    private static final String SQL_FIND_NOTIFICATION_PREFS =
        "SELECT * FROM notification_preference WHERE user_id = :uid AND society_id = :sid";

    private static final String SQL_UPDATE_NOTIFICATION_PREFS = """
        UPDATE notification_preference SET
            push_enabled = COALESCE(:push, push_enabled),
            sms_enabled = COALESCE(:sms, sms_enabled),
            email_enabled = COALESCE(:email, email_enabled),
            visitor_alerts = COALESCE(:vis, visitor_alerts),
            billing_alerts = COALESCE(:bill, billing_alerts),
            emergency_alerts = COALESCE(:em, emergency_alerts),
            notice_alerts = COALESCE(:not, notice_alerts),
            community_alerts = COALESCE(:com, community_alerts),
            updated_at = now()
        WHERE user_id = :uid AND society_id = :sid
        """;

    private final DbSupport db;

    public NoticeAndNotificationRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findNotices(UUID societyId) {
        return db.queryList(SQL_FIND_NOTICES, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findNoticeOrThrow(UUID noticeId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_FIND_NOTICE_BY_ID,
            Map.of(ApiConstants.KEY_ID, noticeId, PARAM_SID, societyId),
            ErrorCode.NOTICE_NOT_FOUND.name(),
            MSG_NOTICE_NOT_FOUND
        );
    }

    public Map<String, Object> insertNotice(
            UUID id,
            UUID societyId,
            String title,
            String content,
            String category,
            String priority,
            String target,
            String targetWing,
            NoticeStatus status,
            boolean requiresAcknowledgement,
            UUID createdByUserId,
            String createdByName,
            int targetCount) {
        db.update(
            SQL_INSERT_NOTICE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue(KEY_CONTENT, content)
                .addValue("cat", category)
                .addValue("prio", priority)
                .addValue(KEY_TARGET, target)
                .addValue("wing", targetWing)
                .addValue(ApiConstants.KEY_STATUS, status.name())
                .addValue("publishedStatus", NoticeStatus.PUBLISHED.name())
                .addValue("ack", requiresAcknowledgement)
                .addValue("byId", createdByUserId)
                .addValue("byName", createdByName)
                .addValue("tcnt", targetCount)
        );
        return findNoticeOrThrow(id, societyId);
    }

    public void acknowledgeNotice(UUID noticeId, UUID societyId, UUID userId, UUID unitId) {
        db.update(
            SQL_ACK_NOTICE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_NID, noticeId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, userId)
                .addValue("unid", unitId)
        );
    }

    public void publishNotice(UUID noticeId, UUID societyId) {
        db.update(
            SQL_PUBLISH_NOTICE,
            Map.of(ApiConstants.KEY_STATUS, NoticeStatus.PUBLISHED.name(), ApiConstants.KEY_ID, noticeId, PARAM_SID, societyId)
        );
    }

    public List<Map<String, Object>> findNotifications(UUID societyId, UUID userId, int limit) {
        return db.queryList(
            SQL_FIND_NOTIFICATIONS,
            Map.of(PARAM_SID, societyId, PARAM_UID, userId, "lim", limit)
        );
    }

    public void markNotificationRead(UUID notificationId, UUID userId) {
        db.update(
            SQL_MARK_NOTIFICATION_READ,
            Map.of(ApiConstants.KEY_STATUS, NotificationStatus.READ.name(), ApiConstants.KEY_ID, notificationId, PARAM_UID, userId)
        );
    }

    public Map<String, Object> getOrCreateNotificationPreferences(UUID societyId, UUID userId) {
        db.update(
            SQL_UPSERT_NOTIFICATION_PREFS,
            DbSupport.params().addValue(ApiConstants.KEY_ID, UUID.randomUUID()).addValue(PARAM_UID, userId).addValue(PARAM_SID, societyId)
        );
        return db.queryOneOrThrow(
            SQL_FIND_NOTIFICATION_PREFS,
            Map.of(PARAM_UID, userId, PARAM_SID, societyId),
            "PREFERENCES_NOT_FOUND",
            "Notification preferences not found"
        );
    }

    public Map<String, Object> updateNotificationPreferences(UUID societyId, UUID userId, Map<String, Object> payload) {
        getOrCreateNotificationPreferences(societyId, userId);
        db.update(
            SQL_UPDATE_NOTIFICATION_PREFS,
            DbSupport.params()
                .addValue("push", payload.get("pushEnabled"))
                .addValue("sms", payload.get("smsEnabled"))
                .addValue("email", payload.get("emailEnabled"))
                .addValue("vis", payload.get("visitorAlerts"))
                .addValue("bill", payload.get("billingAlerts"))
                .addValue("em", payload.get("emergencyAlerts"))
                .addValue("not", payload.get("noticeAlerts"))
                .addValue("com", payload.get("communityAlerts"))
                .addValue(PARAM_UID, userId)
                .addValue(PARAM_SID, societyId)
        );
        return getOrCreateNotificationPreferences(societyId, userId);
    }

    public Map<String, Object> mapNotice(Map<String, Object> row) {
        String createdAt = DbSupport.iso(row.get(COL_CREATED_AT));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(ApiConstants.KEY_TITLE, DbSupport.str(row.get(ApiConstants.KEY_TITLE)));
        out.put(KEY_CONTENT, DbSupport.str(row.get(KEY_CONTENT)));
        out.put(ApiConstants.KEY_CATEGORY, DbSupport.str(row.get(ApiConstants.KEY_CATEGORY)));
        out.put(COL_PRIORITY, DbSupport.str(row.get(COL_PRIORITY)));
        out.put(KEY_TARGET, DbSupport.str(row.get(KEY_TARGET)));
        out.put("target_wing", DbSupport.str(row.get("target_wing")));
        out.put(ApiConstants.KEY_STATUS, DbSupport.str(row.get(ApiConstants.KEY_STATUS)));
        out.put("published_at", DbSupport.iso(row.get("published_at")));
        out.put("created_by", DbSupport.str(row.get("created_by_name")));
        out.put("acknowledgement_count", 0);
        out.put("total_target_count", DbSupport.intVal(row.get("total_target_count"), 120));
        out.put(COL_CREATED_AT, createdAt);
        out.put(ApiConstants.KEY_CREATED_AT, createdAt);
        return out;
    }
}
