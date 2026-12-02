package com.societyos.facilities.application;

import com.societyos.facilities.domain.FacilityEnums.ParkingIncidentStatus;
import com.societyos.facilities.domain.FacilityEnums.VehicleType;
import com.societyos.facilities.infrastructure.ParkingAndVehicleRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.infrastructure.TenantScopeSupport;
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
 * Application service for parking allocations, resident vehicles, visitor parking passes,
 * parking incidents/violations, RFID stickers, and barrier hardware readiness.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class ParkingAndVehicleService {

    private static final String KEY_VEHICLE_NUMBER = "vehicleNumber";
    private static final String KEY_SLOT_NUMBER = "slotNumber";
    private static final String KEY_SLOT_ID = "slotId";

    private final ParkingAndVehicleRepository repository;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;

    public ParkingAndVehicleService(
            ParkingAndVehicleRepository repository,
            TenantScopeSupport tenantScope,
            AuditService auditService) {
        this.repository = repository;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
    }

    public List<Map<String, Object>> listParkingSlots(String societyId) {
        return repository.findParkingSlots(tenantScope.resolveAndAuthorizeSociety(societyId));
    }

    public Map<String, Object> getParkingSlot(String societyId, String slotId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        UUID slId = DbSupport.requireUuid(slotId, KEY_SLOT_ID);
        return repository.findParkingSlotOrThrow(slId, sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createParkingSlot(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ADMIN_SECRETARIAT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String uLabel = DbSupport.str(payload.get(ApiConstants.KEY_UNIT_LABEL));
        return repository.insertParkingSlot(
            id,
            sid,
            DbSupport.strOrDefault(payload.get(KEY_SLOT_NUMBER), "P-" + (System.currentTimeMillis() % 1000)),
            DbSupport.strOrDefault(payload.get("zone"), "Basement B1"),
            DbSupport.strOrDefault(payload.get("slotType"), "COVERED_CAR"),
            DbSupport.boolVal(payload.get("evChargerAvailable"), false),
            tenantScope.resolveUnitIdNullable(sid, uLabel),
            uLabel,
            DbSupport.str(payload.get(KEY_VEHICLE_NUMBER))
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> requestSlotChange(String societyId, String slotId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        UUID slId = DbSupport.requireUuid(slotId, KEY_SLOT_ID);
        Map<String, Object> slot = repository.findParkingSlotOrThrow(slId, sid);
        String approvalNumber = CodeGenerator.nextReference(CodeGenerator.CodePrefix.APR);
        UUID approvalId = repository.insertSlotChangeApproval(
            sid,
            approvalNumber,
            actor.fullName(),
            actor.activeRole(),
            actor.unitId(),
            actor.unitLabel(),
            "Parking slot change requested for slot " + DbSupport.strOrDefault(slot.get("slot_number"), slotId),
            slId
        );
        auditService.record(
            sid, AuditAction.PARKING_SLOT_CHANGE_REQUESTED, AuditResourceType.PARKING_SLOT, slotId,
            "Requested parking slot change " + approvalNumber, Map.of("approvalId", approvalId.toString())
        );
        return Map.of("requested", true, KEY_SLOT_ID, slotId, "approvalId", approvalId.toString(), "approvalNumber", approvalNumber);
    }

    public List<Map<String, Object>> listParkingIncidents() {
        return repository.findParkingIncidents(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getParkingIncident(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID iid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        return repository.findParkingIncidentOrThrow(iid, sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> reportParkingIncident(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        return repository.insertParkingIncident(
            id,
            sid,
            DbSupport.str(payload.get(KEY_SLOT_NUMBER)),
            actor.userId(),
            actor.unitLabel(),
            DbSupport.str(payload.get(KEY_VEHICLE_NUMBER)),
            DbSupport.strOrDefault(payload.get("incidentType"), "UNAUTHORIZED_PARKING"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), "Blocked bay reported")
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateParkingIncidentStatus(String id, ParkingIncidentStatus status) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID iid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        return repository.updateParkingIncidentStatus(iid, sid, status, actor.userId());
    }

    public Object getUnitParking(String societyId, String unitId, boolean homeView) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        UUID uid = tenantScope.resolveUnitIdNullable(sid, unitId);
        List<Map<String, Object>> slots = repository.findParkingSlotsByUnit(sid, uid);
        if (homeView) {
            List<Map<String, Object>> vehicles = uid != null ? repository.findVehiclesByUnit(sid, uid) : List.of();
            return Map.of("slots", slots, "vehicles", vehicles, "unitId", uid != null ? uid.toString() : "");
        }
        return slots;
    }

    public Object getUnitVehicles(String societyId, String unitId, String vehicleId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        if (vehicleId != null) {
            UUID vid = DbSupport.requireUuid(vehicleId, "vehicleId");
            return repository.findVehicleOrThrow(vid, sid);
        }
        UUID uid = tenantScope.resolveUnitIdNullable(sid, unitId);
        return repository.findVehiclesByUnit(sid, uid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addUnitVehicle(String societyId, String unitId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID uid = tenantScope.resolveUnitIdNullable(sid, unitId);
        if (uid == null) {
            uid = tenantScope.resolveActorOrDefaultUnitId(actor, sid);
        }
        String regNo = DbSupport.str(payload.get("registrationNumber"));
        if (regNo == null || regNo.isBlank()) {
            throw SocietyOsException.of(ErrorCode.INVALID_VEHICLE, "registrationNumber is required");
        }
        VehicleType vType = DbSupport.enumOrDefault(payload.get("vehicleType"), VehicleType.class, VehicleType.CAR);
        return repository.insertVehicle(
            UUID.randomUUID(),
            sid,
            uid,
            regNo.trim().toUpperCase(),
            vType.name(),
            DbSupport.strOrDefault(payload.get("makeModel"), "Sedan"),
            DbSupport.strOrDefault(payload.get("color"), "White")
        );
    }

    public List<Map<String, Object>> listVisitorParkingPasses() {
        return repository.findVisitorParkingPasses(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getVisitorParkingPass(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID pid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        return repository.findVisitorParkingPassOrThrow(pid, sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createVisitorParkingPass(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID uid = tenantScope.resolveActorOrDefaultUnitId(actor, sid);
        return repository.insertVisitorParkingPass(
            UUID.randomUUID(),
            sid,
            uid,
            actor.unitLabel() != null ? actor.unitLabel() : ApiConstants.DEFAULT_UNIT_LABEL,
            DbSupport.strOrDefault(payload.get(KEY_SLOT_NUMBER), "VP-04"),
            DbSupport.strOrDefault(payload.get("visitorName"), "Guest"),
            DbSupport.strOrDefault(payload.get(KEY_VEHICLE_NUMBER), "KA01AB0000")
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateVisitorParkingPass(String id, boolean cancel) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID pid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        boolean isMgr = actor.hasAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return repository.updateVisitorParkingPass(pid, sid, isMgr, actor.unitId(), cancel);
    }

    public List<Map<String, Object>> listParkingViolations() {
        return repository.findParkingViolations(TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> listVehicleStickers() {
        return repository.findVehicleStickers(TenantContext.requireSocietyId());
    }

    public Map<String, Object> lookupVehicles(String query) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        List<Map<String, Object>> matches = query == null || query.isBlank()
            ? List.of()
            : repository.lookupVehicles(sid, "%" + query.trim() + "%");
        return Map.of("matches", matches);
    }

    public Map<String, Object> getParkingHardwareReadiness(String societyId) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        Map<String, Object> kpis = repository.computeParkingHardwareReadiness(sid);
        long rfids = DbSupport.longVal(kpis.get("rfid_count"), 0L);
        long devs = DbSupport.longVal(kpis.get("device_count"), 0L);
        return Map.of(
            "ready", devs > 0,
            "connectedDevices", devs,
            "registeredRfidTags", rfids,
            "anprEnabled", true
        );
    }

    public Map<String, Object> getParkingRules() {
        TenantContext.requireSocietyId();
        return Map.of("maxVehiclesPerUnit", 2, "visitorFreeHours", 4, "evChargingTariffPerKwh", 9.5);
    }
}
