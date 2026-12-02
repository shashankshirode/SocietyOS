package com.societyos.governance.infrastructure;

import com.societyos.governance.domain.GovernanceEnums.ConnectRequestStatus;
import com.societyos.governance.domain.GovernanceEnums.ListingType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for Inter-Flat Mediation/Proposals/Inspections, Resident Connect Directory,
 * Blocked Users, Privacy Settings, Moderation Reports, Chat, Community Listings, and Unit Occupancy.
 */
@Repository
public class CommunityConnectRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String PARAM_IID = "iid";
    private static final String PARAM_CID = "cid";
    private static final String PARAM_STATUS = "status";
    private static final String MSG_ISSUE_NOT_FOUND = "Inter-flat issue not found";
    private static final String MSG_CONNECT_NOT_FOUND = "Connect request not found";

    private static final String SQL_FIND_ALL_INTER_FLAT =
        "SELECT * FROM inter_flat_issue WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_INTER_FLAT_SCOPED = """
        SELECT * FROM inter_flat_issue
        WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR reporter_user_id = :uid OR target_unit_id = :unid)
        ORDER BY created_at DESC
        """;

    private static final String SQL_FIND_MY_OR_MEDIATOR_INTER_FLAT = """
        SELECT * FROM inter_flat_issue
        WHERE society_id = :sid
          AND (:isMed = TRUE OR reporter_user_id = :uid OR reporter_unit_id = :unid OR target_unit_id = :unid)
        ORDER BY created_at DESC
        """;

    private static final String SQL_FIND_INTER_FLAT_BY_ID =
        "SELECT * FROM inter_flat_issue WHERE id = :id AND society_id = :sid";

    private static final String SQL_LOCK_INTER_FLAT_BY_ID =
        "SELECT * FROM inter_flat_issue WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_INSERT_INTER_FLAT_ISSUE = """
        INSERT INTO inter_flat_issue (id, society_id, issue_number, reporter_unit_id, reporter_unit_label, reporter_user_id,
                                      target_unit_id, target_unit_label, category, title, description, severity)
        VALUES (:id, :sid, :num, :runit, :runitLabel, :ruser, :tunit, :tunitLabel, :cat, :title, :desc, :sev)
        """;

    private static final String SQL_UPDATE_INTER_FLAT_STATUS =
        "UPDATE inter_flat_issue SET status = :status, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_INTER_FLAT_TIMELINE = """
        INSERT INTO inter_flat_timeline_event (id, issue_id, society_id, actor_name, actor_role, event_type, title, note)
        VALUES (:id, :iid, :sid, :an, :ar, :et, :t, :n)
        """;

    private static final String SQL_FIND_INTER_FLAT_TIMELINE =
        "SELECT * FROM inter_flat_timeline_event WHERE issue_id = :iid AND society_id = :sid ORDER BY created_at";

    private static final String SQL_INSERT_INSPECTION =
        "INSERT INTO inter_flat_inspection (id, issue_id, society_id) VALUES (:id, :iid, :sid)";

    private static final String SQL_FIND_INSPECTION =
        "SELECT * FROM inter_flat_inspection WHERE id = :id AND society_id = :sid";

    private static final String SQL_COMPLETE_INSPECTION =
        "UPDATE inter_flat_inspection SET status = :status, findings = :f, completed_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_MEDIATION =
        "SELECT * FROM inter_flat_mediation WHERE (id = :id OR issue_id = :id) AND society_id = :sid ORDER BY created_at DESC LIMIT 1";

    private static final String SQL_INSERT_MEDIATION = """
        INSERT INTO inter_flat_mediation (id, issue_id, society_id, mediator_id, mediator_name, notes_json, status)
        VALUES (:id, :iid, :sid, :mid, :mname, :notes, :status)
        """;

    private static final String SQL_UPDATE_MEDIATION_ASSIGN =
        "UPDATE inter_flat_mediation SET mediator_id = :mid, mediator_name = :mname, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_APPEND_MEDIATION_NOTE =
        "UPDATE inter_flat_mediation SET notes_json = notes_json || :noteJson::jsonb, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_PROPOSAL =
        "SELECT * FROM inter_flat_resolution_proposal WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_PROPOSAL = """
        INSERT INTO inter_flat_resolution_proposal (id, mediation_id, issue_id, society_id, title, terms, status)
        VALUES (:id, :mid, :iid, :sid, :title, :terms, 'PROPOSED')
        """;

    private static final String SQL_DECIDE_PROPOSAL = """
        UPDATE inter_flat_resolution_proposal
        SET status = COALESCE(:status, status),
            decision_note = COALESCE(:note, decision_note),
            closure_proof_url = COALESCE(:proofUrl, closure_proof_url),
            updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_FIND_CHAT_CHANNELS =
        "SELECT * FROM chat_channel WHERE society_id = :sid ORDER BY last_message_at DESC";

    private static final String SQL_LOCK_CHAT_CHANNEL =
        "SELECT id FROM chat_channel WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_INSERT_CHAT_MESSAGE = """
        INSERT INTO chat_message (id, channel_id, society_id, sender_user_id, sender_name, sender_unit, body)
        VALUES (:id, :cid, :sid, :uid, :uname, :uunit, :body)
        """;

    private static final String SQL_TOUCH_CHAT_CHANNEL =
        "UPDATE chat_channel SET last_message_at = now() WHERE id = :cid AND society_id = :sid";

    private static final String SQL_FIND_CHAT_MESSAGE_BY_ID =
        "SELECT * FROM chat_message WHERE id = :id";

    private static final String SQL_FIND_CHAT_MESSAGES =
        "SELECT * FROM chat_message WHERE channel_id = :cid AND society_id = :sid ORDER BY created_at";

    private static final String SQL_INSERT_MODERATION_REPORT = """
        INSERT INTO resident_moderation_report (id, society_id, reporter_user_id, message_id, category, description)
        VALUES (:id, :sid, :uid, :msgId, :cat, :desc)
        """;

    private static final String SQL_FIND_COMMUNITY_LISTINGS = """
        SELECT * FROM community_listing
        WHERE society_id = :sid AND (CAST(:ltype AS varchar) IS NULL OR listing_type = :ltype)
        ORDER BY created_at DESC
        """;

    private static final String SQL_INSERT_COMMUNITY_LISTING = """
        INSERT INTO community_listing (id, society_id, listing_type, title, description, category, price, condition_label,
                                       owner_user_id, owner_name, owner_unit)
        VALUES (:id, :sid, :ltype, :title, :desc, :cat, :price, :cond, :uid, :uname, :uunit)
        """;

    private static final String SQL_FIND_COMMUNITY_LISTING_BY_ID =
        "SELECT * FROM community_listing WHERE id = :id";

    private static final String SQL_INSERT_COMMUNITY_REQUEST = """
        INSERT INTO community_request (id, listing_id, society_id, requester_user_id, requester_name, message, status)
        VALUES (:id, :lid, :sid, :uid, :rname, :msg, 'PENDING')
        """;

    private static final String SQL_FIND_RESIDENT_DIRECTORY = """
        SELECT m.id, m.user_id, COALESCE(p.full_name, u.phone_e164) AS name, un.unit_number, un.wing, m.role
        FROM society_membership m
        JOIN user_account u ON u.id = m.user_id
        LEFT JOIN person p ON p.id = u.person_id
        LEFT JOIN unit un ON un.id = m.unit_id
        LEFT JOIN resident_privacy_setting priv ON priv.user_id = u.id AND priv.society_id = m.society_id
        WHERE m.society_id = :sid AND m.unit_id IS NOT NULL AND COALESCE(priv.directory_visible, TRUE) = TRUE
        ORDER BY un.unit_number
        """;

    private static final String SQL_FIND_RESIDENT_PRIVACY =
        "SELECT * FROM resident_privacy_setting WHERE user_id = :uid AND society_id = :sid";

    private static final String SQL_UPSERT_RESIDENT_PRIVACY = """
        INSERT INTO resident_privacy_setting (id, user_id, society_id, unit_id, directory_visible, share_phone, share_email, share_vehicle, allow_inter_flat_chat, allow_marketplace_contact, updated_at)
        VALUES (:id, :uid, :sid, :unid, :dirVis, :sharePhone, :shareEmail, :shareVeh, :allowChat, :allowMkt, now())
        ON CONFLICT (user_id, society_id) DO UPDATE SET
            directory_visible = EXCLUDED.directory_visible,
            share_phone = EXCLUDED.share_phone,
            share_email = EXCLUDED.share_email,
            share_vehicle = EXCLUDED.share_vehicle,
            allow_inter_flat_chat = EXCLUDED.allow_inter_flat_chat,
            allow_marketplace_contact = EXCLUDED.allow_marketplace_contact,
            updated_at = now()
        """;

    private static final String SQL_FIND_BLOCKED_RESIDENTS =
        "SELECT * FROM resident_blocked_user WHERE society_id = :sid AND user_id = :uid ORDER BY created_at DESC";

    private static final String SQL_INSERT_BLOCKED_RESIDENT = """
        INSERT INTO resident_blocked_user (id, society_id, user_id, blocked_user_id, blocked_name, blocked_unit, reason)
        VALUES (:id, :sid, :uid, :buid, :bname, :bunit, :reason)
        ON CONFLICT (society_id, user_id, blocked_user_id) DO NOTHING
        """;

    private static final String SQL_DELETE_BLOCKED_RESIDENT =
        "DELETE FROM resident_blocked_user WHERE (id = :id OR blocked_user_id = :id) AND society_id = :sid AND user_id = :uid";

    private static final String SQL_FIND_CONNECT_REQUESTS =
        "SELECT * FROM resident_contact_request WHERE society_id = :sid AND (sender_user_id = :uid OR target_user_id = :uid) ORDER BY created_at DESC";

    private static final String SQL_INSERT_CONNECT_REQUEST = """
        INSERT INTO resident_contact_request (id, society_id, sender_user_id, sender_name, sender_unit_label,
                                              target_user_id, target_name, target_unit_label, subject, message)
        VALUES (:id, :sid, :suid, :sn, :sul, :tuid, :tn, :tul, :sub, :msg)
        """;

    private static final String SQL_FIND_CONNECT_REQUEST_BY_ID =
        "SELECT * FROM resident_contact_request WHERE id = :id AND society_id = :sid AND (sender_user_id = :uid OR target_user_id = :uid)";

    private static final String SQL_UPDATE_CONNECT_REQUEST_STATUS = """
        UPDATE resident_contact_request
        SET status = :status, updated_at = now()
        WHERE id = :id AND society_id = :sid AND (sender_user_id = :uid OR target_user_id = :uid)
        """;

    private static final String SQL_FIND_MODERATION_REPORTS =
        "SELECT * FROM resident_moderation_report WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_FAMILY_MEMBERS =
        "SELECT * FROM family_member WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)";

    private static final String SQL_FIND_UNIT_OCCUPANCY_HISTORY =
        "SELECT * FROM unit_occupancy WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC LIMIT :lim";

    private static final String SQL_FIND_UNIT_OCCUPANCY_BY_TYPE =
        "SELECT * FROM unit_occupancy WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) AND occupancy_type = :otype ORDER BY created_at DESC";

    private static final String SQL_FIND_SHORT_STAYS =
        "SELECT * FROM short_stay_registration WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC";

    private static final String SQL_INSERT_SHORT_STAY = """
        INSERT INTO short_stay_registration (id, society_id, unit_id, guest_name, guest_phone, purpose, check_in, check_out, status)
        VALUES (:id, :sid, :uid, :gname, :gphone, :purpose, :cin, :cout, 'ACTIVE')
        """;

    private final DbSupport db;

    public CommunityConnectRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> findAllInterFlatIssues(UUID societyId) {
        return db.queryList(SQL_FIND_ALL_INTER_FLAT, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findInterFlatIssuesScoped(UUID societyId, UUID userFilter, UUID unitId) {
        return db.queryList(
            SQL_FIND_INTER_FLAT_SCOPED,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, userFilter).addValue("unid", unitId)
        );
    }

    public List<Map<String, Object>> findMyOrMediatorInterFlatIssues(UUID societyId, boolean isMediator, UUID userId, UUID unitId) {
        return db.queryList(
            SQL_FIND_MY_OR_MEDIATOR_INTER_FLAT,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue("isMed", isMediator).addValue(PARAM_UID, userId).addValue("unid", unitId)
        );
    }

    public Map<String, Object> findInterFlatIssueOrThrow(UUID issueId, UUID societyId, boolean forUpdate) {
        String sql = forUpdate ? SQL_LOCK_INTER_FLAT_BY_ID : SQL_FIND_INTER_FLAT_BY_ID;
        return db.queryOneOrThrow(sql, Map.of(ApiConstants.KEY_ID, issueId, PARAM_SID, societyId), ErrorCode.ISSUE_NOT_FOUND.name(), MSG_ISSUE_NOT_FOUND);
    }

    public Map<String, Object> insertInterFlatIssue(
            UUID id, UUID societyId, String issueNumber, UUID reporterUnitId, String reporterUnitLabel,
            UUID reporterUserId, UUID targetUnitId, String targetUnitLabel,
            String category, String title, String description, String severity) {
        db.update(
            SQL_INSERT_INTER_FLAT_ISSUE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("num", issueNumber)
                .addValue("runit", reporterUnitId)
                .addValue("runitLabel", reporterUnitLabel)
                .addValue("ruser", reporterUserId)
                .addValue("tunit", targetUnitId)
                .addValue("tunitLabel", targetUnitLabel)
                .addValue("cat", category)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("desc", description)
                .addValue("sev", severity)
        );
        return findInterFlatIssueOrThrow(id, societyId, false);
    }

    public void updateInterFlatIssueStatus(UUID issueId, UUID societyId, String status) {
        db.update(SQL_UPDATE_INTER_FLAT_STATUS, Map.of(PARAM_STATUS, status, ApiConstants.KEY_ID, issueId, PARAM_SID, societyId));
    }

    public UUID insertInterFlatTimelineEvent(
            UUID issueId, UUID societyId, String actorName, String actorRole, String eventType, String title, String note) {
        UUID eventId = UUID.randomUUID();
        db.update(
            SQL_INSERT_INTER_FLAT_TIMELINE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, eventId)
                .addValue(PARAM_IID, issueId)
                .addValue(PARAM_SID, societyId)
                .addValue("an", actorName)
                .addValue("ar", actorRole)
                .addValue("et", eventType)
                .addValue("t", title)
                .addValue("n", note)
        );
        return eventId;
    }

    public List<Map<String, Object>> findInterFlatTimeline(UUID issueId, UUID societyId) {
        return db.queryList(SQL_FIND_INTER_FLAT_TIMELINE, Map.of(PARAM_IID, issueId, PARAM_SID, societyId));
    }

    public void insertInterFlatInspection(UUID inspectionId, UUID issueId, UUID societyId) {
        db.update(SQL_INSERT_INSPECTION, Map.of(ApiConstants.KEY_ID, inspectionId, PARAM_IID, issueId, PARAM_SID, societyId));
    }

    public Map<String, Object> findInterFlatInspectionOrThrow(UUID inspectionId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_INSPECTION, Map.of(ApiConstants.KEY_ID, inspectionId, PARAM_SID, societyId), ErrorCode.INSPECTION_NOT_FOUND.name(), "Inspection not found");
    }

    public void completeInterFlatInspection(UUID inspectionId, UUID societyId, String findings) {
        int updated = db.update(
            SQL_COMPLETE_INSPECTION,
            DbSupport.params().addValue(PARAM_STATUS, ApiConstants.STATUS_COMPLETED).addValue("f", findings).addValue(ApiConstants.KEY_ID, inspectionId).addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.INSPECTION_NOT_FOUND.name(), "Inspection not found");
    }

    public Optional<Map<String, Object>> findMediationOptional(UUID id, UUID societyId) {
        return db.queryOptional(SQL_FIND_MEDIATION, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId));
    }

    public void insertMediation(UUID id, UUID issueId, UUID societyId, UUID mediatorId, String mediatorName) {
        db.update(
            SQL_INSERT_MEDIATION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_IID, issueId)
                .addValue(PARAM_SID, societyId)
                .addValue("mid", mediatorId)
                .addValue("mname", mediatorName)
                .addValue("notes", db.toJsonb(List.of()))
                .addValue(PARAM_STATUS, "IN_PROGRESS")
        );
    }

    public void assignMediator(UUID mediationId, UUID societyId, UUID mediatorId, String mediatorName) {
        db.update(
            SQL_UPDATE_MEDIATION_ASSIGN,
            DbSupport.params().addValue("mid", mediatorId).addValue("mname", mediatorName).addValue(ApiConstants.KEY_ID, mediationId).addValue(PARAM_SID, societyId)
        );
    }

    public void appendMediationNote(UUID mediationId, UUID societyId, String author, String text) {
        db.update(
            SQL_APPEND_MEDIATION_NOTE,
            Map.of("noteJson", db.toJsonb(List.of(Map.of("author", author, "note", text))), ApiConstants.KEY_ID, mediationId, PARAM_SID, societyId)
        );
    }

    public Optional<Map<String, Object>> findProposalOptional(UUID proposalId, UUID societyId) {
        return db.queryOptional(SQL_FIND_PROPOSAL, Map.of(ApiConstants.KEY_ID, proposalId, PARAM_SID, societyId));
    }

    public UUID insertProposal(UUID mediationId, UUID issueId, UUID societyId, String title, String terms) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_PROPOSAL,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue("mid", mediationId)
                .addValue(PARAM_IID, issueId)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("terms", terms)
        );
        return id;
    }

    public void decideProposal(UUID proposalId, UUID societyId, String status, String decisionNote, String closureProofUrl) {
        db.update(
            SQL_DECIDE_PROPOSAL,
            DbSupport.params()
                .addValue(PARAM_STATUS, status)
                .addValue("note", decisionNote)
                .addValue("proofUrl", closureProofUrl)
                .addValue(ApiConstants.KEY_ID, proposalId)
                .addValue(PARAM_SID, societyId)
        );
    }

    public List<Map<String, Object>> findChatChannels(UUID societyId) {
        return db.queryList(SQL_FIND_CHAT_CHANNELS, Map.of(PARAM_SID, societyId));
    }

    public void requireChatChannel(UUID channelId, UUID societyId) {
        db.queryOneOrThrow(SQL_LOCK_CHAT_CHANNEL, Map.of(ApiConstants.KEY_ID, channelId, PARAM_SID, societyId), ErrorCode.THREAD_NOT_FOUND.name(), "Chat channel not found");
    }

    public Map<String, Object> insertChatMessageAndUpdateChannel(
            UUID channelId, UUID societyId, UUID senderUserId, String senderName, String senderUnit, String body) {
        UUID msgId = UUID.randomUUID();
        db.update(
            SQL_INSERT_CHAT_MESSAGE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, msgId)
                .addValue(PARAM_CID, channelId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, senderUserId)
                .addValue("uname", senderName)
                .addValue("uunit", senderUnit)
                .addValue("body", body)
        );
        db.update(SQL_TOUCH_CHAT_CHANNEL, Map.of(PARAM_CID, channelId, PARAM_SID, societyId));
        return db.queryOneOrThrow(SQL_FIND_CHAT_MESSAGE_BY_ID, Map.of(ApiConstants.KEY_ID, msgId), ErrorCode.MESSAGE_NOT_FOUND.name(), "Chat message not found");
    }

    public List<Map<String, Object>> findChatMessages(UUID channelId, UUID societyId) {
        return db.queryList(SQL_FIND_CHAT_MESSAGES, Map.of(PARAM_CID, channelId, PARAM_SID, societyId));
    }

    public UUID insertModerationReport(UUID societyId, UUID reporterUserId, UUID messageId, String category, String description) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_MODERATION_REPORT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, reporterUserId)
                .addValue("msgId", messageId)
                .addValue("cat", category)
                .addValue("desc", description)
        );
        return id;
    }

    public List<Map<String, Object>> findCommunityListings(UUID societyId, String listingType) {
        return db.queryList(
            SQL_FIND_COMMUNITY_LISTINGS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue("ltype", listingType)
        );
    }

    public Map<String, Object> insertCommunityListing(
            UUID id, UUID societyId, String listingType, String title, String description, String category,
            BigDecimal price, String conditionLabel, UUID ownerUserId, String ownerName, String ownerUnit) {
        db.update(
            SQL_INSERT_COMMUNITY_LISTING,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("ltype", listingType)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("desc", description)
                .addValue("cat", category)
                .addValue("price", price)
                .addValue("cond", conditionLabel)
                .addValue(PARAM_UID, ownerUserId)
                .addValue("uname", ownerName)
                .addValue("uunit", ownerUnit)
        );
        return db.queryOneOrThrow(SQL_FIND_COMMUNITY_LISTING_BY_ID, Map.of(ApiConstants.KEY_ID, id), ErrorCode.LISTING_NOT_FOUND.name(), "Listing not found");
    }

    public Optional<UUID> findFirstServiceListingId(UUID societyId) {
        return findCommunityListings(societyId, ListingType.SERVICE_OFFER.name()).stream()
            .map(row -> (UUID) row.get(ApiConstants.KEY_ID))
            .findFirst();
    }

    public UUID insertCommunityRequest(UUID listingId, UUID societyId, UUID requesterId, String requesterName, String message) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_COMMUNITY_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue("lid", listingId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, requesterId)
                .addValue("rname", requesterName)
                .addValue("msg", message)
        );
        return id;
    }

    public List<Map<String, Object>> findResidentDirectory(UUID societyId) {
        return db.queryList(SQL_FIND_RESIDENT_DIRECTORY, Map.of(PARAM_SID, societyId));
    }

    public Optional<Map<String, Object>> findResidentPrivacySetting(UUID userId, UUID societyId) {
        return db.queryOptional(SQL_FIND_RESIDENT_PRIVACY, Map.of(PARAM_UID, userId, PARAM_SID, societyId));
    }

    public void upsertResidentPrivacySetting(
            UUID userId, UUID societyId, UUID unitId, boolean directoryVisible, boolean sharePhone,
            boolean shareEmail, boolean shareVehicle, boolean allowChat, boolean allowMarketplace) {
        db.update(
            SQL_UPSERT_RESIDENT_PRIVACY,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_UID, userId)
                .addValue(PARAM_SID, societyId)
                .addValue("unid", unitId)
                .addValue("dirVis", directoryVisible)
                .addValue("sharePhone", sharePhone)
                .addValue("shareEmail", shareEmail)
                .addValue("shareVeh", shareVehicle)
                .addValue("allowChat", allowChat)
                .addValue("allowMkt", allowMarketplace)
        );
    }

    public List<Map<String, Object>> findBlockedResidents(UUID societyId, UUID userId) {
        return db.queryList(SQL_FIND_BLOCKED_RESIDENTS, Map.of(PARAM_SID, societyId, PARAM_UID, userId));
    }

    public void insertBlockedResident(UUID societyId, UUID userId, UUID blockedUserId, String blockedName, String blockedUnit, String reason) {
        db.update(
            SQL_INSERT_BLOCKED_RESIDENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, userId)
                .addValue("buid", blockedUserId)
                .addValue("bname", blockedName)
                .addValue("bunit", blockedUnit)
                .addValue(ApiConstants.KEY_REASON, reason)
        );
    }

    public int deleteBlockedResident(UUID recordOrBlockedUserId, UUID societyId, UUID userId) {
        return db.update(
            SQL_DELETE_BLOCKED_RESIDENT,
            Map.of(ApiConstants.KEY_ID, recordOrBlockedUserId, PARAM_SID, societyId, PARAM_UID, userId)
        );
    }

    public List<Map<String, Object>> findConnectRequests(UUID societyId, UUID userId) {
        return db.queryList(SQL_FIND_CONNECT_REQUESTS, Map.of(PARAM_SID, societyId, PARAM_UID, userId));
    }

    public void insertConnectRequest(
            UUID id, UUID societyId, UUID senderUserId, String senderName, String senderUnitLabel,
            UUID targetUserId, String targetName, String targetUnitLabel, String subject, String message) {
        db.update(
            SQL_INSERT_CONNECT_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("suid", senderUserId)
                .addValue("sn", senderName)
                .addValue("sul", senderUnitLabel)
                .addValue("tuid", targetUserId)
                .addValue("tn", targetName)
                .addValue("tul", targetUnitLabel)
                .addValue("sub", subject)
                .addValue("msg", message)
        );
    }

    public Map<String, Object> findConnectRequestOrThrow(UUID reqId, UUID societyId, UUID userId) {
        return db.queryOneOrThrow(
            SQL_FIND_CONNECT_REQUEST_BY_ID,
            Map.of(ApiConstants.KEY_ID, reqId, PARAM_SID, societyId, PARAM_UID, userId),
            ErrorCode.CONNECT_REQUEST_NOT_FOUND.name(),
            MSG_CONNECT_NOT_FOUND
        );
    }

    public void updateConnectRequestStatus(UUID reqId, UUID societyId, UUID userId, ConnectRequestStatus status) {
        int updated = db.update(
            SQL_UPDATE_CONNECT_REQUEST_STATUS,
            Map.of(PARAM_STATUS, status.name(), ApiConstants.KEY_ID, reqId, PARAM_SID, societyId, PARAM_UID, userId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.CONNECT_REQUEST_NOT_FOUND.name(), MSG_CONNECT_NOT_FOUND);
    }

    public List<Map<String, Object>> findModerationReports(UUID societyId) {
        return db.queryList(SQL_FIND_MODERATION_REPORTS, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findFamilyMembersByUnit(UUID societyId, UUID unitId) {
        return db.queryList(SQL_FIND_FAMILY_MEMBERS, DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId));
    }

    public List<Map<String, Object>> findUnitOccupancyHistory(UUID societyId, UUID unitId, int limit) {
        return db.queryList(
            SQL_FIND_UNIT_OCCUPANCY_HISTORY,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId).addValue("lim", limit)
        );
    }

    public List<Map<String, Object>> findUnitOccupancyByType(UUID societyId, UUID unitId, String occupancyType) {
        return db.queryList(
            SQL_FIND_UNIT_OCCUPANCY_BY_TYPE,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId).addValue("otype", occupancyType)
        );
    }

    public List<Map<String, Object>> findShortStays(UUID societyId, UUID unitId) {
        return db.queryList(SQL_FIND_SHORT_STAYS, DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId));
    }

    public Map<String, Object> insertShortStay(
            UUID societyId, UUID unitId, String guestName, String guestPhone, String purpose, LocalDate checkIn, LocalDate checkOut) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_SHORT_STAY,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_UID, unitId)
                .addValue("gname", guestName)
                .addValue("gphone", guestPhone)
                .addValue("purpose", purpose)
                .addValue("cin", checkIn)
                .addValue("cout", checkOut)
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE);
    }
}
