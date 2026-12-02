package com.societyos.emergency.application;

import com.societyos.emergency.domain.EmergencyEnums.EmergencySeverity;
import com.societyos.emergency.domain.EmergencyEnums.IncidentStatus;
import com.societyos.emergency.domain.EmergencyEnums.TimelineEventType;
import com.societyos.emergency.infrastructure.EmergencyIncidentRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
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

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service managing emergency incidents, SOS alerts, responder triage,
 * incident timelines, society safety broadcasts, and post-incident reviews.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class EmergencyIncidentService {

    private static final List<String> SOS_FIRST_RESPONDERS = List.of(
        ApiConstants.ROLE_SECURITY_GUARD,
        ApiConstants.ROLE_SECURITY_SUPERVISOR,
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_FACILITY_MANAGER
    );
    private static final List<String> ESCALATION_RECIPIENTS = List.of(
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_CHAIRPERSON,
        ApiConstants.ROLE_SECRETARY
    );
    private static final String[] BROADCAST_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_CHAIRPERSON,
        ApiConstants.ROLE_SECURITY_SUPERVISOR,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String PARAM_INCIDENT_ID = "incidentId";
    private static final String KEY_SEVERITY = "severity";
    private static final String TYPE_MEDICAL = "MEDICAL";
    private static final int DEFAULT_BROADCAST_RECIPIENTS = 120;

    private final EmergencyIncidentRepository repository;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final FeatureFlagService featureFlagService;

    public EmergencyIncidentService(
            EmergencyIncidentRepository repository,
            AuditService auditService,
            NotificationService notificationService,
            FeatureFlagService featureFlagService) {
        this.repository = repository;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.featureFlagService = featureFlagService;
    }

    public List<Map<String, Object>> listIncidents() {
        UUID societyId = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(societyId, FeatureCatalog.EMERGENCY_SOS.flagKey());
        return repository.findAllIncidents(societyId).stream()
            .map(repository::mapIncidentSummary)
            .toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> triggerEmergency(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(societyId, FeatureCatalog.EMERGENCY_SOS.flagKey());
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String type = DbSupport.strOrDefault(
            payload.get("emergencyType"),
            DbSupport.strOrDefault(payload.get("type"), "SECURITY_SOS")
        );
        EmergencySeverity severity = DbSupport.enumOrDefault(
            DbSupport.str(payload.get(KEY_SEVERITY)), EmergencySeverity.class, EmergencySeverity.CRITICAL
        );
        String location = DbSupport.strOrDefault(
            payload.get("location"),
            actor.unitLabel() != null ? "Unit " + actor.unitLabel() : ApiConstants.DEFAULT_GATE_NAME
        );
        String title = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), type + " Alert at " + location);
        String description = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), "Immediate assistance requested");

        repository.insertIncident(
            id, societyId, actor.unitId(), actor.unitLabel(), actor.userId(), actor.fullName(),
            type, severity, title, description, location
        );
        repository.insertTimelineEvent(
            id, societyId, actor.userId(), actor.fullName(),
            TimelineEventType.TRIGGERED.name(),
            "SOS triggered at " + location + " (" + severity.name() + ")"
        );
        notificationService.broadcastSocietyRole(
            societyId,
            SOS_FIRST_RESPONDERS,
            "SOS ALERT: " + type,
            actor.fullName() + " triggered " + severity.name() + " alert at " + location,
            NotificationCategory.EMERGENCY,
            NotificationPriority.CRITICAL
        );
        auditService.record(
            societyId, AuditAction.EMERGENCY_TRIGGERED, AuditResourceType.EMERGENCY_INCIDENT, id.toString(),
            title, Map.of(KEY_SEVERITY, severity.name(), "location", location)
        );
        return repository.mapIncidentSummary(repository.findIncidentByIdOrThrow(id));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> acknowledgeIncident(String incidentId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(incidentId, PARAM_INCIDENT_ID);
        repository.lockIncidentOrThrow(id, societyId);
        repository.markIncidentAcknowledged(id, societyId, actor.userId(), actor.fullName());
        repository.insertTimelineEvent(
            id, societyId, actor.userId(), actor.fullName(),
            TimelineEventType.ACKNOWLEDGED.name(),
            "Acknowledged by " + actor.fullName()
        );
        return repository.mapIncidentSummary(repository.findIncidentByIdOrThrow(id));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> escalateIncident(String incidentId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(incidentId, PARAM_INCIDENT_ID);
        repository.lockIncidentOrThrow(id, societyId);
        repository.markIncidentEscalated(id, societyId);
        String reason = body != null
            ? DbSupport.strOrDefault(body.get(ApiConstants.KEY_REASON), "SLA timeout / severity escalation")
            : "Escalated by responder";
        repository.insertTimelineEvent(
            id, societyId, actor.userId(), actor.fullName(),
            TimelineEventType.ESCALATED.name(),
            "Escalated: " + reason
        );
        notificationService.broadcastSocietyRole(
            societyId, ESCALATION_RECIPIENTS, "ESCALATED SOS INCIDENT", reason,
            NotificationCategory.EMERGENCY, NotificationPriority.CRITICAL
        );
        auditService.record(
            societyId, AuditAction.EMERGENCY_ESCALATED, AuditResourceType.EMERGENCY_INCIDENT, id.toString(), reason, Map.of()
        );
        return repository.mapIncidentSummary(repository.findIncidentByIdOrThrow(id));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> resolveIncident(String incidentId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(incidentId, PARAM_INCIDENT_ID);
        repository.lockIncidentOrThrow(id, societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        boolean falseAlarm = DbSupport.boolVal(payload.get("falseAlarm"), false);
        IncidentStatus targetStatus = falseAlarm ? IncidentStatus.FALSE_ALARM : IncidentStatus.RESOLVED;
        TimelineEventType eventType = falseAlarm ? TimelineEventType.FALSE_ALARM : TimelineEventType.RESOLVED;
        String notes = DbSupport.strOrDefault(payload.get("resolutionNotes"), "Incident closed by responder");
        repository.markIncidentResolved(id, societyId, targetStatus, falseAlarm, notes);
        repository.insertTimelineEvent(id, societyId, actor.userId(), actor.fullName(), eventType.name(), notes);
        return repository.mapIncidentSummary(repository.findIncidentByIdOrThrow(id));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> sendBroadcast(Map<String, Object> body) {
        TenantContext.requireAnyRole(BROADCAST_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String title = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Urgent Society Safety Alert");
        String message = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_MESSAGE), "Please follow security advisories.");
        EmergencySeverity severity = DbSupport.enumOrDefault(
            DbSupport.str(payload.get(KEY_SEVERITY)), EmergencySeverity.class, EmergencySeverity.CRITICAL
        );
        repository.insertBroadcast(id, societyId, title, message, severity, actor.userId(), DEFAULT_BROADCAST_RECIPIENTS);
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_TITLE, title, ApiConstants.KEY_STATUS, "SENT");
    }

    public Map<String, Object> getEmergencyDashboard() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        List<Map<String, Object>> rows = repository.findRecentIncidents(societyId, 20);
        List<Map<String, Object>> mapped = rows.stream().map(repository::mapIncidentConsole).toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("societyName", DbSupport.strOrDefault(actor.societyName(), "Society"));
        out.put("activeCount", (int) rows.stream()
            .filter(r -> !ApiConstants.STATUS_RESOLVED.equals(r.get(ApiConstants.KEY_STATUS))
                && !IncidentStatus.FALSE_ALARM.name().equals(r.get(ApiConstants.KEY_STATUS)))
            .count());
        out.put("medicalCount", countByType(rows, TYPE_MEDICAL));
        out.put("fireCount", countByType(rows, "FIRE"));
        out.put("liftCount", countByType(rows, "LIFT"));
        out.put("securityCount", countByType(rows, "SECURITY"));
        out.put("recentIncidents", mapped);
        return out;
    }

    public List<Map<String, Object>> listActiveEmergencies() {
        return repository.findActiveIncidents(TenantContext.requireSocietyId()).stream()
            .map(repository::mapIncidentConsole)
            .toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> triggerSos(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = UUID.randomUUID();
        String flat = body != null
            ? DbSupport.strOrDefault(body.get("flat_number"), DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL))
            : DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL);
        String note = body != null
            ? DbSupport.strOrDefault(body.get("note"), "Immediate SOS alert triggered by resident")
            : "Immediate SOS alert";

        repository.insertIncident(
            id, societyId, actor.unitId(), flat, actor.userId(), actor.fullName(),
            TYPE_MEDICAL, EmergencySeverity.CRITICAL, "SOS Medical Emergency at " + flat, note, flat
        );
        repository.insertTimelineEvent(
            id, societyId, actor.userId(), actor.fullName(), TimelineEventType.SOS_TRIGGERED.name(), note
        );
        notificationService.broadcastSocietyRole(
            societyId,
            SOS_FIRST_RESPONDERS,
            "SOS ALERT: " + flat,
            note,
            NotificationCategory.EMERGENCY,
            NotificationPriority.CRITICAL
        );
        return repository.mapIncidentConsole(repository.findIncidentByIdOrThrow(id));
    }

    public Map<String, Object> getIncidentDetail(String id) {
        UUID societyId = TenantContext.requireSocietyId();
        UUID incidentId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        return repository.mapIncidentConsole(repository.findIncidentOrThrow(incidentId, societyId));
    }

    public List<Map<String, Object>> getTimeline(String id) {
        UUID societyId = TenantContext.requireSocietyId();
        UUID incidentId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        return repository.findTimelineRows(incidentId, societyId).stream()
            .map(repository::mapTimelineEntry)
            .toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addTimeline(String id, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID incidentId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        repository.findIncidentOrThrow(incidentId, societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String eventType = DbSupport.strOrDefault(payload.get("event_type"), TimelineEventType.RESPONDER_NOTE.name());
        String note = DbSupport.strOrDefault(
            payload.get("note"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_MESSAGE), "Update added")
        );
        UUID evId = repository.insertTimelineEvent(incidentId, societyId, actor.userId(), actor.fullName(), eventType, note);
        return Map.of(
            ApiConstants.KEY_ID, evId.toString(),
            "incident_id", id,
            "timestamp", Instant.now().toString(),
            "actor_id", actor.userId().toString(),
            "actor_name", actor.fullName(),
            "actor_role", actor.activeRole(),
            "event_type", eventType,
            "note", note,
            "source", "APP"
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> markIncidentStep(String id, boolean markSafe) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID incidentId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        repository.lockIncidentOrThrow(incidentId, societyId);
        IncidentStatus targetStatus = markSafe ? IncidentStatus.RESOLVED : IncidentStatus.DISPATCHED;
        repository.updateIncidentStepStatus(incidentId, societyId, targetStatus);
        repository.insertTimelineEvent(
            incidentId, societyId, actor.userId(), actor.fullName(),
            markSafe ? TimelineEventType.MARKED_SAFE.name() : TimelineEventType.RESPONDER_REACHED.name(),
            markSafe ? "Resident confirmed safe" : "Guard reached incident location"
        );
        return repository.mapIncidentConsole(repository.findIncidentByIdOrThrow(incidentId));
    }

    public List<Map<String, Object>> myHistory() {
        return repository.findRecentIncidents(TenantContext.requireSocietyId(), 30).stream()
            .map(repository::mapIncidentConsole)
            .toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createPostIncidentReview(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID societyId = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        auditService.record(
            societyId,
            AuditAction.POST_INCIDENT_REVIEW,
            AuditResourceType.EMERGENCY,
            DbSupport.strOrDefault(payload.get(PARAM_INCIDENT_ID), "na"),
            "Recorded post-incident review",
            payload
        );
        return Map.of(ApiConstants.KEY_ID, UUID.randomUUID().toString(), ApiConstants.KEY_STATUS, "RECORDED");
    }

    public Map<String, Object> getEmergencySettings() {
        TenantContext.requireSocietyId();
        return Map.of("autoEscalateMinutes", 3, "notifyVolunteers", true, "sirenEnabled", true);
    }

    public List<Map<String, Object>> getEmergencyAuditLogs() {
        return auditService.listAuditLogs(TenantContext.requireSocietyId(), 30);
    }

    private int countByType(List<Map<String, Object>> rows, String expectedType) {
        return (int) rows.stream()
            .filter(r -> expectedType.equalsIgnoreCase(DbSupport.str(r.get("emergency_type"))))
            .count();
    }
}
