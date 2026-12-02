package com.societyos.gate.infrastructure;

import com.societyos.gate.domain.GateEnums.GateDirection;
import com.societyos.gate.domain.GateEnums.GateEntryStatus;
import com.societyos.gate.domain.GateEnums.OfflineSyncStatus;
import com.societyos.gate.domain.GateEnums.ParcelStatus;
import com.societyos.gate.domain.GateEnums.PassStatus;
import com.societyos.gate.domain.GateEnums.WatchlistSeverity;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for gate entries, offline sync queue, security watchlist,
 * parcel handovers, shift handovers, and gate alerts.
 */
@Repository
public class GateOperationsRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String PARAM_GNAME = "gname";
    private static final String PARAM_STATUS = "status";
    private static final String KEY_PASS_ID = "passId";
    private static final String KEY_PERSON_NAME = "personName";
    private static final String KEY_FLAT_NUMBER = "flatNumber";
    private static final String KEY_GATE_NAME = "gateName";
    private static final String KEY_VEHICLE_NUMBER = "vehicleNumber";
    private static final String KEY_CLIENT_EVENT_ID = "clientEventId";
    private static final String KEY_RESOLUTION = "resolution";
    private static final String KEY_PAYLOAD = "payload";
    private static final String KEY_PHONE = "phone";
    private static final String COL_GATE_NAME = "gate_name";
    private static final String COL_DIRECTION = "direction";
    private static final String COL_VEHICLE_NUMBER = "vehicle_number";
    private static final String MSG_PARCEL_NOT_FOUND = "Parcel not found";

    private static final String SQL_RECENT_GATE_ENTRIES =
        "SELECT * FROM gate_entry WHERE society_id = :sid ORDER BY occurred_at DESC LIMIT 50";

    private static final String SQL_RECENT_GATE_ACTIVITY =
        "SELECT * FROM gate_entry WHERE society_id = :sid ORDER BY occurred_at DESC LIMIT 60";

    private static final String SQL_RECENT_OFFLINE_QUEUE =
        "SELECT * FROM gate_offline_sync_item WHERE society_id = :sid ORDER BY created_at DESC LIMIT 50";

    private static final String SQL_INSERT_GATE_ENTRY = """
        INSERT INTO gate_entry (id, society_id, pass_id, unit_id, unit_label, person_name, person_phone, entry_type,
                                gate_name, direction, status, vehicle_number, guard_user_id, guard_name, is_unknown_visitor, approval_status)
        VALUES (:id, :sid, :pid, :uid, :unitLabel, :pname, :pphone, :etype, :gate, :direction, :status, :veh, :gid, :gname, :unknown, :appStatus)
        """;

    private static final String SQL_FIND_GATE_ENTRY =
        "SELECT * FROM gate_entry WHERE id = :id AND society_id = :sid";

    private static final String SQL_COMPLETE_GATE_ENTRY_BY_PASS =
        "UPDATE gate_entry SET direction = :dir, status = :nextStatus WHERE pass_id = :id AND society_id = :sid AND status = :insideStatus";

    private static final String SQL_COMPLETE_GATE_ENTRY_BY_ID =
        "UPDATE gate_entry SET status = :nextStatus, direction = :dir WHERE id = :id AND society_id = :sid AND status = :insideStatus";

    private static final String SQL_FIND_OFFLINE_DUP =
        "SELECT id, sync_status FROM gate_offline_sync_item WHERE society_id = :sid AND client_event_id = :cid FOR UPDATE";

    private static final String SQL_INSERT_OFFLINE_GATE_ENTRY = """
        INSERT INTO gate_entry (id, society_id, pass_id, unit_id, unit_label, person_name, entry_type, gate_name,
                                direction, status, guard_user_id, guard_name, offline_client_id, occurred_at)
        VALUES (:id, :sid, :pid, :uid, :ulabel, :pname, :etype, :gate, :dir, :status, :gid, :gname, :cid, :ts)
        ON CONFLICT DO NOTHING
        """;

    private static final String SQL_INSERT_OFFLINE_SYNC_ITEM = """
        INSERT INTO gate_offline_sync_item (id, society_id, client_event_id, device_id, gate_name, action_type, payload,
                                            sync_status, conflict_reason, server_entry_id, created_by_user_id, created_at_client, synced_at)
        VALUES (:id, :sid, :cid, :did, :gate, :atype, :payload, :status, :reason, :entryId, :uid, :cts, now())
        """;

    private static final String SQL_RESOLVE_OFFLINE_SYNC =
        "UPDATE gate_offline_sync_item SET sync_status = :status, resolution = :res, synced_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_WATCHLIST =
        "SELECT * FROM gate_watchlist WHERE society_id = :sid AND active = TRUE ORDER BY created_at DESC";

    private static final String SQL_INSERT_WATCHLIST =
        "INSERT INTO gate_watchlist (id, society_id, person_name, phone, vehicle_number, reason, severity, added_by) VALUES (:id, :sid, :name, :phone, :veh, :reason, :sev, :by)";

    private static final String SQL_CHECK_WATCHLIST = """
        SELECT id, person_name, reason, severity FROM gate_watchlist
        WHERE society_id = :sid AND active = TRUE
          AND (
            (CAST(:phone AS varchar) IS NOT NULL AND phone = :phone)
            OR (CAST(:veh AS varchar) IS NOT NULL AND upper(vehicle_number) = upper(:veh))
            OR (CAST(:name AS varchar) IS NOT NULL AND lower(person_name) = lower(:name))
          )
        """;

    private static final String SQL_LIST_PARCELS_SCOPED =
        "SELECT * FROM parcel_handover WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC";

    private static final String SQL_INSERT_PARCEL = """
        INSERT INTO parcel_handover (id, society_id, unit_id, unit_label, carrier_name, tracking_number,
                                     parcel_type, description, otp_code, status, received_by_guard_id, received_at_gate)
        VALUES (:id, :sid, :uid, :ulabel, :carrier, :trk, :ptype, :desc, :otp, :status, :gid, :gate)
        """;

    private static final String SQL_FIND_PARCEL_BY_ID =
        "SELECT * FROM parcel_handover WHERE id = :id AND society_id = :sid";

    private static final String SQL_LOCK_PARCEL_FOR_HANDOVER =
        "SELECT otp_code, status FROM parcel_handover WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) FOR UPDATE";

    private static final String SQL_MARK_PARCEL_HANDED_OVER =
        "UPDATE parcel_handover SET status = :status, collected_by_name = :by, collected_at = now(), updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_SHIFT_HANDOVER = """
        INSERT INTO gate_shift_handover (id, society_id, gate_name, outgoing_guard_id, outgoing_guard_name, incoming_guard_name,
                                         pending_parcels_count, active_visitors_count, open_incidents_count, handover_notes, acknowledged, acknowledged_at)
        VALUES (:id, :sid, :gate, :ogid, :ogname, :igname, :pp, :av, :oi, :notes, TRUE, now())
        """;

    private static final String SQL_MANUAL_GATE_ENTRY = """
        INSERT INTO gate_entry (id, society_id, unit_id, unit_label, entry_type, person_name, person_phone, vehicle_number,
                                gate_name, direction, status, guard_user_id, guard_name)
        VALUES (:id, :sid, :uid, :ul, :et, :pn, :ph, :veh, :gate, :dir, :status, :gid, :gname)
        """;

    private static final String SQL_GATE_SHIFT_COUNTS = """
        SELECT
            (SELECT COUNT(*) FROM gate_entry WHERE society_id = :sid) AS entries_count,
            (SELECT COUNT(*) FROM parcel_handover WHERE society_id = :sid AND status = :parcelStatus) AS parcels_pending
        """;

    private static final String SQL_INSERT_GATE_EMERGENCY_ALERT = """
        INSERT INTO emergency_incident (id, society_id, unit_label, reported_by_user_id, reported_by_name,
                                        emergency_type, severity, title, description, location, status)
        VALUES (:id, :sid, 'GATE', :ruid, :rn, :et, :severity, :title, :desc, :loc, :status)
        """;

    private static final String SQL_LIST_ACTIVE_STAFF =
        "SELECT * FROM staff_member WHERE society_id = :sid AND active_status = :status ORDER BY full_name";

    private final DbSupport db;

    public GateOperationsRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> listRecentEntries(UUID societyId) {
        return db.queryList(SQL_RECENT_GATE_ENTRIES, Map.of(PARAM_SID, societyId))
            .stream().map(this::mapGateEntry).toList();
    }

    public List<Map<String, Object>> listRecentActivity(UUID societyId) {
        return db.queryList(SQL_RECENT_GATE_ACTIVITY, Map.of(PARAM_SID, societyId))
            .stream().map(this::mapActivity).toList();
    }

    public List<Map<String, Object>> listRecentOfflineQueue(UUID societyId) {
        return db.queryList(SQL_RECENT_OFFLINE_QUEUE, Map.of(PARAM_SID, societyId))
            .stream().map(this::mapOfflineItem).toList();
    }

    public Map<String, Object> insertGateEntry(
            UUID societyId, UUID passId, UUID unitId, String unitLabel, String personName, String phone,
            String entryType, String gateName, String vehicle, UUID guardId, String guardName,
            boolean unknownVisitor, String approvalStatus) {
        UUID entryId = UUID.randomUUID();
        db.update(
            SQL_INSERT_GATE_ENTRY,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, entryId)
                .addValue(PARAM_SID, societyId)
                .addValue("pid", passId)
                .addValue(PARAM_UID, unitId)
                .addValue(ApiConstants.KEY_UNIT_LABEL, unitLabel)
                .addValue("pname", personName)
                .addValue("pphone", phone)
                .addValue("etype", entryType)
                .addValue("gate", gateName)
                .addValue("direction", GateDirection.ENTRY.name())
                .addValue(PARAM_STATUS, GateEntryStatus.INSIDE.name())
                .addValue("veh", vehicle)
                .addValue("gid", guardId)
                .addValue(PARAM_GNAME, guardName)
                .addValue("unknown", unknownVisitor)
                .addValue("appStatus", approvalStatus)
        );
        return mapGateEntry(db.queryOneOrThrow(
            SQL_FIND_GATE_ENTRY,
            Map.of(ApiConstants.KEY_ID, entryId, PARAM_SID, societyId),
            ErrorCode.GATE_ENTRY_NOT_FOUND.name(),
            "Gate entry not found"
        ));
    }

    public void completeGateEntriesByPass(UUID societyId, UUID passId) {
        db.update(
            SQL_COMPLETE_GATE_ENTRY_BY_PASS,
            Map.of(
                "dir", GateDirection.EXIT.name(),
                "nextStatus", GateEntryStatus.COMPLETED.name(),
                "insideStatus", GateEntryStatus.INSIDE.name(),
                ApiConstants.KEY_ID, passId,
                PARAM_SID, societyId
            )
        );
    }

    public int completeGateEntryById(UUID societyId, UUID entryId) {
        return db.update(
            SQL_COMPLETE_GATE_ENTRY_BY_ID,
            Map.of(
                "nextStatus", GateEntryStatus.COMPLETED.name(),
                "dir", GateDirection.EXIT.name(),
                "insideStatus", GateEntryStatus.INSIDE.name(),
                ApiConstants.KEY_ID, entryId,
                PARAM_SID, societyId
            )
        );
    }

    public Optional<Map<String, Object>> findOfflineDuplicate(UUID societyId, String clientEventId) {
        return db.queryOptional(SQL_FIND_OFFLINE_DUP, Map.of(PARAM_SID, societyId, "cid", clientEventId));
    }

    public UUID insertOfflineGateEntry(
            UUID societyId, UUID passId, UUID resolvedUnitId, String unitLabel, String personName, String actionType,
            String gateName, UUID guardId, String guardName, String clientEventId, Instant clientTs) {
        UUID serverEntryId = UUID.randomUUID();
        boolean isExit = GateDirection.EXIT.name().equalsIgnoreCase(actionType);
        db.update(
            SQL_INSERT_OFFLINE_GATE_ENTRY,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, serverEntryId)
                .addValue(PARAM_SID, societyId)
                .addValue("pid", passId)
                .addValue(PARAM_UID, resolvedUnitId)
                .addValue("ulabel", unitLabel)
                .addValue("pname", personName)
                .addValue("etype", actionType)
                .addValue("gate", gateName)
                .addValue("dir", isExit ? GateDirection.EXIT.name() : GateDirection.ENTRY.name())
                .addValue(PARAM_STATUS, isExit ? GateEntryStatus.COMPLETED.name() : GateEntryStatus.INSIDE.name())
                .addValue("gid", guardId)
                .addValue(PARAM_GNAME, guardName)
                .addValue("cid", clientEventId)
                .addValue("ts", Timestamp.from(clientTs))
        );
        return serverEntryId;
    }

    public void insertOfflineSyncItem(
            UUID itemId, UUID societyId, String clientEventId, String deviceId, String gateName,
            String actionType, Map<String, Object> rawEvent, OfflineSyncStatus syncStatus,
            String conflictReason, UUID serverEntryId, UUID userId, Instant clientTs) {
        db.update(
            SQL_INSERT_OFFLINE_SYNC_ITEM,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, itemId)
                .addValue(PARAM_SID, societyId)
                .addValue("cid", clientEventId)
                .addValue("did", deviceId)
                .addValue("gate", gateName)
                .addValue("atype", actionType)
                .addValue(KEY_PAYLOAD, db.toJsonb(rawEvent))
                .addValue(PARAM_STATUS, syncStatus.name())
                .addValue(ApiConstants.KEY_REASON, conflictReason)
                .addValue("entryId", serverEntryId)
                .addValue(PARAM_UID, userId)
                .addValue("cts", Timestamp.from(clientTs))
        );
    }

    public void resolveOfflineConflict(UUID societyId, UUID itemId, String resolution) {
        int updated = db.update(
            SQL_RESOLVE_OFFLINE_SYNC,
            DbSupport.params()
                .addValue(PARAM_STATUS, OfflineSyncStatus.SYNCED.name())
                .addValue("res", resolution)
                .addValue(ApiConstants.KEY_ID, itemId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.OFFLINE_SYNC_ITEM_NOT_FOUND.name(), "Offline sync item not found");
    }

    public List<Map<String, Object>> listWatchlist(UUID societyId) {
        return db.queryList(SQL_LIST_WATCHLIST, Map.of(PARAM_SID, societyId));
    }

    public void insertWatchlistEntry(
            UUID id, UUID societyId, String personName, String phone, String vehicle, String reason,
            WatchlistSeverity severity, UUID addedBy) {
        db.update(
            SQL_INSERT_WATCHLIST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_NAME, personName)
                .addValue(KEY_PHONE, phone)
                .addValue("veh", vehicle)
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue("sev", severity.name())
                .addValue("by", addedBy)
        );
    }

    public List<Map<String, Object>> checkWatchlist(UUID societyId, String name, String phone, String vehicle) {
        return db.queryList(
            SQL_CHECK_WATCHLIST,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(KEY_PHONE, phone).addValue("veh", vehicle).addValue(ApiConstants.KEY_NAME, name)
        );
    }

    public List<Map<String, Object>> listParcelsScoped(UUID societyId, UUID filterUnit) {
        return db.queryList(
            SQL_LIST_PARCELS_SCOPED,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, filterUnit)
        ).stream().map(this::mapParcel).toList();
    }

    public Map<String, Object> insertParcel(
            UUID id, UUID societyId, UUID unitId, String unitLabel, String carrier, String tracking,
            String parcelType, String description, String otp, UUID guardId, String gateName) {
        db.update(
            SQL_INSERT_PARCEL,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("ulabel", unitLabel)
                .addValue("carrier", carrier)
                .addValue("trk", tracking)
                .addValue("ptype", parcelType)
                .addValue("desc", description)
                .addValue("otp", otp)
                .addValue(PARAM_STATUS, ParcelStatus.AT_GATE.name())
                .addValue("gid", guardId)
                .addValue("gate", gateName)
        );
        return mapParcel(db.queryOneOrThrow(SQL_FIND_PARCEL_BY_ID, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId), ErrorCode.PARCEL_NOT_FOUND.name(), MSG_PARCEL_NOT_FOUND));
    }

    public Map<String, Object> lockParcelForHandover(UUID societyId, UUID parcelId, UUID filterUnit) {
        return db.queryOneOrThrow(
            SQL_LOCK_PARCEL_FOR_HANDOVER,
            DbSupport.params().addValue(ApiConstants.KEY_ID, parcelId).addValue(PARAM_SID, societyId).addValue(PARAM_UID, filterUnit),
            ErrorCode.PARCEL_NOT_FOUND.name(),
            MSG_PARCEL_NOT_FOUND
        );
    }

    public Map<String, Object> completeParcelHandover(UUID societyId, UUID parcelId, String collectedByName) {
        db.update(
            SQL_MARK_PARCEL_HANDED_OVER,
            DbSupport.params()
                .addValue(PARAM_STATUS, ParcelStatus.HANDED_OVER.name())
                .addValue("by", collectedByName)
                .addValue(ApiConstants.KEY_ID, parcelId)
                .addValue(PARAM_SID, societyId)
        );
        return mapParcel(db.queryOneOrThrow(SQL_FIND_PARCEL_BY_ID, Map.of(ApiConstants.KEY_ID, parcelId, PARAM_SID, societyId), ErrorCode.PARCEL_NOT_FOUND.name(), MSG_PARCEL_NOT_FOUND));
    }

    public void insertShiftHandover(
            UUID id, UUID societyId, String gateName, UUID outgoingGuardId, String outgoingGuardName,
            String incomingGuardName, int pendingParcels, int activeVisitors, int openIncidents, String notes) {
        db.update(
            SQL_INSERT_SHIFT_HANDOVER,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("gate", gateName)
                .addValue("ogid", outgoingGuardId)
                .addValue("ogname", outgoingGuardName)
                .addValue("igname", incomingGuardName)
                .addValue("pp", pendingParcels)
                .addValue("av", activeVisitors)
                .addValue("oi", openIncidents)
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
    }

    public Map<String, Object> insertManualGateEntry(
            UUID societyId, UUID resolvedUnitId, String unitLabel, String entryType, String personName, String phone,
            String vehicle, String gateName, UUID guardId, String guardName) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_MANUAL_GATE_ENTRY,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, resolvedUnitId)
                .addValue("ul", unitLabel)
                .addValue("et", entryType)
                .addValue("pn", personName)
                .addValue("ph", phone)
                .addValue("veh", vehicle)
                .addValue("gate", gateName)
                .addValue("dir", GateDirection.ENTRY.name())
                .addValue(PARAM_STATUS, GateEntryStatus.INSIDE.name())
                .addValue("gid", guardId)
                .addValue(PARAM_GNAME, guardName)
        );
        return mapActivity(db.queryOneOrThrow(SQL_FIND_GATE_ENTRY, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId), ErrorCode.GATE_ENTRY_NOT_FOUND.name(), "Gate entry not found"));
    }

    public Map<String, Object> fetchGateShiftCounts(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_GATE_SHIFT_COUNTS,
            Map.of(PARAM_SID, societyId, "parcelStatus", ParcelStatus.AT_GATE.name()),
            ErrorCode.INTERNAL_ERROR.name(),
            "Unable to compute gate shift summary"
        );
    }

    public void insertGateEmergencyAlert(
            UUID id, UUID societyId, UUID reporterId, String reporterName, String type, String description, String location) {
        db.update(
            SQL_INSERT_GATE_EMERGENCY_ALERT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("ruid", reporterId)
                .addValue("rn", reporterName)
                .addValue("et", type)
                .addValue("severity", "HIGH")
                .addValue(ApiConstants.KEY_TITLE, "Gate Emergency: " + type + " at " + location)
                .addValue("desc", description)
                .addValue("loc", location)
                .addValue(PARAM_STATUS, ApiConstants.STATUS_OPEN)
        );
    }

    public List<Map<String, Object>> listActiveStaffToday(UUID societyId) {
        return db.queryList(SQL_LIST_ACTIVE_STAFF, Map.of(PARAM_SID, societyId, PARAM_STATUS, ApiConstants.STATUS_ACTIVE))
            .stream().map(s -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put(ApiConstants.KEY_ID, DbSupport.str(s.get(ApiConstants.KEY_ID)));
                m.put(ApiConstants.KEY_NAME, DbSupport.str(s.get("full_name")));
                m.put(ApiConstants.KEY_ROLE, DbSupport.str(s.get(ApiConstants.KEY_ROLE)));
                m.put("department", DbSupport.str(s.get("department")));
                m.put("attendanceStatus", PassStatus.CHECKED_IN.name());
                m.put(KEY_GATE_NAME, DbSupport.strOrDefault(s.get("assigned_gate"), ApiConstants.DEFAULT_GATE_NAME));
                return m;
            }).toList();
    }

    private Map<String, Object> mapGateEntry(Map<String, Object> r) {
        String unitLabel = DbSupport.str(r.get(ApiConstants.COL_UNIT_LABEL));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(KEY_PASS_ID, DbSupport.str(r.get("pass_id")));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put(KEY_FLAT_NUMBER, unitLabel);
        m.put(ApiConstants.KEY_UNIT_LABEL, unitLabel);
        m.put(KEY_PERSON_NAME, DbSupport.str(r.get("person_name")));
        m.put("entryType", DbSupport.str(r.get("entry_type")));
        m.put(KEY_GATE_NAME, DbSupport.str(r.get(COL_GATE_NAME)));
        m.put(COL_DIRECTION, DbSupport.str(r.get(COL_DIRECTION)));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        m.put(KEY_VEHICLE_NUMBER, DbSupport.str(r.get(COL_VEHICLE_NUMBER)));
        m.put("guardName", DbSupport.str(r.get("guard_name")));
        m.put("timestamp", DbSupport.iso(r.get("occurred_at")));
        return m;
    }

    private Map<String, Object> mapActivity(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(KEY_PERSON_NAME, DbSupport.str(r.get("person_name")));
        m.put(KEY_FLAT_NUMBER, DbSupport.strOrDefault(r.get(ApiConstants.COL_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL));
        m.put("entryType", DbSupport.str(r.get("entry_type")));
        m.put(KEY_GATE_NAME, DbSupport.strOrDefault(r.get(COL_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME));
        m.put(COL_DIRECTION, DbSupport.str(r.get(COL_DIRECTION)));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        m.put("timestamp", DbSupport.iso(r.get("occurred_at")));
        return m;
    }

    private Map<String, Object> mapOfflineItem(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(KEY_CLIENT_EVENT_ID, DbSupport.str(r.get("client_event_id")));
        m.put(KEY_GATE_NAME, DbSupport.str(r.get(COL_GATE_NAME)));
        m.put("actionType", DbSupport.str(r.get("action_type")));
        m.put("syncStatus", DbSupport.str(r.get("sync_status")));
        m.put("conflictReason", DbSupport.str(r.get("conflict_reason")));
        m.put(KEY_RESOLUTION, DbSupport.str(r.get(KEY_RESOLUTION)));
        m.put(KEY_PAYLOAD, db.parseJsonMap(r.get(KEY_PAYLOAD)));
        m.put("createdAtClient", DbSupport.iso(r.get("created_at_client")));
        m.put("syncedAt", DbSupport.iso(r.get("synced_at")));
        return m;
    }

    private Map<String, Object> mapParcel(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.str(r.get(ApiConstants.COL_UNIT_LABEL)));
        m.put("carrierName", DbSupport.str(r.get("carrier_name")));
        m.put("trackingNumber", DbSupport.str(r.get("tracking_number")));
        m.put("parcelType", DbSupport.str(r.get("parcel_type")));
        m.put(ApiConstants.KEY_DESCRIPTION, DbSupport.str(r.get(ApiConstants.KEY_DESCRIPTION)));
        m.put("otpCode", DbSupport.str(r.get("otp_code")));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        m.put("receivedAtGate", DbSupport.str(r.get("received_at_gate")));
        m.put("collectedByName", DbSupport.str(r.get("collected_by_name")));
        m.put("collectedAt", DbSupport.iso(r.get("collected_at")));
        m.put(ApiConstants.KEY_CREATED_AT, DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        return m;
    }
}
