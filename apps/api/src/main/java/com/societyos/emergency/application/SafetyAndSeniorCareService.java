package com.societyos.emergency.application;

import com.societyos.emergency.domain.EmergencyEnums.CheckInStatus;
import com.societyos.emergency.domain.EmergencyEnums.ContactType;
import com.societyos.emergency.domain.EmergencyEnums.DrillType;
import com.societyos.emergency.infrastructure.SafetyAndSeniorCareRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Application service for ICE emergency contacts, senior-care wellness check-ins and inactivity alerts,
 * emergency volunteers, safety instructions, and safety drills.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class SafetyAndSeniorCareService {

    private static final String DEFAULT_PHONE = "+919000000001";

    private final SafetyAndSeniorCareRepository repository;
    private final AuditService auditService;

    public SafetyAndSeniorCareService(
            SafetyAndSeniorCareRepository repository,
            AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    public List<Map<String, Object>> listContacts() {
        ActorPrincipal actor = TenantContext.requireActor();
        return repository.findContacts(TenantContext.requireSocietyId(), actor.userId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addContact(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        ContactType contactType = DbSupport.enumOrDefault(
            DbSupport.str(payload.get("contactType")), ContactType.class, ContactType.PERSONAL
        );
        return repository.insertContact(
            id,
            societyId,
            actor.unitId(),
            actor.userId(),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "ICE Contact"),
            DbSupport.strOrDefault(payload.get("relationship"), "FAMILY"),
            DbSupport.strOrDefault(payload.get("phone"), DEFAULT_PHONE),
            contactType.name(),
            DbSupport.boolVal(payload.get("isPrimary"), false)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateContact(String contactId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(contactId, "contactId");
        Map<String, Object> payload = DbSupport.safeBody(body);
        boolean isAdmin = actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        return repository.updateContact(
            id,
            societyId,
            actor.userId(),
            isAdmin,
            DbSupport.str(payload.get(ApiConstants.KEY_NAME)),
            DbSupport.str(payload.get("relationship"))
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> deleteContact(String contactId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(contactId, "contactId");
        boolean isAdmin = actor.hasAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        repository.deleteContact(id, societyId, actor.userId(), isAdmin);
        return Map.of("deleted", true);
    }

    public List<Map<String, Object>> listSeniorCare() {
        return repository.findSeniorCareProfiles(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> seniorCheckInByProfile(String profileId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID pid = DbSupport.requireUuid(profileId, "profileId");
        repository.lockSeniorCareProfileOrThrow(pid, societyId);
        CheckInStatus status = DbSupport.enumOrDefault(
            body != null ? DbSupport.str(body.get(ApiConstants.KEY_STATUS)) : null,
            CheckInStatus.class,
            CheckInStatus.OK
        );
        String moodNote = body != null ? DbSupport.str(body.get("moodNote")) : null;
        repository.recordSeniorCheckIn(UUID.randomUUID(), pid, societyId, status, moodNote, actor.userId());
        return Map.of("checkedIn", true, "profileId", profileId);
    }

    public Map<String, Object> getSeniorCareProfile() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        return repository.findLatestSeniorCareProfile(societyId, false)
            .map(row -> repository.mapSeniorProfile(row, actor))
            .orElseGet(() -> repository.mapDefaultSeniorProfile(actor));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateSeniorCareProfile(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String preferredHelp = DbSupport.str(payload.get("preferred_help_type"));
        Optional<Map<String, Object>> existing = repository.findLatestSeniorCareProfile(societyId, true);
        UUID id;
        if (existing.isEmpty()) {
            UUID unitId = actor.unitId();
            if (unitId == null) {
                unitId = repository.findAnyUnitId(societyId)
                    .orElseThrow(() -> SocietyOsException.of(ErrorCode.UNIT_NUMBER_REQUIRED, "No unit registered to attach senior care profile"));
            }
            id = UUID.randomUUID();
            repository.insertSeniorCareProfile(id, societyId, unitId, actor.userId(), actor.fullName(), preferredHelp);
        } else {
            id = (UUID) existing.get().get(ApiConstants.KEY_ID);
            repository.updateSeniorCareNotes(id, preferredHelp);
        }
        return repository.mapSeniorProfile(repository.findSeniorCareProfileByIdOrThrow(id), actor);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> submitSeniorCheckIn(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        UUID checkinId = UUID.randomUUID();
        repository.findLatestSeniorCareProfile(societyId, true).ifPresent(profile -> {
            UUID profileId = (UUID) profile.get(ApiConstants.KEY_ID);
            String moodNote = body != null ? DbSupport.str(body.get("moodNote")) : "Daily check-in completed";
            repository.recordSeniorCheckIn(checkinId, profileId, societyId, CheckInStatus.OK, moodNote, actor.userId());
        });
        return Map.of(
            ApiConstants.KEY_ID, checkinId.toString(),
            ApiConstants.KEY_STATUS, CheckInStatus.CHECKED_IN.name(),
            "check_in_time", Instant.now().toString()
        );
    }

    public List<Map<String, Object>> listSeniorCheckIns() {
        return repository.findSeniorCheckIns(TenantContext.requireSocietyId(), 20);
    }

    public List<Map<String, Object>> listInactivityAlerts() {
        UUID sid = TenantContext.requireSocietyId();
        return repository.findInactivityAlerts(sid).stream()
            .map(row -> Map.<String, Object>of(
                ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)),
                "residentName", DbSupport.strOrDefault(row.get("resident_name"), "Resident"),
                ApiConstants.KEY_UNIT_ID, DbSupport.str(row.get(ApiConstants.COL_UNIT_ID)),
                "missedCheckinsCount", DbSupport.intVal(row.get("missed_checkins_count"), 0),
                "lastCheckinAt", DbSupport.strOrDefault(DbSupport.iso(row.get("last_checkin_at")), "never"),
                ApiConstants.KEY_STATUS, ApiConstants.STATUS_OPEN
            ))
            .toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> acknowledgeSubAction(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID targetId = DbSupport.tryParseUuid(id);
        int updated = targetId != null ? repository.acknowledgeProfileInactivity(targetId, sid) : 0;
        auditService.record(
            sid,
            AuditAction.INACTIVITY_ALERT_ACKNOWLEDGED,
            AuditResourceType.SENIOR_CARE_PROFILE,
            id,
            "Acknowledged senior care alert / escalation sub-action",
            Map.of("profileUpdated", updated > 0)
        );
        return Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_ID, id, "acknowledgedAt", Instant.now().toString());
    }

    public List<Map<String, Object>> listDrills() {
        return repository.findSafetyDrills(TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> listVolunteers() {
        return repository.findVolunteers(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> registerVolunteer(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String skill = DbSupport.strOrDefault(payload.get("volunteer_type"), "FIRST_AID");
        repository.insertVolunteer(
            id, societyId, actor.userId(), actor.fullName(),
            DbSupport.strOrDefault(actor.phoneE164(), DEFAULT_PHONE),
            DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL),
            skill
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_NAME, actor.fullName(), "availability", "AVAILABLE");
    }

    public Map<String, Object> getVolunteerAlert(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID volId = DbSupport.tryParseUuid(id);
        var volOpt = volId != null ? repository.findVolunteerOptional(volId, sid) : Optional.<Map<String, Object>>empty();
        return Map.of(
            ApiConstants.KEY_ID, id,
            "volunteerName", volOpt.map(v -> DbSupport.str(v.get(ApiConstants.KEY_NAME))).orElse("Responder Team"),
            "available", volOpt.map(v -> DbSupport.boolVal(v.get("available"), true)).orElse(true),
            ApiConstants.KEY_STATUS, "ALERTED",
            "alerted_at", Instant.now().toString()
        );
    }

    public List<Map<String, Object>> getSafetyInstructions() {
        TenantContext.requireActor();
        return List.of(
            Map.of(
                ApiConstants.KEY_ID, "inst-fire",
                ApiConstants.KEY_CATEGORY, "FIRE",
                ApiConstants.KEY_TITLE, "Fire Evacuation Protocol",
                "steps", List.of("Use staircase only; do not enter lifts.", "Assemble at Central Lawn assembly point.")
            ),
            Map.of(
                ApiConstants.KEY_ID, "inst-med",
                ApiConstants.KEY_CATEGORY, "MEDICAL",
                ApiConstants.KEY_TITLE, "Medical First-Aid Response",
                "steps", List.of("Trigger SOS button to dispatch Gate First-Aid Kit.", "Guard opens Main Boom Barrier for ambulance.")
            )
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createSafetyDrill(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        DrillType drillType = DbSupport.enumOrDefault(DbSupport.str(payload.get("drillType")), DrillType.class, DrillType.FIRE);
        String title = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Quarterly Fire Evacuation Drill");
        repository.insertSafetyDrill(id, societyId, drillType, title, DbSupport.str(payload.get("summary")), actor.fullName());
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_COMPLETED);
    }
}
