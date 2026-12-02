package com.societyos.governance.application;

import com.societyos.governance.domain.GovernanceEnums.VoteSubjectType;
import com.societyos.governance.infrastructure.GovernanceRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Application service for Committee Governance: Meetings, RSVP/Proxies, Resolutions, E-Voting, Elections &amp; Compliance.
 *
 * <p>{@link #castVote} uses {@link Isolation#SERIALIZABLE} to strictly enforce one-unit-one-vote semantics
 * against concurrent submissions from residents belonging to the same flat.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class GovernanceService {

    private static final String[] COMPLIANCE_COMPLETE_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_TREASURER,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_SUPER_ADMIN
    };

    private final GovernanceRepository repository;
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public GovernanceService(
            GovernanceRepository repository,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.repository = repository;
        this.auditService = auditService;
        this.featureFlagService = featureFlagService;
    }

    public List<Map<String, Object>> listMeetings() {
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.GOVERNANCE_POLLS.flagKey());
        return repository.findMeetings(sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createMeeting(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.GOVERNANCE_POLLS.flagKey());
        Map<String, Object> payload = DbSupport.safeBody(body);
        Instant start = parseInstant(DbSupport.str(payload.get("scheduledStart")), Instant.now().plusSeconds(86400));
        Instant end = parseInstant(DbSupport.str(payload.get("scheduledEnd")), start.plusSeconds(7200));
        return repository.insertMeeting(
            UUID.randomUUID(),
            sid,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Managing Committee Meeting"),
            DbSupport.strOrDefault(payload.get("meetingType"), "MANAGING_COMMITTEE"),
            DbSupport.str(payload.get(ApiConstants.KEY_DESCRIPTION)),
            DbSupport.strOrDefault(payload.get("venue"), "Clubhouse Hall"),
            DbSupport.str(payload.get("meetingLink")),
            start,
            end,
            DbSupport.intVal(payload.get("quorumRequired"), 10),
            payload.getOrDefault("agenda", List.of()),
            actor.fullName()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> rsvpMeeting(String meetingId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID mid = DbSupport.requireUuid(meetingId, "meetingId");
        Map<String, Object> payload = DbSupport.safeBody(body);
        repository.upsertMeetingRsvp(
            mid,
            sid,
            actor.userId(),
            actor.unitId(),
            actor.fullName(),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_STATUS), "ATTENDING"),
            DbSupport.str(payload.get("proxyHolderName"))
        );
        return Map.of("rsvpRecorded", true);
    }

    public List<Map<String, Object>> listResolutions() {
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.GOVERNANCE_POLLS.flagKey());
        List<Map<String, Object>> rows = repository.findResolutions(sid);
        Map<Object, List<Map<String, Object>>> talliesByRes = repository.findResolutionVoteTallies(sid).stream()
            .collect(Collectors.groupingBy(r -> r.get("subject_id")));

        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            item.put("tally", talliesByRes.getOrDefault(row.get(ApiConstants.KEY_ID), List.of()));
            result.add(item);
        }
        return result;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createResolution(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.GOVERNANCE_POLLS.flagKey());
        Map<String, Object> payload = DbSupport.safeBody(body);
        return repository.insertResolution(
            UUID.randomUUID(),
            sid,
            CodeGenerator.nextReference(CodeGenerator.CodePrefix.RES),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Society Resolution"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), ""),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "GENERAL"),
            DbSupport.strOrDefault(payload.get("votingType"), "SIMPLE_MAJORITY"),
            Instant.now().plusSeconds(7L * 86400),
            actor.fullName()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.SERIALIZABLE)
    public Map<String, Object> castVote(String id, VoteSubjectType subjectType, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.GOVERNANCE_POLLS.flagKey());
        UUID subjectId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String choice = DbSupport.strOrDefault(
            payload.get("choice"),
            DbSupport.strOrDefault(payload.get("optionId"), "APPROVE")
        );

        UUID dedupKey = actor.unitId() != null ? actor.unitId() : actor.userId();
        if (repository.hasExistingUnitOrVoterVote(sid, subjectType, subjectId, dedupKey)) {
            throw SocietyOsException.conflict(
                "A vote has already been cast by this flat/member for this " + subjectType.name().toLowerCase()
            );
        }

        UUID voteId = UUID.randomUUID();
        String voteHash = DbSupport.sha256Hex(sid + "|" + subjectType.name() + "|" + subjectId + "|" + dedupKey + "|" + choice);
        repository.insertVote(voteId, sid, subjectType, subjectId, actor.userId(), actor.unitId(), choice, voteHash);
        auditService.record(
            sid, AuditAction.GOVERNANCE_VOTE_CAST.name(), subjectType.name(), subjectId.toString(),
            "Cast verifiable vote " + voteHash.substring(0, 12), Map.of()
        );
        return Map.of("voteId", voteId.toString(), "voteHash", voteHash, "choice", choice);
    }

    public List<Map<String, Object>> listPolls() {
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.GOVERNANCE_POLLS.flagKey());
        return repository.findPolls(sid);
    }

    public List<Map<String, Object>> listElections() {
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.GOVERNANCE_POLLS.flagKey());
        return repository.findElections(sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createElection(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID eid = UUID.randomUUID();
        String title = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Managing Committee Election");
        String positions = DbSupport.strOrDefault(payload.get("positions"), "President, Secretary, Treasurer");
        repository.insertElection(eid, sid, title, positions);
        return Map.of(ApiConstants.KEY_ID, eid.toString(), ApiConstants.KEY_TITLE, title, ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE);
    }

    public List<Map<String, Object>> listNominations(String electionId) {
        UUID sid = TenantContext.requireSocietyId();
        UUID eid = DbSupport.requireUuid(electionId, "electionId");
        return repository.findNominations(sid, eid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createNomination(String electionId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID eid = DbSupport.requireUuid(electionId, "electionId");
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID nid = UUID.randomUUID();
        String candidateName = DbSupport.strOrDefault(payload.get("candidateName"), actor.fullName());
        String position = DbSupport.strOrDefault(payload.get("position"), ApiConstants.ROLE_COMMITTEE_MEMBER);
        String manifesto = DbSupport.strOrDefault(payload.get("manifesto"), "");
        String unitLabel = DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL);
        repository.insertNomination(nid, sid, eid, actor.userId(), candidateName, unitLabel, position, manifesto);
        return Map.of(ApiConstants.KEY_ID, nid.toString(), "candidateName", candidateName, "position", position, ApiConstants.KEY_STATUS, "SUBMITTED");
    }

    public List<Map<String, Object>> listRulesAndBylaws() {
        return repository.findBylaws(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> acknowledgeRule(String ruleId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID rid = DbSupport.requireUuid(ruleId, "ruleId");
        repository.acknowledgeRule(rid, sid, actor.userId(), actor.unitId());
        return Map.of("acknowledged", true);
    }

    public List<Map<String, Object>> listComplianceTasks() {
        return repository.findComplianceTasks(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> completeComplianceTask(String taskId) {
        TenantContext.requireAnyRole(COMPLIANCE_COMPLETE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        repository.completeComplianceTask(DbSupport.requireUuid(taskId, "taskId"), sid);
        return Map.of("completed", true);
    }

    private static Instant parseInstant(String raw, Instant fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException _) {
            return fallback;
        }
    }
}
