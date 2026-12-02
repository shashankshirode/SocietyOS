package com.societyos.emergency.infrastructure;

import com.societyos.emergency.domain.EmergencyEnums.CheckInStatus;
import com.societyos.emergency.domain.EmergencyEnums.DrillType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.security.ActorPrincipal;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for ICE emergency contacts, senior-care profiles/check-ins/inactivity alerts,
 * safety drills, and emergency responder volunteers.
 */
@Repository
public class SafetyAndSeniorCareRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String PARAM_NOTES = "notes";
    private static final String PARAM_STATUS = "status";
    private static final String COL_UNIT_ID = ApiConstants.COL_UNIT_ID;
    private static final String COL_UPDATED_AT = "updated_at";
    private static final String KEY_FLAT_NUMBER = "flat_number";
    private static final String KEY_TOWER = "tower";
    private static final String DEFAULT_TOWER = "A";
    private static final String MSG_CONTACT_NOT_FOUND = "Emergency contact not found";
    private static final String MSG_PROFILE_NOT_FOUND = "Senior care profile not found";

    private static final String SQL_FIND_CONTACTS =
        "SELECT * FROM emergency_contact WHERE society_id = :sid AND (user_id = :uid OR contact_type = 'SOCIETY_HELPLINE') ORDER BY is_primary DESC, priority_order ASC";

    private static final String SQL_INSERT_CONTACT = """
        INSERT INTO emergency_contact (id, society_id, unit_id, user_id, name, relationship, phone, contact_type, is_primary)
        VALUES (:id, :sid, :uid, :userId, :name, :rel, :phone, :type, :primary)
        """;

    private static final String SQL_FIND_CONTACT_BY_ID =
        "SELECT * FROM emergency_contact WHERE id = :id";

    private static final String SQL_UPDATE_CONTACT = """
        UPDATE emergency_contact
        SET name = COALESCE(:n, name), relationship = COALESCE(:rel, relationship)
        WHERE id = :id AND society_id = :sid AND (:isAdmin = TRUE OR user_id = :uid)
        """;

    private static final String SQL_DELETE_CONTACT =
        "DELETE FROM emergency_contact WHERE id = :id AND society_id = :sid AND (:isAdmin = TRUE OR user_id = :uid)";

    private static final String SQL_FIND_SENIOR_PROFILES =
        "SELECT * FROM senior_care_profile WHERE society_id = :sid ORDER BY updated_at DESC";

    private static final String SQL_FIND_LATEST_SENIOR_PROFILE =
        "SELECT * FROM senior_care_profile WHERE society_id = :sid ORDER BY updated_at DESC LIMIT 1";

    private static final String SQL_FIND_LATEST_SENIOR_PROFILE_LOCKED =
        "SELECT * FROM senior_care_profile WHERE society_id = :sid ORDER BY updated_at DESC LIMIT 1 FOR UPDATE";

    private static final String SQL_LOCK_SENIOR_PROFILE =
        "SELECT id FROM senior_care_profile WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_FIND_ANY_UNIT =
        "SELECT id FROM unit WHERE society_id = :sid LIMIT 1";

    private static final String SQL_INSERT_SENIOR_PROFILE = """
        INSERT INTO senior_care_profile (id, society_id, unit_id, user_id, resident_name, medical_notes, status)
        VALUES (:id, :sid, :uid, :userId, :rn, :notes, :status)
        """;

    private static final String SQL_UPDATE_SENIOR_NOTES =
        "UPDATE senior_care_profile SET medical_notes = COALESCE(:notes, medical_notes), updated_at = now() WHERE id = :id";

    private static final String SQL_FIND_SENIOR_PROFILE_BY_ID =
        "SELECT * FROM senior_care_profile WHERE id = :id";

    private static final String SQL_INSERT_SENIOR_CHECKIN =
        "INSERT INTO senior_checkin (id, profile_id, society_id, status, mood_note, checked_by) VALUES (:id, :pid, :sid, :status, :note, :by)";

    private static final String SQL_RESET_MISSED_CHECKINS =
        "UPDATE senior_care_profile SET last_checkin_at = now(), missed_checkins_count = 0, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_SENIOR_CHECKINS =
        "SELECT * FROM senior_checkin WHERE society_id = :sid ORDER BY created_at DESC LIMIT :lim";

    private static final String SQL_FIND_INACTIVITY_ALERTS = """
        SELECT sp.id, sp.resident_name, sp.unit_id, sp.last_checkin_at, sp.missed_checkins_count, sp.checkin_frequency_hours
        FROM senior_care_profile sp
        WHERE sp.society_id = :sid
          AND sp.status = :activeStatus
          AND (sp.missed_checkins_count > 0
               OR sp.last_checkin_at IS NULL
               OR sp.last_checkin_at < now() - make_interval(hours => sp.checkin_frequency_hours))
        ORDER BY sp.missed_checkins_count DESC, sp.updated_at DESC
        """;

    private static final String SQL_FIND_SAFETY_DRILLS =
        "SELECT * FROM safety_drill WHERE society_id = :sid ORDER BY scheduled_at DESC";

    private static final String SQL_INSERT_SAFETY_DRILL = """
        INSERT INTO safety_drill (id, society_id, drill_type, title, scheduled_at, status, summary, conducted_by)
        VALUES (:id, :sid, :dt, :title, :sched, :status, :sum, :by)
        """;

    private static final String SQL_FIND_VOLUNTEERS =
        "SELECT * FROM emergency_volunteer WHERE society_id = :sid ORDER BY name";

    private static final String SQL_FIND_VOLUNTEER_BY_ID =
        "SELECT * FROM emergency_volunteer WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_VOLUNTEER = """
        INSERT INTO emergency_volunteer (id, society_id, user_id, name, phone, unit_label, skills, available)
        VALUES (:id, :sid, :uid, :name, :ph, :ul, :sk, TRUE)
        """;

    private final DbSupport db;

    public SafetyAndSeniorCareRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findContacts(UUID societyId, UUID userId) {
        return db.queryList(SQL_FIND_CONTACTS, Map.of(PARAM_SID, societyId, PARAM_UID, userId));
    }

    public Map<String, Object> insertContact(
            UUID id, UUID societyId, UUID unitId, UUID userId, String name, String relationship,
            String phone, String contactType, boolean isPrimary) {
        db.update(
            SQL_INSERT_CONTACT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue(ApiConstants.KEY_USER_ID, userId)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("rel", relationship)
                .addValue("phone", phone)
                .addValue("type", contactType)
                .addValue("primary", isPrimary)
        );
        return db.queryOneOrThrow(SQL_FIND_CONTACT_BY_ID, Map.of(ApiConstants.KEY_ID, id), ErrorCode.CONTACT_NOT_FOUND.name(), MSG_CONTACT_NOT_FOUND);
    }

    public Map<String, Object> updateContact(
            UUID contactId, UUID societyId, UUID userId, boolean isAdmin, String name, String relationship) {
        int updated = db.update(
            SQL_UPDATE_CONTACT,
            DbSupport.params()
                .addValue("n", name)
                .addValue("rel", relationship)
                .addValue(ApiConstants.KEY_ID, contactId)
                .addValue(PARAM_SID, societyId)
                .addValue("isAdmin", isAdmin)
                .addValue(PARAM_UID, userId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.CONTACT_NOT_FOUND.name(), MSG_CONTACT_NOT_FOUND);
        return db.queryOneOrThrow(SQL_FIND_CONTACT_BY_ID, Map.of(ApiConstants.KEY_ID, contactId), ErrorCode.CONTACT_NOT_FOUND.name(), MSG_CONTACT_NOT_FOUND);
    }

    public void deleteContact(UUID contactId, UUID societyId, UUID userId, boolean isAdmin) {
        db.update(
            SQL_DELETE_CONTACT,
            Map.of(ApiConstants.KEY_ID, contactId, PARAM_SID, societyId, "isAdmin", isAdmin, PARAM_UID, userId)
        );
    }

    public List<Map<String, Object>> findSeniorCareProfiles(UUID societyId) {
        return db.queryList(SQL_FIND_SENIOR_PROFILES, Map.of(PARAM_SID, societyId));
    }

    public Optional<Map<String, Object>> findLatestSeniorCareProfile(UUID societyId, boolean forUpdate) {
        return db.queryOptional(forUpdate ? SQL_FIND_LATEST_SENIOR_PROFILE_LOCKED : SQL_FIND_LATEST_SENIOR_PROFILE, Map.of(PARAM_SID, societyId));
    }

    public void lockSeniorCareProfileOrThrow(UUID profileId, UUID societyId) {
        db.queryOneOrThrow(SQL_LOCK_SENIOR_PROFILE, Map.of(ApiConstants.KEY_ID, profileId, PARAM_SID, societyId), ErrorCode.PROFILE_NOT_FOUND.name(), MSG_PROFILE_NOT_FOUND);
    }

    public Optional<UUID> findAnyUnitId(UUID societyId) {
        return db.queryOptional(SQL_FIND_ANY_UNIT, Map.of(PARAM_SID, societyId))
            .map(row -> (UUID) row.get(ApiConstants.KEY_ID));
    }

    public void insertSeniorCareProfile(UUID id, UUID societyId, UUID unitId, UUID userId, String residentName, String notes) {
        db.update(
            SQL_INSERT_SENIOR_PROFILE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue(ApiConstants.KEY_USER_ID, userId)
                .addValue("rn", residentName)
                .addValue(PARAM_NOTES, notes)
                .addValue(PARAM_STATUS, ApiConstants.STATUS_ACTIVE)
        );
    }

    public void updateSeniorCareNotes(UUID profileId, String notes) {
        db.update(SQL_UPDATE_SENIOR_NOTES, DbSupport.params().addValue(PARAM_NOTES, notes).addValue(ApiConstants.KEY_ID, profileId));
    }

    public Map<String, Object> findSeniorCareProfileByIdOrThrow(UUID profileId) {
        return db.queryOneOrThrow(SQL_FIND_SENIOR_PROFILE_BY_ID, Map.of(ApiConstants.KEY_ID, profileId), ErrorCode.PROFILE_NOT_FOUND.name(), MSG_PROFILE_NOT_FOUND);
    }

    public void recordSeniorCheckIn(UUID checkinId, UUID profileId, UUID societyId, CheckInStatus status, String moodNote, UUID checkedBy) {
        db.update(
            SQL_INSERT_SENIOR_CHECKIN,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, checkinId)
                .addValue("pid", profileId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_STATUS, status.name())
                .addValue("note", moodNote)
                .addValue("by", checkedBy)
        );
        db.update(SQL_RESET_MISSED_CHECKINS, Map.of(ApiConstants.KEY_ID, profileId, PARAM_SID, societyId));
    }

    public int acknowledgeProfileInactivity(UUID profileId, UUID societyId) {
        return db.update(SQL_RESET_MISSED_CHECKINS, Map.of(ApiConstants.KEY_ID, profileId, PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findSeniorCheckIns(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_SENIOR_CHECKINS, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public List<Map<String, Object>> findInactivityAlerts(UUID societyId) {
        return db.queryList(SQL_FIND_INACTIVITY_ALERTS, Map.of(PARAM_SID, societyId, "activeStatus", ApiConstants.STATUS_ACTIVE));
    }

    public List<Map<String, Object>> findSafetyDrills(UUID societyId) {
        return db.queryList(SQL_FIND_SAFETY_DRILLS, Map.of(PARAM_SID, societyId));
    }

    public void insertSafetyDrill(UUID id, UUID societyId, DrillType drillType, String title, String summary, String conductedBy) {
        db.update(
            SQL_INSERT_SAFETY_DRILL,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("dt", drillType.name())
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("sched", Timestamp.from(Instant.now()))
                .addValue(PARAM_STATUS, ApiConstants.STATUS_COMPLETED)
                .addValue("sum", summary)
                .addValue("by", conductedBy)
        );
    }

    public List<Map<String, Object>> findVolunteers(UUID societyId) {
        return db.queryList(SQL_FIND_VOLUNTEERS, Map.of(PARAM_SID, societyId));
    }

    public Optional<Map<String, Object>> findVolunteerOptional(UUID volunteerId, UUID societyId) {
        return db.queryOptional(SQL_FIND_VOLUNTEER_BY_ID, Map.of(ApiConstants.KEY_ID, volunteerId, PARAM_SID, societyId));
    }

    public void insertVolunteer(UUID id, UUID societyId, UUID userId, String name, String phone, String unitLabel, String skill) {
        db.update(
            SQL_INSERT_VOLUNTEER,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, userId)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("ph", phone)
                .addValue("ul", unitLabel)
                .addValue("sk", db.toJsonb(List.of(skill)))
        );
    }

    public Map<String, Object> mapSeniorProfile(Map<String, Object> row, ActorPrincipal actor) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put("resident_id", DbSupport.strOrDefault(row.get(ApiConstants.COL_USER_ID), DbSupport.str(row.get(ApiConstants.KEY_ID))));
        out.put(ApiConstants.KEY_NAME, DbSupport.strOrDefault(row.get("resident_name"), "Resident"));
        out.put(COL_UNIT_ID, DbSupport.str(row.get(COL_UNIT_ID)));
        out.put(KEY_FLAT_NUMBER, DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL));
        out.put(KEY_TOWER, DEFAULT_TOWER);
        out.put("senior_care_status", DbSupport.strOrDefault(row.get(ApiConstants.KEY_STATUS), ApiConstants.STATUS_ACTIVE));
        out.put("family_connect_enabled", true);
        out.put("daily_check_in_enabled", true);
        out.put("priority_complaint_enabled", true);
        out.put("consent_confirmed", true);
        out.put(ApiConstants.COL_CREATED_AT, DbSupport.iso(row.get(COL_UPDATED_AT)));
        return out;
    }

    public Map<String, Object> mapDefaultSeniorProfile(ActorPrincipal actor) {
        return Map.ofEntries(
            Map.entry(ApiConstants.KEY_ID, "scp-default"),
            Map.entry("resident_id", actor.userId().toString()),
            Map.entry(ApiConstants.KEY_NAME, actor.fullName()),
            Map.entry(COL_UNIT_ID, actor.unitId() != null ? actor.unitId().toString() : "unit-common"),
            Map.entry(KEY_FLAT_NUMBER, DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL)),
            Map.entry(KEY_TOWER, DEFAULT_TOWER),
            Map.entry("senior_care_status", ApiConstants.STATUS_ACTIVE),
            Map.entry("family_connect_enabled", true),
            Map.entry("daily_check_in_enabled", true),
            Map.entry("priority_complaint_enabled", true),
            Map.entry("consent_confirmed", true),
            Map.entry(ApiConstants.COL_CREATED_AT, Instant.now().toString())
        );
    }
}
