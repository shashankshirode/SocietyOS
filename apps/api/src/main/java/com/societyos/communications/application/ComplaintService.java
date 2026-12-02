package com.societyos.communications.application;

import com.societyos.communications.domain.CommunicationEnums.ComplaintPriority;
import com.societyos.communications.domain.CommunicationEnums.ComplaintStatus;
import com.societyos.communications.domain.CommunicationEnums.ComplaintUpdateType;
import com.societyos.communications.infrastructure.ComplaintRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.domain.NotificationEnums.NotificationCategory;
import com.societyos.shared.domain.NotificationEnums.NotificationPriority;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.notifications.NotificationService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Helpdesk Complaints, SLA routing, comments, feedback, and FAQs.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class ComplaintService {

    private static final String[] COMPLAINT_STAFF_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_CHAIRPERSON,
        ApiConstants.ROLE_COMMITTEE_MEMBER,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String[] COMPLAINT_ASSIGN_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String PARAM_COMPLAINT_ID = "complaintId";

    private final ComplaintRepository repository;
    private final NotificationService notificationService;
    private final FeatureFlagService featureFlagService;

    public ComplaintService(
            ComplaintRepository repository,
            NotificationService notificationService,
            FeatureFlagService featureFlagService) {
        this.repository = repository;
        this.notificationService = notificationService;
        this.featureFlagService = featureFlagService;
    }

    public List<Map<String, Object>> listComplaints() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.COMPLAINTS_HELPDESK.flagKey());
        boolean isStaff = actor.hasAnyRole(COMPLAINT_STAFF_ROLES);
        return repository.findComplaints(sid, isStaff ? null : actor.unitId()).stream()
            .map(repository::mapComplaint)
            .toList();
    }

    public Map<String, Object> getComplaint(String complaintId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.COMPLAINTS_HELPDESK.flagKey());
        UUID id = DbSupport.requireUuid(complaintId, PARAM_COMPLAINT_ID);
        Map<String, Object> complaint = repository.requireAuthorizedComplaint(
            actor, sid, id, actor.hasAnyRole(COMPLAINT_STAFF_ROLES), false
        );
        List<Map<String, Object>> updates = repository.findComplaintUpdates(id).stream()
            .map(repository::mapComplaintUpdate)
            .toList();
        Map<String, Object> out = repository.mapComplaint(complaint);
        out.put("updates", updates);
        return out;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> patchComplaint(String complaintId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID cid = DbSupport.requireUuid(complaintId, PARAM_COMPLAINT_ID);
        repository.requireAuthorizedComplaint(actor, sid, cid, actor.hasAnyRole(COMPLAINT_STAFF_ROLES), true);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String nextStatus = payload.get(ApiConstants.KEY_STATUS) != null
            ? DbSupport.requireEnum(payload.get(ApiConstants.KEY_STATUS), ComplaintStatus.class, ErrorCode.INVALID_STATUS.name(), ApiConstants.KEY_STATUS).name()
            : null;
        String assignee = DbSupport.str(payload.get("assignedTo"));
        String note = DbSupport.strOrDefault(payload.get("note"), DbSupport.str(payload.get("resolutionNote")));
        Map<String, Object> updated = repository.updateComplaintDetails(cid, sid, nextStatus, assignee, note);
        if (note != null && !note.isBlank()) {
            repository.insertComplaintUpdate(
                UUID.randomUUID(), cid, sid, actor.userId(), actor.fullName(), actor.activeRole(),
                DbSupport.strOrDefault(nextStatus, ComplaintStatus.UPDATED.name()), note
            );
        }
        return repository.mapComplaint(updated);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> feedbackComplaint(String complaintId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID cid = DbSupport.requireUuid(complaintId, PARAM_COMPLAINT_ID);
        repository.requireAuthorizedComplaint(actor, sid, cid, actor.hasAnyRole(COMPLAINT_STAFF_ROLES), true);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String msg = "Rating " + DbSupport.strOrDefault(payload.get("rating"), "5")
            + "/5: " + DbSupport.strOrDefault(payload.get("comment"), "Feedback recorded");
        repository.insertComplaintUpdate(
            UUID.randomUUID(), cid, sid, actor.userId(), actor.fullName(), actor.activeRole(),
            ComplaintStatus.CLOSED.name(), msg
        );
        return repository.mapComplaint(repository.closeComplaint(cid, sid));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createComplaint(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.COMPLAINTS_HELPDESK.flagKey());
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String ticketNo = CodeGenerator.nextReference(CodeGenerator.CodePrefix.CMP);
        String wing = CodeGenerator.extractWing(actor.unitLabel());
        String title = DbSupport.strOrDefault(
            payload.get(ApiConstants.KEY_TITLE),
            DbSupport.strOrDefault(payload.get("subject"), "Maintenance Request")
        );
        ComplaintPriority priority = DbSupport.enumOrDefault(
            payload.get("priority"), ComplaintPriority.class, ComplaintPriority.MEDIUM
        );
        Map<String, Object> created = repository.insertComplaint(
            id,
            sid,
            ticketNo,
            actor.unitId(),
            actor.unitLabel(),
            wing,
            actor.userId(),
            actor.fullName(),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "GENERAL"),
            title,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), ""),
            priority.name()
        );
        notificationService.broadcastSocietyRole(
            sid,
            List.of(ApiConstants.ROLE_FACILITY_MANAGER, ApiConstants.ROLE_SOCIETY_ADMIN),
            "New Helpdesk Ticket " + ticketNo,
            title,
            NotificationCategory.COMPLAINT,
            NotificationPriority.NORMAL
        );
        return repository.mapComplaint(created);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> commentComplaint(String complaintId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID cid = DbSupport.requireUuid(complaintId, PARAM_COMPLAINT_ID);
        repository.requireAuthorizedComplaint(actor, sid, cid, actor.hasAnyRole(COMPLAINT_STAFF_ROLES), false);
        UUID id = UUID.randomUUID();
        String msg = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_MESSAGE), "");
        repository.insertComplaintUpdate(
            id, cid, sid, actor.userId(), actor.fullName(), actor.activeRole(), ComplaintUpdateType.COMMENT.name(), msg
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), "added", true);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> assignComplaint(String complaintId, Map<String, Object> body) {
        TenantContext.requireAnyRole(COMPLAINT_ASSIGN_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(complaintId, PARAM_COMPLAINT_ID);
        String assignee = DbSupport.strOrDefault(DbSupport.safeBody(body).get("assignee"), "Facility Team");
        repository.assignComplaint(id, sid, assignee);
        return Map.of(ApiConstants.KEY_SUCCESS, true);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> reopenComplaint(String complaintId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(complaintId, PARAM_COMPLAINT_ID);
        repository.requireAuthorizedComplaint(actor, sid, id, actor.hasAnyRole(COMPLAINT_STAFF_ROLES), true);
        repository.reopenComplaint(id, sid);
        String reason = DbSupport.str(DbSupport.safeBody(body).get(ApiConstants.KEY_REASON));
        if (reason != null && !reason.isBlank()) {
            repository.insertComplaintUpdate(
                UUID.randomUUID(), id, sid, actor.userId(), actor.fullName(), actor.activeRole(),
                ComplaintUpdateType.REOPENED.name(), reason
            );
        }
        return Map.of("reopened", true);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateComplaintState(String complaintId, boolean escalate) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(complaintId, PARAM_COMPLAINT_ID);
        if (escalate) {
            TenantContext.requireAnyRole(COMPLAINT_STAFF_ROLES);
        } else {
            repository.requireAuthorizedComplaint(actor, sid, id, actor.hasAnyRole(COMPLAINT_STAFF_ROLES), true);
        }
        ComplaintStatus target = escalate ? ComplaintStatus.IN_PROGRESS : ComplaintStatus.RESOLVED;
        repository.updateComplaintResolutionState(id, sid, target);
        return Map.of(ApiConstants.KEY_SUCCESS, true);
    }

    public List<Map<String, Object>> listFaqs() {
        return repository.findFaqs(TenantContext.requireSocietyId());
    }
}
