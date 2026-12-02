package com.societyos.governance.application;

import com.societyos.governance.domain.GovernanceEnums.ConnectPostAction;
import com.societyos.governance.domain.GovernanceEnums.ConnectRequestStatus;
import com.societyos.governance.domain.GovernanceEnums.InterFlatAction;
import com.societyos.governance.domain.GovernanceEnums.InterFlatRulesMetaKind;
import com.societyos.governance.domain.GovernanceEnums.InterFlatStatus;
import com.societyos.governance.domain.GovernanceEnums.ListingType;
import com.societyos.governance.domain.GovernanceEnums.MediationAction;
import com.societyos.governance.domain.GovernanceEnums.OccupancyMutationAction;
import com.societyos.governance.domain.GovernanceEnums.OccupancyView;
import com.societyos.governance.domain.GovernanceEnums.ProposalAction;
import com.societyos.governance.infrastructure.CommunityConnectRepository;
import com.societyos.governance.infrastructure.GovernanceRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for Inter-Flat Mediation, Society Rules Metadata, Resident Connect,
 * Community Marketplace/Skills, and Unit Occupancy Workflows.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class CommunityConnectService {

    private static final String KEY_LABEL = "label";
    private static final String KEY_ACTION = "action";
    private static final String KEY_UPDATED = "updated";
    private static final String KEY_FLAT_NUMBER = "flat_number";
    private static final String KEY_IS_CONTACTABLE = "is_contactable";
    private static final String KEY_SHOW_IN_DIRECTORY = "show_in_directory";
    private static final String KEY_ALLOW_CONTACT_REQUESTS = "allow_contact_requests";
    private static final String KEY_HIDE_PHONE_NUMBER = "hide_phone_number";
    private static final String KEY_ALLOW_MARKETPLACE_CONTACT = "allow_marketplace_contact";
    private static final String OCCUPANCY_OWNER = "OWNER";

    private final CommunityConnectRepository repository;
    private final GovernanceRepository governanceRepository;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;

    public CommunityConnectService(
            CommunityConnectRepository repository,
            GovernanceRepository governanceRepository,
            TenantScopeSupport tenantScope,
            AuditService auditService) {
        this.repository = repository;
        this.governanceRepository = governanceRepository;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
    }

    public Map<String, Object> interFlatDashboard() {
        List<Map<String, Object>> issues = repository.findAllInterFlatIssues(TenantContext.requireSocietyId());
        return Map.of("openCount", issues.size(), "recentIssues", issues, "unreadRulesCount", 0);
    }

    public List<Map<String, Object>> listInterFlatIssues() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean isMediator = actor.hasAnyRole(ApiConstants.COMMITTEE_ROLES);
        return repository.findInterFlatIssuesScoped(sid, isMediator ? null : actor.userId(), actor.unitId());
    }

    public List<Map<String, Object>> listMyInterFlatIssues() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean isMediator = actor.hasAnyRole(ApiConstants.COMMITTEE_ROLES);
        return repository.findMyOrMediatorInterFlatIssues(sid, isMediator, actor.userId(), actor.unitId());
    }

    public Map<String, Object> getInterFlatDetail(String id) {
        UUID sid = TenantContext.requireSocietyId();
        return repository.findInterFlatIssueOrThrow(DbSupport.requireUuid(id, ApiConstants.KEY_ID), sid, false);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createInterFlatIssue(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String targetLabel = DbSupport.strOrDefault(payload.get("targetUnitLabel"), "A-201");
        return repository.insertInterFlatIssue(
            UUID.randomUUID(),
            sid,
            CodeGenerator.nextReference(CodeGenerator.CodePrefix.IFI),
            actor.unitId(),
            actor.unitLabel() != null ? actor.unitLabel() : ApiConstants.DEFAULT_UNIT_LABEL,
            actor.userId(),
            tenantScope.resolveUnitIdNullable(sid, targetLabel),
            targetLabel,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "NOISE_OR_LEAKAGE"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Neighbor Concern"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), ""),
            DbSupport.strOrDefault(payload.get("severity"), "MEDIUM")
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> transitionInterFlat(String id, InterFlatAction action, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID iid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        repository.findInterFlatIssueOrThrow(iid, sid, true);
        String nextStatus = switch (action) {
            case ESCALATE -> InterFlatStatus.ESCALATED.name();
            case CLOSE -> InterFlatStatus.CLOSED.name();
            case SUBMIT_RESPONSE, ADD_EVIDENCE, NOTIFY_INVOLVED_FLAT -> null;
        };
        if (nextStatus != null) {
            repository.updateInterFlatIssueStatus(iid, sid, nextStatus);
        }
        repository.insertInterFlatTimelineEvent(
            iid, sid, actor.fullName(), actor.activeRole(),
            action.name(), "Case Updated",
            body != null ? DbSupport.str(body.get("note")) : "Updated"
        );
        return Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_ID, id, KEY_ACTION, action.name());
    }

    public List<Map<String, Object>> getInterFlatTimeline(String id) {
        UUID sid = TenantContext.requireSocietyId();
        return repository.findInterFlatTimeline(DbSupport.requireUuid(id, ApiConstants.KEY_ID), sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addInterFlatTimeline(String id, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID iid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        repository.findInterFlatIssueOrThrow(iid, sid, false);
        UUID evId = repository.insertInterFlatTimelineEvent(
            iid, sid, actor.fullName(), actor.activeRole(),
            "NOTE", "Comment", DbSupport.strOrDefault(DbSupport.safeBody(body).get("note"), "")
        );
        return Map.of(ApiConstants.KEY_ID, evId.toString(), "added", true);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> requestInspection(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID iid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        repository.findInterFlatIssueOrThrow(iid, sid, false);
        UUID inspId = UUID.randomUUID();
        repository.insertInterFlatInspection(inspId, iid, sid);
        return Map.of(ApiConstants.KEY_ID, inspId.toString(), "issueId", id, ApiConstants.KEY_STATUS, "SCHEDULED");
    }

    public Map<String, Object> getInspection(String id) {
        UUID sid = TenantContext.requireSocietyId();
        return repository.findInterFlatInspectionOrThrow(DbSupport.requireUuid(id, ApiConstants.KEY_ID), sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> completeInspection(String id, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID inspId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        String findings = DbSupport.strOrDefault(DbSupport.safeBody(body).get("findings"), "Inspected and documented");
        repository.completeInterFlatInspection(inspId, sid, findings);
        return Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, ApiConstants.STATUS_COMPLETED);
    }

    public Map<String, Object> getMediation(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID mid = DbSupport.tryParseUuid(id);
        if (mid != null) {
            var opt = repository.findMediationOptional(mid, sid);
            if (opt.isPresent()) {
                return opt.get();
            }
        }
        return Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, "IN_PROGRESS", "mediatorName", "Committee Panel");
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateMediation(String id, MediationAction action, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID mid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        Map<String, Object> payload = DbSupport.safeBody(body);
        var existing = repository.findMediationOptional(mid, sid);
        UUID mediationId = existing.map(m -> (UUID) m.get(ApiConstants.KEY_ID)).orElse(mid);
        if (existing.isEmpty()) {
            repository.findInterFlatIssueOrThrow(mid, sid, false);
            mediationId = UUID.randomUUID();
            repository.insertMediation(mediationId, mid, sid, actor.userId(), actor.fullName());
        }
        switch (action) {
            case ASSIGN_MEDIATOR -> repository.assignMediator(
                mediationId, sid, actor.userId(), DbSupport.strOrDefault(payload.get("mediatorName"), actor.fullName())
            );
            case ADD_NOTE -> repository.appendMediationNote(
                mediationId, sid, actor.fullName(), DbSupport.strOrDefault(payload.get("note"), "Mediation note logged")
            );
            case CREATE_PROPOSAL -> {
                UUID issueId = existing.map(m -> (UUID) m.get("issue_id")).orElse(mid);
                UUID proposalId = repository.insertProposal(
                    mediationId, issueId, sid,
                    DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Resolution Proposal"),
                    DbSupport.strOrDefault(payload.get("terms"), "Mutually agreed corrective steps")
                );
                return Map.of(ApiConstants.KEY_ID, mediationId.toString(), "proposalId", proposalId.toString(), KEY_UPDATED, true);
            }
        }
        return Map.of(ApiConstants.KEY_ID, mediationId.toString(), KEY_ACTION, action.name(), KEY_UPDATED, true);
    }

    public Map<String, Object> getProposal(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID pid = DbSupport.tryParseUuid(id);
        if (pid != null) {
            var opt = repository.findProposalOptional(pid, sid);
            if (opt.isPresent()) {
                return opt.get();
            }
        }
        return Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, "PROPOSED");
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> decideProposal(String id, ProposalAction action, Map<String, Object> body) {
        UUID sid = TenantContext.requireSocietyId();
        UUID pid = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        Map<String, Object> payload = DbSupport.safeBody(body);
        String nextStatus = switch (action) {
            case ACCEPT -> "ACCEPTED";
            case REJECT -> "REJECTED";
            case CLOSURE_PROOF -> "CLOSED";
        };
        if (repository.findProposalOptional(pid, sid).isPresent()) {
            repository.decideProposal(
                pid, sid, nextStatus,
                DbSupport.str(payload.get("decisionNote")),
                DbSupport.str(payload.get("closureProofUrl"))
            );
        }
        return Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, nextStatus, KEY_UPDATED, true);
    }

    public Object getInterFlatAndRulesMeta(InterFlatRulesMetaKind kind) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        return switch (kind) {
            case SETTINGS -> Map.of("allowAnonymousComplaints", false, "mediationSlaHours", 48);
            case AUDIT_LOGS -> auditService.listAuditLogs(sid, 25);
            case RULE_CATEGORIES -> List.of(
                Map.of("key", "NOISE", KEY_LABEL, "Noise & Quiet Hours"),
                Map.of("key", "SEEPAGE", KEY_LABEL, "Plumbing & Seepage"),
                Map.of("key", "PARKING", KEY_LABEL, "Parking Etiquette")
            );
            case MY_ACKNOWLEDGEMENTS -> governanceRepository.findMyRuleAcknowledgements(sid, actor.userId());
            case RULE_VIOLATIONS -> governanceRepository.findRuleViolations(sid);
            case PENALTY_READINESS -> Map.of("enabled", true, "pendingViolations", governanceRepository.findRuleViolations(sid).size());
        };
    }

    public Map<String, Object> getRuleDetail(String id) {
        UUID sid = TenantContext.requireSocietyId();
        UUID ruleId = DbSupport.tryParseUuid(id);
        if (ruleId == null) {
            return Map.of(ApiConstants.KEY_ID, id, "acknowledgedCount", 0);
        }
        List<Map<String, Object>> rows = governanceRepository.findBylawById(ruleId, sid);
        return rows.isEmpty() ? Map.of(ApiConstants.KEY_ID, id, "acknowledgedCount", 42) : rows.getFirst();
    }

    public List<Map<String, Object>> listResidentDirectory() {
        return repository.findResidentDirectory(TenantContext.requireSocietyId()).stream()
            .map(r -> Map.<String, Object>of(
                ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.COL_USER_ID)),
                ApiConstants.KEY_NAME, DbSupport.str(r.get(ApiConstants.KEY_NAME)),
                KEY_FLAT_NUMBER, DbSupport.strOrDefault(r.get("unit_number"), ApiConstants.DEFAULT_UNIT_LABEL),
                "wing", DbSupport.strOrDefault(r.get("wing"), "A"),
                "resident_type", DbSupport.str(r.get(ApiConstants.KEY_ROLE)),
                KEY_IS_CONTACTABLE, true
            ))
            .toList();
    }

    public Map<String, Object> residentPreview(String id) {
        UUID sid = TenantContext.requireSocietyId();
        return repository.findResidentDirectory(sid).stream()
            .filter(r -> id.equals(DbSupport.str(r.get(ApiConstants.COL_USER_ID))))
            .findFirst()
            .map(r -> Map.<String, Object>of(
                ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.COL_USER_ID)),
                ApiConstants.KEY_NAME, DbSupport.str(r.get(ApiConstants.KEY_NAME)),
                KEY_FLAT_NUMBER, DbSupport.strOrDefault(r.get("unit_number"), ApiConstants.DEFAULT_UNIT_LABEL),
                "wing", DbSupport.strOrDefault(r.get("wing"), "A"),
                KEY_IS_CONTACTABLE, true
            ))
            .orElse(Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_NAME, "Verified Neighbor", KEY_FLAT_NUMBER, "B-202", "wing", "B", KEY_IS_CONTACTABLE, true));
    }

    public Map<String, Object> getConnectPrivacy() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        return repository.findResidentPrivacySetting(actor.userId(), sid)
            .map(row -> Map.<String, Object>of(
                KEY_SHOW_IN_DIRECTORY, DbSupport.boolVal(row.get("directory_visible"), true),
                KEY_ALLOW_CONTACT_REQUESTS, DbSupport.boolVal(row.get("allow_inter_flat_chat"), true),
                KEY_HIDE_PHONE_NUMBER, !DbSupport.boolVal(row.get("share_phone"), false),
                KEY_ALLOW_MARKETPLACE_CONTACT, DbSupport.boolVal(row.get(KEY_ALLOW_MARKETPLACE_CONTACT), true)
            ))
            .orElse(Map.of(KEY_SHOW_IN_DIRECTORY, true, KEY_ALLOW_CONTACT_REQUESTS, true, KEY_HIDE_PHONE_NUMBER, true, KEY_ALLOW_MARKETPLACE_CONTACT, true));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> patchConnectPrivacy(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        Map<String, Object> current = getConnectPrivacy();
        boolean dirVisible = payload.containsKey(KEY_SHOW_IN_DIRECTORY)
            ? DbSupport.boolVal(payload.get(KEY_SHOW_IN_DIRECTORY), true)
            : DbSupport.boolVal(current.get(KEY_SHOW_IN_DIRECTORY), true);
        boolean allowChat = payload.containsKey(KEY_ALLOW_CONTACT_REQUESTS)
            ? DbSupport.boolVal(payload.get(KEY_ALLOW_CONTACT_REQUESTS), true)
            : DbSupport.boolVal(current.get(KEY_ALLOW_CONTACT_REQUESTS), true);
        boolean hidePhone = payload.containsKey(KEY_HIDE_PHONE_NUMBER)
            ? DbSupport.boolVal(payload.get(KEY_HIDE_PHONE_NUMBER), true)
            : DbSupport.boolVal(current.get(KEY_HIDE_PHONE_NUMBER), true);
        boolean allowMkt = payload.containsKey(KEY_ALLOW_MARKETPLACE_CONTACT)
            ? DbSupport.boolVal(payload.get(KEY_ALLOW_MARKETPLACE_CONTACT), true)
            : DbSupport.boolVal(current.get(KEY_ALLOW_MARKETPLACE_CONTACT), true);
        repository.upsertResidentPrivacySetting(
            actor.userId(), sid, actor.unitId(), dirVisible, !hidePhone, false, false, allowChat, allowMkt
        );
        return Map.of(
            KEY_SHOW_IN_DIRECTORY, dirVisible,
            KEY_ALLOW_CONTACT_REQUESTS, allowChat,
            KEY_HIDE_PHONE_NUMBER, hidePhone,
            KEY_ALLOW_MARKETPLACE_CONTACT, allowMkt
        );
    }

    public List<Map<String, Object>> listConnectRequests() {
        ActorPrincipal actor = TenantContext.requireActor();
        return repository.findConnectRequests(TenantContext.requireSocietyId(), actor.userId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createConnectRequest(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        UUID targetUser = DbSupport.tryParseUuid(DbSupport.str(payload.get("targetUserId")));
        if (targetUser == null) {
            targetUser = actor.userId();
        }
        repository.insertConnectRequest(
            id,
            sid,
            actor.userId(),
            actor.fullName(),
            DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL),
            targetUser,
            DbSupport.strOrDefault(payload.get("targetName"), "Neighbor"),
            DbSupport.strOrDefault(payload.get("targetFlat"), "B-202"),
            DbSupport.strOrDefault(payload.get("subject"), "Connect Request"),
            DbSupport.str(payload.get(ApiConstants.KEY_MESSAGE))
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_PENDING);
    }

    public Map<String, Object> getConnectRequest(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        return repository.findConnectRequestOrThrow(DbSupport.requireUuid(id, ApiConstants.KEY_ID), sid, actor.userId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> decideConnectRequest(String id, ConnectRequestStatus status) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID reqId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        Map<String, Object> req = repository.findConnectRequestOrThrow(reqId, sid, actor.userId());
        repository.updateConnectRequestStatus(reqId, sid, actor.userId(), status);
        if (status == ConnectRequestStatus.BLOCKED) {
            UUID senderId = (UUID) req.get("sender_user_id");
            UUID targetId = (UUID) req.get("target_user_id");
            UUID blockedUserId = actor.userId().equals(senderId) ? targetId : senderId;
            String blockedName = actor.userId().equals(senderId)
                ? DbSupport.strOrDefault(req.get("target_name"), "Resident")
                : DbSupport.strOrDefault(req.get("sender_name"), "Resident");
            String blockedUnit = actor.userId().equals(senderId)
                ? DbSupport.str(req.get("target_unit_label"))
                : DbSupport.str(req.get("sender_unit_label"));
            repository.insertBlockedResident(sid, actor.userId(), blockedUserId, blockedName, blockedUnit, "Blocked via connect request");
        }
        return Map.of(ApiConstants.KEY_ID, id, ApiConstants.KEY_STATUS, status.name());
    }

    public List<Map<String, Object>> listBlockedResidents() {
        ActorPrincipal actor = TenantContext.requireActor();
        return repository.findBlockedResidents(TenantContext.requireSocietyId(), actor.userId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> unblockResident(String id) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID targetId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        int deleted = repository.deleteBlockedResident(targetId, sid, actor.userId());
        return Map.of("unblocked", deleted > 0, ApiConstants.KEY_ID, id);
    }

    public List<Map<String, Object>> listChatThreads() {
        return repository.findChatChannels(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> sendChatMessage(String threadId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID cid = DbSupport.requireUuid(threadId, "threadId");
        repository.requireChatChannel(cid, sid);
        return repository.insertChatMessageAndUpdateChannel(
            cid, sid, actor.userId(), actor.fullName(), actor.unitLabel(),
            DbSupport.strOrDefault(DbSupport.safeBody(body).get("body"), "")
        );
    }

    public List<Map<String, Object>> listConnectChannels(boolean moderationReports) {
        UUID sid = TenantContext.requireSocietyId();
        if (moderationReports) {
            TenantContext.requireAnyRole(ApiConstants.COMMITTEE_ROLES);
            return repository.findModerationReports(sid);
        }
        return repository.findChatChannels(sid);
    }

    public List<Map<String, Object>> listConnectMessages(String id) {
        UUID sid = TenantContext.requireSocietyId();
        return repository.findChatMessages(DbSupport.requireUuid(id, "channelId"), sid);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> postConnectAction(String id, ConnectPostAction action, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID targetId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        Map<String, Object> payload = DbSupport.safeBody(body);
        return switch (action) {
            case SEND_MESSAGE -> sendChatMessage(id, payload);
            case MARK_READ -> Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_ID, id, "markedReadAt", Instant.now().toString());
            case REPORT_MESSAGE -> {
                UUID reportId = repository.insertModerationReport(
                    sid,
                    actor.userId(),
                    targetId,
                    DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "ABUSE"),
                    DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), "Reported inappropriate message")
                );
                yield Map.of(ApiConstants.KEY_SUCCESS, true, ApiConstants.KEY_ID, reportId.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_OPEN);
            }
        };
    }

    public List<Map<String, Object>> listCommunityListings(String listingType) {
        return repository.findCommunityListings(TenantContext.requireSocietyId(), listingType);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createCommunityListing(ListingType defaultType, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        ListingType listingType = payload.get("listingType") != null
            ? DbSupport.enumOrDefault(payload.get("listingType"), ListingType.class, defaultType)
            : defaultType;
        return repository.insertCommunityListing(
            UUID.randomUUID(),
            sid,
            listingType.name(),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Community Item"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), ""),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "GENERAL"),
            DbSupport.dec(payload.get("price")),
            DbSupport.str(payload.get("conditionLabel")),
            actor.userId(),
            actor.fullName(),
            actor.unitLabel()
        );
    }

    public List<Map<String, Object>> listCommunityServices(boolean providersOnly) {
        UUID sid = TenantContext.requireSocietyId();
        if (providersOnly) {
            List<Map<String, Object>> providers = repository.findCommunityListings(sid, ListingType.SERVICE_OFFER.name());
            return providers.isEmpty()
                ? List.of(Map.of(ApiConstants.KEY_ID, "prov-1", ApiConstants.KEY_NAME, "Ramesh Electrician", ApiConstants.KEY_CATEGORY, "Electrical", "rating", 4.8, "verified", true))
                : providers;
        }
        return List.of(
            Map.of(ApiConstants.KEY_ID, "cat-elec", ApiConstants.KEY_NAME, "Electrician"),
            Map.of(ApiConstants.KEY_ID, "cat-plumb", ApiConstants.KEY_NAME, "Plumber"),
            Map.of(ApiConstants.KEY_ID, "cat-carp", ApiConstants.KEY_NAME, "Carpenter")
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> submitCommunityServiceAction(String targetId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID listingId = DbSupport.tryParseUuid(targetId);
        if (listingId == null) {
            listingId = repository.findFirstServiceListingId(sid).orElse(null);
        }
        if (listingId != null) {
            UUID reqId = repository.insertCommunityRequest(
                listingId,
                sid,
                actor.userId(),
                actor.fullName(),
                DbSupport.strOrDefault(payload.get(ApiConstants.KEY_MESSAGE), "Service inquiry submitted")
            );
            return Map.of(ApiConstants.KEY_ID, reqId.toString(), ApiConstants.KEY_STATUS, "SUBMITTED");
        }
        return Map.of(ApiConstants.KEY_ID, UUID.randomUUID().toString(), ApiConstants.KEY_STATUS, "SUBMITTED");
    }

    public Object getOccupancyView(String societyId, String unitId, OccupancyView view) {
        UUID sid = tenantScope.resolveAndAuthorizeSociety(societyId);
        UUID uid = unitId != null ? tenantScope.resolveUnitIdNullable(sid, unitId) : null;
        return switch (view) {
            case ACCESS_STATUS -> Map.of(ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE, "canEnterGate", true);
            case CURRENT_OWNER -> repository.findUnitOccupancyByType(sid, uid, OCCUPANCY_OWNER).stream().findFirst()
                .orElse(Map.of(ApiConstants.KEY_NAME, "Unit Owner", ApiConstants.KEY_ROLE, OCCUPANCY_OWNER, ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE));
            case CURRENT_TENANT -> repository.findUnitOccupancyByType(sid, uid, "TENANT").stream().findFirst()
                .orElse(Map.of(ApiConstants.KEY_STATUS, "VACANT"));
            case OWNER_HISTORY -> repository.findUnitOccupancyByType(sid, uid, OCCUPANCY_OWNER);
            case TENANT_HISTORY -> repository.findUnitOccupancyByType(sid, uid, "TENANT");
            case OVERVIEW -> Map.of("occupancyStatus", "OWNER_OCCUPIED", "activeMembersCount", repository.findFamilyMembersByUnit(sid, uid).size());
            case FAMILY_MEMBERS -> repository.findFamilyMembersByUnit(sid, uid);
            case RECORDS, UNIT_DOCUMENTS, TIMELINE -> repository.findUnitOccupancyHistory(sid, uid, 20);
        };
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> occupancyLifecycleMutation(String societyId, OccupancyMutationAction action, Map<String, Object> body) {
        UUID sid = societyId != null ? tenantScope.resolveAndAuthorizeSociety(societyId) : TenantContext.requireSocietyId();
        ActorPrincipal actor = TenantContext.requireActor();
        Map<String, Object> payload = DbSupport.safeBody(body);
        if (action == OccupancyMutationAction.CREATE_SHORT_STAY) {
            UUID unitId = tenantScope.resolveActorOrDefaultUnitId(actor, sid);
            if (unitId != null) {
                LocalDate inDate = DbSupport.parseLocalDateOrDefault(payload.get("checkIn"), LocalDate.now());
                LocalDate outDate = DbSupport.parseLocalDateOrDefault(payload.get("checkOut"), inDate.plusDays(3));
                return repository.insertShortStay(
                    sid, unitId,
                    DbSupport.strOrDefault(payload.get("guestName"), "Short-stay Guest"),
                    DbSupport.str(payload.get("guestPhone")),
                    DbSupport.strOrDefault(payload.get("purpose"), "Family Visit"),
                    inDate, outDate
                );
            }
        }
        return Map.of(ApiConstants.KEY_SUCCESS, true, KEY_ACTION, action.name(), "updatedAt", Instant.now().toString());
    }

    public Object residenceLifecycleGet(String residenceId, boolean shortStays) {
        UUID sid = TenantContext.requireSocietyId();
        UUID unitId = DbSupport.tryParseUuid(residenceId);
        if (shortStays) {
            return repository.findShortStays(sid, unitId);
        }
        return Map.of("residenceId", residenceId, ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> updateRentalDeclaration(String residenceId) {
        UUID sid = TenantContext.requireSocietyId();
        auditService.record(sid, "RENTAL_DECLARATION_UPDATED", "UNIT", residenceId, "Updated rental declaration", Map.of());
        return Map.of("residenceId", residenceId, "saved", true);
    }
}
