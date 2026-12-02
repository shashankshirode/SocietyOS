package com.societyos.emergency.infrastructure;

import com.societyos.emergency.domain.EmergencyEnums.EmergencySeverity;
import com.societyos.emergency.domain.EmergencyEnums.IncidentStatus;
import com.societyos.emergency.domain.EmergencyEnums.TimelineEventType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence repository for emergency incidents, responder timelines, and broadcast alerts.
 */
@Repository
public class EmergencyIncidentRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_IID = "iid";
    private static final String PARAM_UID = "uid";
    private static final String PARAM_STATUS = "status";
    private static final String PARAM_NOTES = "notes";
    private static final String COL_UNIT_LABEL = ApiConstants.COL_UNIT_LABEL;
    private static final String COL_UNIT_ID = ApiConstants.COL_UNIT_ID;
    private static final String COL_CREATED_AT = ApiConstants.COL_CREATED_AT;
    private static final String COL_REPORTED_BY_NAME = "reported_by_name";
    private static final String COL_EMERGENCY_TYPE = "emergency_type";
    private static final String COL_SEVERITY = "severity";
    private static final String COL_LOCATION = "location";
    private static final String COL_INCIDENT_ID = "incident_id";
    private static final String COL_ACTOR_ID = "actor_id";
    private static final String COL_ACTOR_NAME = "actor_name";
    private static final String KEY_FLAT_NUMBER = "flat_number";
    private static final String KEY_TOWER = "tower";
    private static final String KEY_TIMESTAMP = "timestamp";
    private static final String KEY_EVENT_TYPE = "event_type";
    private static final String DEFAULT_TOWER = "A";
    private static final String DEFAULT_ROLE_RESPONDER = "RESPONDER";
    private static final String DEFAULT_SYSTEM_ACTOR = "System";
    private static final String MSG_INCIDENT_NOT_FOUND = "Incident not found";

    private static final String SQL_FIND_ALL_INCIDENTS =
        "SELECT * FROM emergency_incident WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_RECENT_INCIDENTS =
        "SELECT * FROM emergency_incident WHERE society_id = :sid ORDER BY created_at DESC LIMIT :lim";

    private static final String SQL_FIND_ACTIVE_INCIDENTS =
        "SELECT * FROM emergency_incident WHERE society_id = :sid AND status NOT IN (:resolvedStatus, :falseAlarmStatus) ORDER BY created_at DESC LIMIT 30";

    private static final String SQL_FIND_INCIDENT_BY_ID_AND_SOCIETY =
        "SELECT * FROM emergency_incident WHERE id = :id AND society_id = :sid";

    private static final String SQL_SELECT_INCIDENT_BY_ID =
        "SELECT * FROM emergency_incident WHERE id = :id";

    private static final String SQL_LOCK_INCIDENT =
        "SELECT id FROM emergency_incident WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_INSERT_INCIDENT = """
        INSERT INTO emergency_incident (
            id, society_id, unit_id, unit_label, reported_by_user_id, reported_by_name,
            emergency_type, severity, title, description, location, status, escalation_level
        )
        VALUES (:id, :sid, :uid, :ulabel, :byId, :byName, :etype, :sev, :title, :desc, :loc, :status, 1)
        """;

    private static final String SQL_MARK_ACKNOWLEDGED = """
        UPDATE emergency_incident
        SET status = :status, assigned_responder_id = :rid, assigned_responder_name = :rname,
            acknowledged_at = now(), updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_MARK_ESCALATED = """
        UPDATE emergency_incident
        SET status = :status, escalation_level = escalation_level + 1, updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_MARK_RESOLVED = """
        UPDATE emergency_incident
        SET status = :status, false_alarm = :fa, resolution_notes = :notes, resolved_at = now(), updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_UPDATE_STEP_STATUS =
        "UPDATE emergency_incident SET status = :status, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_TIMELINE = """
        INSERT INTO emergency_timeline_event (id, incident_id, society_id, actor_id, actor_name, event_type, message)
        VALUES (:id, :iid, :sid, :aid, :aname, :etype, :msg)
        """;

    private static final String SQL_FIND_TIMELINE_ROWS =
        "SELECT * FROM emergency_timeline_event WHERE incident_id = :iid AND society_id = :sid ORDER BY created_at";

    private static final String SQL_FIND_TIMELINE_SUMMARY =
        "SELECT event_type, actor_name, message, created_at FROM emergency_timeline_event WHERE incident_id = :iid ORDER BY created_at";

    private static final String SQL_INSERT_BROADCAST = """
        INSERT INTO emergency_broadcast (id, society_id, title, message, severity, sent_by, recipient_count)
        VALUES (:id, :sid, :title, :msg, :sev, :by, :rc)
        """;

    private final DbSupport db;

    public EmergencyIncidentRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findAllIncidents(UUID societyId) {
        return db.queryList(SQL_FIND_ALL_INCIDENTS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findRecentIncidents(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_RECENT_INCIDENTS, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public List<Map<String, Object>> findActiveIncidents(UUID societyId) {
        return db.queryList(
            SQL_FIND_ACTIVE_INCIDENTS,
            Map.of(
                PARAM_SID, societyId,
                "resolvedStatus", IncidentStatus.RESOLVED.name(),
                "falseAlarmStatus", IncidentStatus.FALSE_ALARM.name()
            )
        );
    }

    public Map<String, Object> findIncidentOrThrow(UUID incidentId, UUID societyId) {
        return db.queryOneOrThrow(
            SQL_FIND_INCIDENT_BY_ID_AND_SOCIETY,
            Map.of(ApiConstants.KEY_ID, incidentId, PARAM_SID, societyId),
            ErrorCode.INCIDENT_NOT_FOUND.name(),
            MSG_INCIDENT_NOT_FOUND
        );
    }

    public void lockIncidentOrThrow(UUID incidentId, UUID societyId) {
        db.queryOneOrThrow(
            SQL_LOCK_INCIDENT,
            Map.of(ApiConstants.KEY_ID, incidentId, PARAM_SID, societyId),
            ErrorCode.INCIDENT_NOT_FOUND.name(),
            MSG_INCIDENT_NOT_FOUND
        );
    }

    public void insertIncident(
            UUID id,
            UUID societyId,
            UUID unitId,
            String unitLabel,
            UUID reportedByUserId,
            String reportedByName,
            String emergencyType,
            EmergencySeverity severity,
            String title,
            String description,
            String location) {
        db.update(
            SQL_INSERT_INCIDENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("ulabel", unitLabel)
                .addValue("byId", reportedByUserId)
                .addValue("byName", reportedByName)
                .addValue("etype", emergencyType)
                .addValue("sev", severity.name())
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("desc", description)
                .addValue("loc", location)
                .addValue(PARAM_STATUS, IncidentStatus.OPEN.name())
        );
    }

    public void markIncidentAcknowledged(UUID incidentId, UUID societyId, UUID responderId, String responderName) {
        int updated = db.update(
            SQL_MARK_ACKNOWLEDGED,
            DbSupport.params()
                .addValue(PARAM_STATUS, IncidentStatus.ACKNOWLEDGED.name())
                .addValue("rid", responderId)
                .addValue("rname", responderName)
                .addValue(ApiConstants.KEY_ID, incidentId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.INCIDENT_NOT_FOUND.name(), MSG_INCIDENT_NOT_FOUND);
    }

    public void markIncidentEscalated(UUID incidentId, UUID societyId) {
        int updated = db.update(
            SQL_MARK_ESCALATED,
            Map.of(PARAM_STATUS, IncidentStatus.ESCALATED.name(), ApiConstants.KEY_ID, incidentId, PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.INCIDENT_NOT_FOUND.name(), MSG_INCIDENT_NOT_FOUND);
    }

    public void markIncidentResolved(UUID incidentId, UUID societyId, IncidentStatus status, boolean falseAlarm, String notes) {
        int updated = db.update(
            SQL_MARK_RESOLVED,
            DbSupport.params()
                .addValue(PARAM_STATUS, status.name())
                .addValue("fa", falseAlarm)
                .addValue(PARAM_NOTES, notes)
                .addValue(ApiConstants.KEY_ID, incidentId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.INCIDENT_NOT_FOUND.name(), MSG_INCIDENT_NOT_FOUND);
    }

    public void updateIncidentStepStatus(UUID incidentId, UUID societyId, IncidentStatus status) {
        int updated = db.update(
            SQL_UPDATE_STEP_STATUS,
            Map.of(PARAM_STATUS, status.name(), ApiConstants.KEY_ID, incidentId, PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.INCIDENT_NOT_FOUND.name(), MSG_INCIDENT_NOT_FOUND);
    }

    public Map<String, Object> findIncidentByIdOrThrow(UUID incidentId) {
        return db.queryOneOrThrow(
            SQL_SELECT_INCIDENT_BY_ID,
            Map.of(ApiConstants.KEY_ID, incidentId),
            ErrorCode.INCIDENT_NOT_FOUND.name(),
            MSG_INCIDENT_NOT_FOUND
        );
    }

    public UUID insertTimelineEvent(
            UUID incidentId,
            UUID societyId,
            UUID actorId,
            String actorName,
            String eventType,
            String message) {
        UUID eventId = UUID.randomUUID();
        db.update(
            SQL_INSERT_TIMELINE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, eventId)
                .addValue(PARAM_IID, incidentId)
                .addValue(PARAM_SID, societyId)
                .addValue("aid", actorId)
                .addValue("aname", actorName)
                .addValue("etype", eventType)
                .addValue("msg", message)
        );
        return eventId;
    }

    public List<Map<String, Object>> findTimelineRows(UUID incidentId, UUID societyId) {
        return db.queryList(SQL_FIND_TIMELINE_ROWS, Map.of(PARAM_IID, incidentId, PARAM_SID, societyId));
    }

    public void insertBroadcast(UUID id, UUID societyId, String title, String message, EmergencySeverity severity, UUID sentBy, int recipientCount) {
        db.update(
            SQL_INSERT_BROADCAST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("msg", message)
                .addValue("sev", severity.name())
                .addValue("by", sentBy)
                .addValue("rc", recipientCount)
        );
    }

    public Map<String, Object> mapIncidentSummary(Map<String, Object> row) {
        UUID id = (UUID) row.get(ApiConstants.KEY_ID);
        List<Map<String, Object>> timeline = db.queryList(SQL_FIND_TIMELINE_SUMMARY, Map.of(PARAM_IID, id));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, id.toString());
        out.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(row.get(ApiConstants.COL_SOCIETY_ID)));
        out.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.str(row.get(COL_UNIT_LABEL)));
        out.put("reportedByName", DbSupport.str(row.get(COL_REPORTED_BY_NAME)));
        out.put("emergencyType", DbSupport.str(row.get(COL_EMERGENCY_TYPE)));
        out.put(COL_SEVERITY, DbSupport.str(row.get(COL_SEVERITY)));
        out.put(ApiConstants.KEY_TITLE, DbSupport.str(row.get(ApiConstants.KEY_TITLE)));
        out.put(ApiConstants.KEY_DESCRIPTION, DbSupport.str(row.get(ApiConstants.KEY_DESCRIPTION)));
        out.put(COL_LOCATION, DbSupport.str(row.get(COL_LOCATION)));
        out.put(ApiConstants.KEY_STATUS, DbSupport.str(row.get(ApiConstants.KEY_STATUS)));
        out.put("escalationLevel", DbSupport.intVal(row.get("escalation_level"), 1));
        out.put("assignedResponderName", DbSupport.str(row.get("assigned_responder_name")));
        out.put("timeline", timeline);
        out.put(ApiConstants.KEY_CREATED_AT, DbSupport.iso(row.get(COL_CREATED_AT)));
        return out;
    }

    public Map<String, Object> mapIncidentConsole(Map<String, Object> row) {
        String type = DbSupport.strOrDefault(row.get(COL_EMERGENCY_TYPE), "SECURITY");
        String reporterName = DbSupport.strOrDefault(row.get(COL_REPORTED_BY_NAME), "Resident");
        String idStr = DbSupport.str(row.get(ApiConstants.KEY_ID));
        String shortCode = idStr != null && idStr.length() >= 6
            ? "INC-" + idStr.substring(0, 6).toUpperCase()
            : "INC-100";
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, idStr);
        out.put("incident_number", shortCode);
        out.put(COL_EMERGENCY_TYPE, type);
        out.put(COL_SEVERITY, DbSupport.strOrDefault(row.get(COL_SEVERITY), EmergencySeverity.HIGH.name()));
        out.put(ApiConstants.KEY_STATUS, DbSupport.strOrDefault(row.get(ApiConstants.KEY_STATUS), ApiConstants.STATUS_OPEN));
        out.put("reported_by_user_id", DbSupport.str(row.get("reported_by_user_id")));
        out.put("reported_by_user_name", reporterName);
        out.put("reported_by_user_mobile_masked", "******0000");
        out.put(COL_UNIT_ID, DbSupport.str(row.get(COL_UNIT_ID)));
        out.put(KEY_FLAT_NUMBER, DbSupport.strOrDefault(row.get(COL_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL));
        out.put(KEY_TOWER, DEFAULT_TOWER);
        out.put(COL_LOCATION, DbSupport.strOrDefault(row.get(COL_LOCATION), ApiConstants.DEFAULT_GATE_NAME));
        out.put(ApiConstants.KEY_DESCRIPTION, DbSupport.str(row.get(ApiConstants.KEY_DESCRIPTION)));
        out.put("is_senior_citizen", false);
        out.put("need_ambulance", "MEDICAL".equalsIgnoreCase(type));
        out.put("need_volunteer", true);
        out.put("notify_family", true);
        out.put("is_private", false);
        out.put("responders", List.of());
        out.put(COL_CREATED_AT, DbSupport.iso(row.get(COL_CREATED_AT)));
        return out;
    }

    public Map<String, Object> mapTimelineEntry(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(COL_INCIDENT_ID, DbSupport.str(row.get(COL_INCIDENT_ID)));
        out.put(KEY_TIMESTAMP, DbSupport.iso(row.get(COL_CREATED_AT)));
        out.put(COL_ACTOR_ID, DbSupport.strOrDefault(row.get(COL_ACTOR_ID), "actor"));
        out.put(COL_ACTOR_NAME, DbSupport.strOrDefault(row.get(COL_ACTOR_NAME), DEFAULT_SYSTEM_ACTOR));
        out.put("actor_role", DEFAULT_ROLE_RESPONDER);
        out.put(KEY_EVENT_TYPE, DbSupport.strOrDefault(row.get(KEY_EVENT_TYPE), TimelineEventType.UPDATE.name()));
        out.put("note", DbSupport.str(row.get(ApiConstants.KEY_MESSAGE)));
        out.put("source", "APP");
        return out;
    }
}
