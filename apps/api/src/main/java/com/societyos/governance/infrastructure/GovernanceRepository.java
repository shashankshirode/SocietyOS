package com.societyos.governance.infrastructure;

import com.societyos.governance.domain.GovernanceEnums.NominationStatus;
import com.societyos.governance.domain.GovernanceEnums.VoteSubjectType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence repository for governance meetings, RSVPs, resolutions, e-voting,
 * polls, elections, bylaws, rule acknowledgements/violations, and compliance tasks.
 */
@Repository
public class GovernanceRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String PARAM_STATUS = "status";
    private static final String PARAM_SUBJECT_TYPE = "stype";

    private static final String SQL_FIND_MEETINGS =
        "SELECT * FROM governance_meeting WHERE society_id = :sid ORDER BY scheduled_start DESC";

    private static final String SQL_INSERT_MEETING = """
        INSERT INTO governance_meeting (
            id, society_id, title, meeting_type, description, venue, meeting_link,
            scheduled_start, scheduled_end, quorum_required, agenda_json, called_by
        )
        VALUES (:id, :sid, :title, :mtype, :desc, :venue, :link, :start, :end, :quorum, :agenda, :by)
        """;

    private static final String SQL_FIND_MEETING_BY_ID =
        "SELECT * FROM governance_meeting WHERE id = :id";

    private static final String SQL_UPSERT_MEETING_RSVP = """
        INSERT INTO meeting_rsvp (id, meeting_id, society_id, user_id, unit_id, resident_name, status, proxy_holder_name, updated_at)
        VALUES (:id, :mid, :sid, :uid, :unid, :rname, :status, :pname, now())
        ON CONFLICT (meeting_id, user_id)
        DO UPDATE SET status = EXCLUDED.status, proxy_holder_name = EXCLUDED.proxy_holder_name, updated_at = now()
        """;

    private static final String SQL_FIND_RESOLUTIONS =
        "SELECT * FROM governance_resolution WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_RESOLUTION_TALLIES =
        "SELECT subject_id, choice, COUNT(*) AS cnt FROM governance_vote WHERE society_id = :sid AND subject_type = :stype GROUP BY subject_id, choice";

    private static final String SQL_INSERT_RESOLUTION = """
        INSERT INTO governance_resolution (id, society_id, resolution_number, title, description, category, voting_type, starts_at, ends_at, created_by)
        VALUES (:id, :sid, :num, :title, :desc, :cat, :vtype, now(), :endsAt, :by)
        """;

    private static final String SQL_FIND_RESOLUTION_BY_ID =
        "SELECT * FROM governance_resolution WHERE id = :id";

    private static final String SQL_FIND_EXISTING_VOTE = """
        SELECT id FROM governance_vote
        WHERE society_id = :sid AND subject_type = :stype AND subject_id = :subId
          AND COALESCE(unit_id, voter_user_id) = :dedup
        FOR UPDATE
        """;

    private static final String SQL_INSERT_VOTE = """
        INSERT INTO governance_vote (id, society_id, subject_type, subject_id, voter_user_id, unit_id, choice, vote_hash)
        VALUES (:id, :sid, :stype, :subId, :vid, :uid, :choice, :vhash)
        """;

    private static final String SQL_FIND_POLLS =
        "SELECT * FROM poll WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_ELECTIONS =
        "SELECT * FROM election WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_INSERT_ELECTION =
        "INSERT INTO election (id, society_id, title, description, status) VALUES (:id, :sid, :t, :d, :status)";

    private static final String SQL_FIND_NOMINATIONS = """
        SELECT id, candidate_name AS "candidateName", position_title AS "position",
               unit_label AS "unitLabel", manifesto, status, created_at
        FROM election_nomination
        WHERE society_id = :sid AND election_id = :eid
        ORDER BY created_at DESC
        """;

    private static final String SQL_INSERT_NOMINATION = """
        INSERT INTO election_nomination (
            id, society_id, election_id, candidate_id, candidate_name, unit_label, position_title, manifesto, status
        )
        VALUES (:id, :sid, :eid, :cid, :cname, :ul, :pos, :man, :status)
        """;

    private static final String SQL_FIND_BYLAWS =
        "SELECT * FROM society_bylaw_rule WHERE society_id = :sid ORDER BY effective_from DESC";

    private static final String SQL_FIND_BYLAW_BY_ID =
        "SELECT * FROM society_bylaw_rule WHERE id = :id AND society_id = :sid";

    private static final String SQL_ACKNOWLEDGE_RULE =
        "INSERT INTO rule_acknowledgement (id, rule_id, society_id, user_id, unit_id) VALUES (:id, :rid, :sid, :uid, :unid) ON CONFLICT DO NOTHING";

    private static final String SQL_FIND_MY_RULE_ACKNOWLEDGEMENTS =
        "SELECT * FROM rule_acknowledgement WHERE society_id = :sid AND user_id = :uid ORDER BY acknowledged_at DESC";

    private static final String SQL_FIND_RULE_VIOLATIONS =
        "SELECT * FROM rule_violation WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_COMPLIANCE_TASKS =
        "SELECT * FROM compliance_task WHERE society_id = :sid ORDER BY due_date";

    private static final String SQL_COMPLETE_COMPLIANCE_TASK =
        "UPDATE compliance_task SET status = :status WHERE id = :id AND society_id = :sid";

    private final DbSupport db;

    public GovernanceRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findMeetings(UUID societyId) {
        return db.queryList(SQL_FIND_MEETINGS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> insertMeeting(
            UUID id, UUID societyId, String title, String meetingType, String description, String venue,
            String meetingLink, Instant scheduledStart, Instant scheduledEnd, int quorumRequired,
            Object agenda, String calledBy) {
        db.update(
            SQL_INSERT_MEETING,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("mtype", meetingType)
                .addValue("desc", description)
                .addValue("venue", venue)
                .addValue("link", meetingLink)
                .addValue("start", Timestamp.from(scheduledStart))
                .addValue("end", Timestamp.from(scheduledEnd))
                .addValue("quorum", quorumRequired)
                .addValue("agenda", db.toJsonb(agenda))
                .addValue("by", calledBy)
        );
        return db.queryOneOrThrow(SQL_FIND_MEETING_BY_ID, Map.of(ApiConstants.KEY_ID, id), ErrorCode.MEETING_NOT_FOUND.name(), "Meeting not found");
    }

    public void upsertMeetingRsvp(
            UUID meetingId, UUID societyId, UUID userId, UUID unitId, String residentName, String status, String proxyHolderName) {
        db.update(
            SQL_UPSERT_MEETING_RSVP,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue("mid", meetingId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, userId)
                .addValue("unid", unitId)
                .addValue("rname", residentName)
                .addValue(PARAM_STATUS, status)
                .addValue("pname", proxyHolderName)
        );
    }

    public List<Map<String, Object>> findResolutions(UUID societyId) {
        return db.queryList(SQL_FIND_RESOLUTIONS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findResolutionVoteTallies(UUID societyId) {
        return db.queryList(SQL_FIND_RESOLUTION_TALLIES, Map.of(PARAM_SID, societyId, PARAM_SUBJECT_TYPE, VoteSubjectType.RESOLUTION.name()));
    }

    public Map<String, Object> insertResolution(
            UUID id, UUID societyId, String resolutionNumber, String title, String description,
            String category, String votingType, Instant endsAt, String createdBy) {
        db.update(
            SQL_INSERT_RESOLUTION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("num", resolutionNumber)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("desc", description)
                .addValue("cat", category)
                .addValue("vtype", votingType)
                .addValue("endsAt", Timestamp.from(endsAt))
                .addValue("by", createdBy)
        );
        return db.queryOneOrThrow(SQL_FIND_RESOLUTION_BY_ID, Map.of(ApiConstants.KEY_ID, id), ErrorCode.RESOLUTION_NOT_FOUND.name(), "Resolution not found");
    }

    public boolean hasExistingUnitOrVoterVote(UUID societyId, VoteSubjectType subjectType, UUID subjectId, UUID dedupKey) {
        return !db.queryList(
            SQL_FIND_EXISTING_VOTE,
            Map.of(PARAM_SID, societyId, PARAM_SUBJECT_TYPE, subjectType.name(), "subId", subjectId, "dedup", dedupKey)
        ).isEmpty();
    }

    public void insertVote(
            UUID id, UUID societyId, VoteSubjectType subjectType, UUID subjectId,
            UUID voterUserId, UUID unitId, String choice, String voteHash) {
        db.update(
            SQL_INSERT_VOTE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_SUBJECT_TYPE, subjectType.name())
                .addValue("subId", subjectId)
                .addValue("vid", voterUserId)
                .addValue(PARAM_UID, unitId)
                .addValue("choice", choice)
                .addValue("vhash", voteHash)
        );
    }

    public List<Map<String, Object>> findPolls(UUID societyId) {
        return db.queryList(SQL_FIND_POLLS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findElections(UUID societyId) {
        return db.queryList(SQL_FIND_ELECTIONS, Map.of(PARAM_SID, societyId));
    }

    public void insertElection(UUID id, UUID societyId, String title, String description) {
        db.update(
            SQL_INSERT_ELECTION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("t", title)
                .addValue("d", description)
                .addValue(PARAM_STATUS, ApiConstants.STATUS_ACTIVE)
        );
    }

    public List<Map<String, Object>> findNominations(UUID societyId, UUID electionId) {
        return db.queryList(SQL_FIND_NOMINATIONS, Map.of(PARAM_SID, societyId, "eid", electionId));
    }

    public void insertNomination(
            UUID id, UUID societyId, UUID electionId, UUID candidateId,
            String candidateName, String unitLabel, String position, String manifesto) {
        db.update(
            SQL_INSERT_NOMINATION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("eid", electionId)
                .addValue("cid", candidateId)
                .addValue("cname", candidateName)
                .addValue("ul", unitLabel)
                .addValue("pos", position)
                .addValue("man", manifesto)
                .addValue(PARAM_STATUS, NominationStatus.SUBMITTED.name())
        );
    }

    public List<Map<String, Object>> findBylaws(UUID societyId) {
        return db.queryList(SQL_FIND_BYLAWS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findBylawById(UUID ruleId, UUID societyId) {
        return db.queryList(SQL_FIND_BYLAW_BY_ID, Map.of(ApiConstants.KEY_ID, ruleId, PARAM_SID, societyId));
    }

    public void acknowledgeRule(UUID ruleId, UUID societyId, UUID userId, UUID unitId) {
        db.update(
            SQL_ACKNOWLEDGE_RULE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue("rid", ruleId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, userId)
                .addValue("unid", unitId)
        );
    }

    public List<Map<String, Object>> findMyRuleAcknowledgements(UUID societyId, UUID userId) {
        return db.queryList(SQL_FIND_MY_RULE_ACKNOWLEDGEMENTS, Map.of(PARAM_SID, societyId, PARAM_UID, userId));
    }

    public List<Map<String, Object>> findRuleViolations(UUID societyId) {
        return db.queryList(SQL_FIND_RULE_VIOLATIONS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findComplianceTasks(UUID societyId) {
        return db.queryList(SQL_FIND_COMPLIANCE_TASKS, Map.of(PARAM_SID, societyId));
    }

    public void completeComplianceTask(UUID taskId, UUID societyId) {
        int updated = db.update(
            SQL_COMPLETE_COMPLIANCE_TASK,
            Map.of(PARAM_STATUS, "COMPLIANT", ApiConstants.KEY_ID, taskId, PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.COMPLIANCE_TASK_NOT_FOUND.name(), "Compliance task not found");
    }
}
