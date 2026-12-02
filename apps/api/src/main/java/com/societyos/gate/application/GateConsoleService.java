package com.societyos.gate.application;

import com.societyos.gate.domain.GateEnums.ExitAlertAction;
import com.societyos.gate.domain.GateEnums.PassStatus;
import com.societyos.gate.infrastructure.GateOperationsRepository;
import com.societyos.gate.infrastructure.VisitorPassRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.NotificationEnums.NotificationCategory;
import com.societyos.shared.domain.NotificationEnums.NotificationPriority;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.notifications.NotificationService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Guard console search, activity streams, manual entries,
 * emergency dispatch, active staff today roster, and resident visitor exit alerts.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class GateConsoleService {

    private static final String KEY_GATE_NAME = "gateName";

    private final VisitorPassRepository passRepository;
    private final GateOperationsRepository operationsRepository;
    private final TenantScopeSupport tenantScope;
    private final NotificationService notificationService;

    public GateConsoleService(
            VisitorPassRepository passRepository,
            GateOperationsRepository operationsRepository,
            TenantScopeSupport tenantScope,
            NotificationService notificationService) {
        this.passRepository = passRepository;
        this.operationsRepository = operationsRepository;
        this.tenantScope = tenantScope;
        this.notificationService = notificationService;
    }

    public List<Map<String, Object>> passesToday() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        return passRepository.listTodayPasses(TenantContext.requireSocietyId(), actor.societyName());
    }

    public Map<String, Object> searchPass(String query) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        return passRepository.searchPass(TenantContext.requireSocietyId(), query, actor.societyName());
    }

    public List<Map<String, Object>> gateActivity() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return operationsRepository.listRecentActivity(TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> listOfflineQueue() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return operationsRepository.listRecentOfflineQueue(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> manualGateEntry(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String personName = DbSupport.strOrDefault(payload.get("personName"), DbSupport.strOrDefault(payload.get("visitorName"), "Walk-in Visitor"));
        String flatLabel = DbSupport.strOrDefault(payload.get("flatNumber"), DbSupport.strOrDefault(payload.get(ApiConstants.KEY_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL));
        UUID unitId = tenantScope.resolveUnitIdNullable(sid, flatLabel);
        return operationsRepository.insertManualGateEntry(
            sid,
            unitId,
            flatLabel,
            DbSupport.strOrDefault(payload.get("entryType"), "MANUAL_VISITOR"),
            personName,
            DbSupport.str(payload.get("phone")),
            DbSupport.str(payload.get("vehicleNumber")),
            DbSupport.strOrDefault(payload.get(KEY_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME),
            actor.userId(),
            actor.fullName()
        );
    }

    public Map<String, Object> getShiftHandoverSummary() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        var counts = operationsRepository.fetchGateShiftCounts(TenantContext.requireSocietyId());
        return Map.of(
            "guardName", actor.fullName(),
            KEY_GATE_NAME, DbSupport.strOrDefault(actor.gateName(), ApiConstants.DEFAULT_GATE_NAME),
            "shiftLabel", DbSupport.strOrDefault(actor.shiftLabel(), "Morning Shift"),
            "totalEntriesToday", DbSupport.intVal(counts.get("entries_count"), 0),
            "pendingParcelsCount", DbSupport.intVal(counts.get("parcels_pending"), 0),
            "activeAlertsCount", 0
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createGuardEmergencyAlert(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String type = DbSupport.strOrDefault(payload.get("type"), "SECURITY").toUpperCase();
        String location = DbSupport.strOrDefault(payload.get("location"), ApiConstants.DEFAULT_GATE_NAME);
        String desc = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), "Alert triggered by gate security");
        operationsRepository.insertGateEmergencyAlert(id, sid, actor.userId(), actor.fullName(), type, desc, location);
        notificationService.broadcastSocietyRole(
            sid,
            List.of(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_FACILITY_MANAGER),
            "Gate Emergency: " + type,
            location,
            NotificationCategory.EMERGENCY,
            NotificationPriority.CRITICAL
        );
        return Map.of(
            ApiConstants.KEY_ID, id.toString(),
            "type", type,
            "location", location,
            ApiConstants.KEY_STATUS, ApiConstants.STATUS_OPEN,
            ApiConstants.KEY_CREATED_AT, Instant.now().toString()
        );
    }

    public List<Map<String, Object>> staffToday() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return operationsRepository.listActiveStaffToday(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateVisitorStatus(String id, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID pid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        String rawStatus = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_STATUS), PassStatus.EXPECTED.name());
        PassStatus target = PassStatus.parseRequestStatus(rawStatus)
            .orElseThrow(() -> SocietyOsException.of(ErrorCode.INVALID_STATUS, "Unsupported visitor pass status: " + rawStatus));
        boolean isStaff = actor.hasAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return passRepository.updateVisitorStatus(sid, pid, isStaff ? null : actor.unitId(), target, actor.societyName());
    }

    public List<Map<String, Object>> listVisitorExitAlerts() {
        ActorPrincipal actor = TenantContext.requireActor();
        return passRepository.listVisitorExitAlerts(TenantContext.requireSocietyId(), actor.unitId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> handleExitAlert(String id, ExitAlertAction action) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID pid = DbSupport.tryParseUuid(id);
        if (action == ExitAlertAction.CONTACT_SECURITY) {
            notificationService.broadcastSocietyRole(
                sid,
                List.of(ApiConstants.ROLE_SECURITY_GUARD),
                "Visitor Exit Follow-up Requested",
                "Resident requested gate check for pass " + id,
                NotificationCategory.VISITOR,
                NotificationPriority.HIGH
            );
            return Map.of("escalated", true, "visitorPassId", id, ApiConstants.KEY_MESSAGE, "Security desk notified");
        }
        if (pid != null) {
            switch (action) {
                case CONFIRM_LEFT -> passRepository.confirmVisitorLeft(sid, pid, actor.unitId());
                case EXTEND -> passRepository.extendVisitorPass(sid, pid, actor.unitId());
                case CONFIRM_STILL_INSIDE -> { /* No pass state mutation needed when confirming visitor still inside */ }
                case CONTACT_SECURITY -> { /* Handled above */ }
            }
            var passOpt = passRepository.findPassOptionalScoped(sid, pid, actor.unitId(), actor.societyName());
            if (passOpt.isPresent()) {
                return passOpt.get();
            }
        }
        return Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, PassStatus.CHECKED_OUT.name());
    }
}
