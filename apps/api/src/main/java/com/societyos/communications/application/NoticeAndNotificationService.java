package com.societyos.communications.application;

import com.societyos.communications.domain.CommunicationEnums.NoticeStatus;
import com.societyos.communications.domain.CommunicationEnums.NoticeTarget;
import com.societyos.communications.infrastructure.NoticeAndNotificationRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.NotificationEnums.NotificationPriority;
import com.societyos.shared.notifications.NotificationService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Society Notices, Acknowledgements, User Notifications, Preferences, and SSE Streams.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class NoticeAndNotificationService {

    private static final String[] NOTICE_PUBLISH_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_CHAIRPERSON,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String PARAM_NOTICE_ID = "noticeId";
    private static final int DEFAULT_NOTICE_TARGET_COUNT = 120;

    private final NoticeAndNotificationRepository repository;
    private final NotificationService notificationService;

    public NoticeAndNotificationService(
            NoticeAndNotificationRepository repository,
            NotificationService notificationService) {
        this.repository = repository;
        this.notificationService = notificationService;
    }

    public List<Map<String, Object>> listNotices() {
        return repository.findNotices(TenantContext.requireSocietyId()).stream()
            .map(repository::mapNotice)
            .toList();
    }

    public Map<String, Object> getRawNoticeDetail(String noticeId) {
        return repository.findNoticeOrThrow(
            DbSupport.requireUuid(noticeId, PARAM_NOTICE_ID),
            TenantContext.requireSocietyId()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createNotice(Map<String, Object> body) {
        TenantContext.requireAnyRole(NOTICE_PUBLISH_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        NoticeStatus status = DbSupport.enumOrDefault(payload.get(ApiConstants.KEY_STATUS), NoticeStatus.class, NoticeStatus.PUBLISHED);
        NoticeTarget target = DbSupport.enumOrDefault(payload.get("target"), NoticeTarget.class, NoticeTarget.ALL);
        NotificationPriority priority = DbSupport.enumOrDefault(payload.get("priority"), NotificationPriority.class, NotificationPriority.NORMAL);
        Map<String, Object> created = repository.insertNotice(
            UUID.randomUUID(),
            sid,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Society Notice"),
            DbSupport.strOrDefault(payload.get("content"), ""),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "GENERAL"),
            priority.name(),
            target.name(),
            DbSupport.str(payload.get("targetWing")),
            status,
            DbSupport.boolVal(payload.get("requiresAcknowledgement"), false),
            actor.userId(),
            actor.fullName(),
            DEFAULT_NOTICE_TARGET_COUNT
        );
        return repository.mapNotice(created);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> acknowledgeNotice(String noticeId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID nid = DbSupport.requireUuid(noticeId, PARAM_NOTICE_ID);
        repository.acknowledgeNotice(nid, sid, actor.userId(), actor.unitId());
        return Map.of("acknowledged", true);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> publishNotice(String noticeId) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID nid = DbSupport.requireUuid(noticeId, PARAM_NOTICE_ID);
        repository.publishNotice(nid, sid);
        return Map.of(ApiConstants.KEY_SUCCESS, true);
    }

    public List<Map<String, Object>> listNotifications() {
        ActorPrincipal actor = TenantContext.requireActor();
        return repository.findNotifications(TenantContext.requireSocietyId(), actor.userId(), 50);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> markNotificationRead(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        repository.markNotificationRead(DbSupport.requireUuid(id, ApiConstants.KEY_ID), actor.userId());
        return Map.of("read", true);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> getNotificationPreferences() {
        ActorPrincipal actor = TenantContext.requireActor();
        return repository.getOrCreateNotificationPreferences(TenantContext.requireSocietyId(), actor.userId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateNotificationPreferences(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        return repository.updateNotificationPreferences(
            TenantContext.requireSocietyId(),
            actor.userId(),
            DbSupport.safeBody(body)
        );
    }

    public SseEmitter streamNotifications() {
        return notificationService.subscribe(TenantContext.requireActor().userId());
    }
}
