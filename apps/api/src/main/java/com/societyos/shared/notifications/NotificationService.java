package com.societyos.shared.notifications;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.NotificationEnums.NotificationCategory;
import com.societyos.shared.domain.NotificationEnums.NotificationChannel;
import com.societyos.shared.domain.NotificationEnums.NotificationPriority;
import com.societyos.shared.domain.NotificationEnums.NotificationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-app notification persistence, delivery-job recording, and real-time SSE fan-out service.
 */
@Service
public class NotificationService {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationService.class);
    private static final String KEY_PRIORITY = "priority";
    private static final String KEY_BODY = "body";
    private static final String SSE_EVENT_CONNECTED = "connected";
    private static final String SSE_EVENT_NOTIFICATION = "notification";
    private static final String SSE_STATUS_CONNECTED = "CONNECTED";

    private static final String SQL_INSERT_NOTIFICATION = """
        INSERT INTO notification_item (id, society_id, user_id, title, body, category, priority, channel, status, deep_link)
        VALUES (:id, :societyId, :userId, :title, :body, :category, :priority, :channel, :status, :deepLink)
        """;

    private static final String SQL_INSERT_DELIVERY_JOB = """
        INSERT INTO notification_delivery_job (id, society_id, user_id, channel, recipient, subject, payload, status, attempt_count)
        VALUES (:id, :societyId, :userId, :channel, :recipient, :subject, :payload, :status, 1)
        """;

    private static final String SQL_FIND_ACTIVE_ROLE_USERS = """
        SELECT DISTINCT user_id
        FROM society_membership
        WHERE society_id = :societyId AND status = :status AND role IN (:roles)
        """;

    private final DbSupport db;
    private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> emittersByUser = new ConcurrentHashMap<>();

    public NotificationService(DbSupport db) {
        this.db = db;
    }

    public SseEmitter subscribe(UUID userId) {
        SseEmitter emitter = new SseEmitter(300_000L);
        emittersByUser.computeIfAbsent(userId, _ -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> removeEmitter(userId, emitter));
        emitter.onTimeout(() -> removeEmitter(userId, emitter));
        emitter.onError(_ -> removeEmitter(userId, emitter));
        try {
            emitter.send(SseEmitter.event().name(SSE_EVENT_CONNECTED).data(DbSupport.nonNull(Map.of(ApiConstants.KEY_STATUS, SSE_STATUS_CONNECTED))));
        } catch (IOException | IllegalStateException ex) {
            LOG.debug("Closing initial SSE emitter for user {} after send failure", userId, ex);
            removeEmitter(userId, emitter);
        }
        return emitter;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> dispatchToUser(
            UUID societyId,
            UUID userId,
            String title,
            String body,
            NotificationCategory category,
            NotificationPriority priority,
            String deepLink) {
        return dispatchToUser(societyId, userId, title, body, category.name(), priority.name(), deepLink);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> dispatchToUser(
            UUID societyId, UUID userId, String title, String body, String category, String priority, String deepLink) {
        UUID id = UUID.randomUUID();
        String effectiveCategory = category == null ? NotificationCategory.GENERAL.name() : category;
        String effectivePriority = priority == null ? NotificationPriority.NORMAL.name() : priority;
        db.update(
            SQL_INSERT_NOTIFICATION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(ApiConstants.KEY_SOCIETY_ID, societyId)
                .addValue(ApiConstants.KEY_USER_ID, userId)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue(KEY_BODY, body)
                .addValue(ApiConstants.KEY_CATEGORY, effectiveCategory)
                .addValue(KEY_PRIORITY, effectivePriority)
                .addValue("channel", NotificationChannel.IN_APP.name())
                .addValue(ApiConstants.KEY_STATUS, NotificationStatus.UNREAD.name())
                .addValue("deepLink", deepLink)
        );
        UUID jobId = UUID.randomUUID();
        db.update(
            SQL_INSERT_DELIVERY_JOB,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, jobId)
                .addValue(ApiConstants.KEY_SOCIETY_ID, societyId)
                .addValue(ApiConstants.KEY_USER_ID, userId)
                .addValue("channel", NotificationChannel.IN_APP.name())
                .addValue("recipient", userId.toString())
                .addValue("subject", title)
                .addValue("payload", db.toJsonb(Map.of(ApiConstants.KEY_TITLE, title, KEY_BODY, body, ApiConstants.KEY_CATEGORY, effectiveCategory)))
                .addValue(ApiConstants.KEY_STATUS, NotificationStatus.SENT.name())
        );
        Map<String, Object> event = Map.of(
            ApiConstants.KEY_ID, id.toString(),
            ApiConstants.KEY_TITLE, title,
            KEY_BODY, body,
            ApiConstants.KEY_CATEGORY, effectiveCategory,
            KEY_PRIORITY, effectivePriority
        );
        pushSse(userId, event);
        return event;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public void broadcastSocietyRole(
            UUID societyId,
            List<String> roles,
            String title,
            String body,
            NotificationCategory category,
            NotificationPriority priority) {
        broadcastSocietyRole(societyId, roles, title, body, category.name(), priority.name());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public void broadcastSocietyRole(UUID societyId, List<String> roles, String title, String body, String category, String priority) {
        var userIds = db.queryList(
            SQL_FIND_ACTIVE_ROLE_USERS,
            Map.of(ApiConstants.KEY_SOCIETY_ID, societyId, ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE, "roles", roles),
            UUID.class
        );
        for (UUID uid : userIds) {
            dispatchToUser(societyId, uid, title, body, category, priority, null);
        }
    }

    private void pushSse(UUID userId, Map<String, Object> payload) {
        var list = emittersByUser.get(userId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(SSE_EVENT_NOTIFICATION).data(DbSupport.nonNull(payload)));
            } catch (IOException | IllegalStateException ex) {
                LOG.debug("Removing closed SSE emitter for user {}", userId, ex);
                removeEmitter(userId, emitter);
            }
        }
    }

    private void removeEmitter(UUID userId, SseEmitter emitter) {
        var list = emittersByUser.get(userId);
        if (list != null) {
            list.remove(emitter);
        }
    }
}
