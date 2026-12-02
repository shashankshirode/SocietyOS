package com.societyos.facilities.infrastructure;

import com.societyos.facilities.domain.FacilityEnums.ParkingIncidentStatus;
import com.societyos.facilities.domain.FacilityEnums.VisitorParkingStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence repository for parking slots, slot change approvals, resident vehicles,
 * visitor parking passes, parking incidents, stickers, and gate readiness.
 */
@Repository
public class ParkingAndVehicleRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String PARAM_IS_MGR = "isMgr";
    private static final String PARAM_STATUS = "status";
    private static final String PARAM_ULABEL = "ulabel";
    private static final String ERR_SLOT_NOT_FOUND = "PARKING_SLOT_NOT_FOUND";
    private static final String MSG_SLOT_NOT_FOUND = "Parking slot not found";
    private static final String ERR_VEHICLE_NOT_FOUND = "VEHICLE_NOT_FOUND";
    private static final String MSG_VEHICLE_NOT_FOUND = "Vehicle not found";
    private static final String ERR_PARKING_INCIDENT_NOT_FOUND = "PARKING_INCIDENT_NOT_FOUND";
    private static final String MSG_PARKING_INCIDENT_NOT_FOUND = "Parking incident not found";
    private static final String ERR_PASS_NOT_FOUND = "PASS_NOT_FOUND";
    private static final String MSG_PASS_NOT_FOUND = "Visitor parking pass not found";
    private static final String CONNECTED_STATUS = "CONNECTED";

    private static final String SQL_FIND_SLOTS =
        "SELECT * FROM parking_slot WHERE society_id = :sid ORDER BY slot_number";

    private static final String SQL_FIND_SLOTS_BY_UNIT =
        "SELECT * FROM parking_slot WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR assigned_unit_id = :uid) ORDER BY slot_number";

    private static final String SQL_FIND_SLOT_BY_ID =
        "SELECT * FROM parking_slot WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_SLOT = """
        INSERT INTO parking_slot (id, society_id, slot_number, zone, slot_type, ev_charger_available,
                                  assigned_unit_id, assigned_unit_label, vehicle_number)
        VALUES (:id, :sid, :slot, :zone, :stype, :ev, :uid, :ulabel, :veh)
        """;

    private static final String SQL_INSERT_SLOT_CHANGE_APPROVAL = """
        INSERT INTO approval_item (id, society_id, approval_number, approval_type, requested_by, requested_by_role,
                                   unit_id, unit_number, priority, status, assigned_role, summary, reference_entity_type, reference_entity_id)
        VALUES (:id, :sid, :num, 'PARKING_SLOT_CHANGE', :by, :byRole, :uid, :ulabel, 'NORMAL', 'PENDING',
                :assignedRole, :summary, 'PARKING_SLOT', :refId)
        """;

    private static final String SQL_FIND_VEHICLES_BY_UNIT =
        "SELECT * FROM vehicle WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC";

    private static final String SQL_FIND_VEHICLE_BY_ID =
        "SELECT * FROM vehicle WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_VEHICLE = """
        INSERT INTO vehicle (id, society_id, unit_id, registration_number, vehicle_type, make_model, color)
        VALUES (:id, :sid, :uid, :reg, :vt, :mm, :col)
        """;

    private static final String SQL_LOOKUP_VEHICLES = """
        SELECT v.*, un.unit_number
        FROM vehicle v
        LEFT JOIN unit un ON un.id = v.unit_id
        WHERE v.society_id = :sid AND upper(v.registration_number) LIKE upper(:q)
        """;

    private static final String SQL_FIND_INCIDENTS =
        "SELECT * FROM parking_incident WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_INCIDENT_BY_ID =
        "SELECT * FROM parking_incident WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_INCIDENT = """
        INSERT INTO parking_incident (id, society_id, slot_number, reported_by_user_id, unit_label, vehicle_number, incident_type, description)
        VALUES (:id, :sid, :slot, :by, :ulabel, :veh, :type, :desc)
        """;

    private static final String SQL_UPDATE_INCIDENT_STATUS =
        "UPDATE parking_incident SET status = :status, resolved_by = :by, resolved_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_VISITOR_PASSES =
        "SELECT * FROM visitor_parking_pass WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_VISITOR_PASS_BY_ID =
        "SELECT * FROM visitor_parking_pass WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_VISITOR_PASS = """
        INSERT INTO visitor_parking_pass (id, society_id, unit_id, unit_label, slot_number, visitor_name, vehicle_number)
        VALUES (:id, :sid, :uid, :ul, :slot, :vn, :veh)
        """;

    private static final String SQL_CANCEL_VISITOR_PASS =
        "UPDATE visitor_parking_pass SET status = :status WHERE id = :id AND society_id = :sid AND (:isMgr = TRUE OR unit_id = :uid)";

    private static final String SQL_EXTEND_VISITOR_PASS =
        "UPDATE visitor_parking_pass SET valid_until = valid_until + interval '4 hours' WHERE id = :id AND society_id = :sid AND (:isMgr = TRUE OR unit_id = :uid)";

    private static final String SQL_FIND_VIOLATIONS =
        "SELECT * FROM parking_violation WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_STICKERS =
        "SELECT * FROM vehicle_sticker WHERE society_id = :sid ORDER BY issued_at DESC";

    private static final String SQL_HARDWARE_READINESS = """
        SELECT
            (SELECT COUNT(*) FROM rfid_tag WHERE society_id = :sid) AS rfid_count,
            (SELECT COUNT(*) FROM hardware_device WHERE society_id = :sid AND enabled = TRUE AND connection_status = :connStatus) AS device_count
        """;

    private final DbSupport db;

    public ParkingAndVehicleRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findParkingSlots(UUID societyId) {
        return db.queryList(SQL_FIND_SLOTS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findParkingSlotsByUnit(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_FIND_SLOTS_BY_UNIT,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        );
    }

    public Map<String, Object> findParkingSlotOrThrow(UUID slotId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_SLOT_BY_ID, Map.of(ApiConstants.KEY_ID, slotId, PARAM_SID, societyId), ERR_SLOT_NOT_FOUND, MSG_SLOT_NOT_FOUND);
    }

    public Map<String, Object> insertParkingSlot(
            UUID id,
            UUID societyId,
            String slotNumber,
            String zone,
            String slotType,
            boolean evChargerAvailable,
            UUID assignedUnitId,
            String unitLabel,
            String vehicleNumber) {
        db.update(
            SQL_INSERT_SLOT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("slot", slotNumber)
                .addValue("zone", zone)
                .addValue("stype", slotType)
                .addValue("ev", evChargerAvailable)
                .addValue(PARAM_UID, assignedUnitId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("veh", vehicleNumber)
        );
        return findParkingSlotOrThrow(id, societyId);
    }

    public UUID insertSlotChangeApproval(
            UUID societyId,
            String approvalNumber,
            String requestedBy,
            String requestedByRole,
            UUID unitId,
            String unitLabel,
            String summary,
            UUID slotId) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_SLOT_CHANGE_APPROVAL,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("num", approvalNumber)
                .addValue("by", requestedBy)
                .addValue("byRole", requestedByRole)
                .addValue(PARAM_UID, unitId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("assignedRole", ApiConstants.ROLE_FACILITY_MANAGER)
                .addValue("summary", summary)
                .addValue("refId", slotId)
        );
        return id;
    }

    public List<Map<String, Object>> findVehiclesByUnit(UUID societyId, UUID unitId) {
        return db.queryList(
            SQL_FIND_VEHICLES_BY_UNIT,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId)
        );
    }

    public Map<String, Object> findVehicleOrThrow(UUID vehicleId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_VEHICLE_BY_ID, Map.of(ApiConstants.KEY_ID, vehicleId, PARAM_SID, societyId), ERR_VEHICLE_NOT_FOUND, MSG_VEHICLE_NOT_FOUND);
    }

    public Map<String, Object> insertVehicle(
            UUID id,
            UUID societyId,
            UUID unitId,
            String registrationNumber,
            String vehicleType,
            String makeModel,
            String color) {
        db.update(
            SQL_INSERT_VEHICLE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("reg", registrationNumber)
                .addValue("vt", vehicleType)
                .addValue("mm", makeModel)
                .addValue("col", color)
        );
        return findVehicleOrThrow(id, societyId);
    }

    public List<Map<String, Object>> lookupVehicles(UUID societyId, String pattern) {
        return db.queryList(SQL_LOOKUP_VEHICLES, Map.of(PARAM_SID, societyId, "q", pattern));
    }

    public List<Map<String, Object>> findParkingIncidents(UUID societyId) {
        return db.queryList(SQL_FIND_INCIDENTS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findParkingIncidentOrThrow(UUID incidentId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_INCIDENT_BY_ID, Map.of(ApiConstants.KEY_ID, incidentId, PARAM_SID, societyId), ERR_PARKING_INCIDENT_NOT_FOUND, MSG_PARKING_INCIDENT_NOT_FOUND);
    }

    public Map<String, Object> insertParkingIncident(
            UUID id,
            UUID societyId,
            String slotNumber,
            UUID reportedByUserId,
            String unitLabel,
            String vehicleNumber,
            String incidentType,
            String description) {
        db.update(
            SQL_INSERT_INCIDENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("slot", slotNumber)
                .addValue("by", reportedByUserId)
                .addValue(PARAM_ULABEL, unitLabel)
                .addValue("veh", vehicleNumber)
                .addValue("type", incidentType)
                .addValue("desc", description)
        );
        return findParkingIncidentOrThrow(id, societyId);
    }

    public Map<String, Object> updateParkingIncidentStatus(
            UUID incidentId, UUID societyId, ParkingIncidentStatus status, UUID resolvedBy) {
        int updated = db.update(
            SQL_UPDATE_INCIDENT_STATUS,
            DbSupport.params()
                .addValue(PARAM_STATUS, status.name())
                .addValue("by", resolvedBy)
                .addValue(ApiConstants.KEY_ID, incidentId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ERR_PARKING_INCIDENT_NOT_FOUND, MSG_PARKING_INCIDENT_NOT_FOUND);
        return findParkingIncidentOrThrow(incidentId, societyId);
    }

    public List<Map<String, Object>> findVisitorParkingPasses(UUID societyId) {
        return db.queryList(SQL_FIND_VISITOR_PASSES, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findVisitorParkingPassOrThrow(UUID passId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_VISITOR_PASS_BY_ID, Map.of(ApiConstants.KEY_ID, passId, PARAM_SID, societyId), ERR_PASS_NOT_FOUND, MSG_PASS_NOT_FOUND);
    }

    public Map<String, Object> insertVisitorParkingPass(
            UUID id,
            UUID societyId,
            UUID unitId,
            String unitLabel,
            String slotNumber,
            String visitorName,
            String vehicleNumber) {
        db.update(
            SQL_INSERT_VISITOR_PASS,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("ul", unitLabel)
                .addValue("slot", slotNumber)
                .addValue("vn", visitorName)
                .addValue("veh", vehicleNumber)
        );
        return findVisitorParkingPassOrThrow(id, societyId);
    }

    public Map<String, Object> updateVisitorParkingPass(UUID passId, UUID societyId, boolean isMgr, UUID unitId, boolean cancel) {
        var params = DbSupport.params()
            .addValue(ApiConstants.KEY_ID, passId)
            .addValue(PARAM_SID, societyId)
            .addValue(PARAM_IS_MGR, isMgr)
            .addValue(PARAM_UID, unitId);
        int updated;
        if (cancel) {
            params.addValue(PARAM_STATUS, VisitorParkingStatus.CANCELLED.name());
            updated = db.update(SQL_CANCEL_VISITOR_PASS, params);
        } else {
            updated = db.update(SQL_EXTEND_VISITOR_PASS, params);
        }
        DbSupport.requireUpdated(updated, ERR_PASS_NOT_FOUND, MSG_PASS_NOT_FOUND);
        return findVisitorParkingPassOrThrow(passId, societyId);
    }

    public List<Map<String, Object>> findParkingViolations(UUID societyId) {
        return db.queryList(SQL_FIND_VIOLATIONS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findVehicleStickers(UUID societyId) {
        return db.queryList(SQL_FIND_STICKERS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> computeParkingHardwareReadiness(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_HARDWARE_READINESS,
            Map.of(PARAM_SID, societyId, "connStatus", CONNECTED_STATUS),
            ErrorCode.INTERNAL_ERROR.name(),
            "Unable to compute parking hardware readiness"
        );
    }
}
