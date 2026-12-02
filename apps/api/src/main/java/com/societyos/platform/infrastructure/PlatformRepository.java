package com.societyos.platform.infrastructure;

import com.societyos.platform.domain.PlatformEnums.MigrationStatus;
import com.societyos.platform.domain.PlatformEnums.OnboardingDraftStatus;
import com.societyos.platform.domain.PlatformEnums.SupportTicketStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC repository for Platform SuperAdmin operations, onboarding drafts, support cases,
 * DR backups, exports, search, and CSV migration batches.
 */
@Repository
public class PlatformRepository {

    private static final String PARAM_ID = ApiConstants.KEY_ID;
    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_STATUS = "st";

    private static final String SQL_DASHBOARD_KPIS = """
        SELECT
            (SELECT COUNT(*) FROM society) AS total_societies,
            (SELECT COUNT(*) FROM society WHERE status = :activeStatus) AS active_societies,
            (SELECT COUNT(*) FROM user_account WHERE status = :activeStatus) AS active_users,
            (SELECT COUNT(*) FROM platform_support_ticket WHERE status IN (:openTicketStatus, :inProgressTicketStatus, :escalatedTicketStatus)) AS open_tickets,
            (SELECT COUNT(*) FROM platform_operational_alert WHERE status = :activeStatus) AS active_alerts,
            (SELECT COUNT(*) FROM platform_onboarding_draft WHERE status != :activatedStatus) AS pending_drafts
        """;

    private static final String SQL_FIND_ALL_SOCIETIES =
        "SELECT * FROM society ORDER BY name";

    private static final String SQL_UPDATE_SOCIETY_STATUS =
        "UPDATE society SET status = :st, updated_at = now() WHERE id = :id";

    private static final String SQL_FIND_ONBOARDING_DRAFTS =
        "SELECT * FROM platform_onboarding_draft ORDER BY created_at DESC";

    private static final String SQL_INSERT_ONBOARDING_DRAFT = """
        INSERT INTO platform_onboarding_draft (
            id, society_name, society_type, city, state, address, number_of_towers_wings, approximate_unit_count,
            primary_contact_name, primary_contact_mobile, primary_contact_email, initial_admin_email,
            launch_mode, default_language, enabled_module_template, notes, status
        )
        VALUES (
            :id, :sname, :stype, :city, :state, :addr, :towers, :units,
            :cname, :cmob, :cemail, :aemail,
            :lmode, :lang, :tpl, :notes, :st
        )
        """;

    private static final String SQL_FIND_ONBOARDING_DRAFT =
        "SELECT * FROM platform_onboarding_draft WHERE id = :id";

    private static final String SQL_LOCK_ONBOARDING_DRAFT =
        "SELECT * FROM platform_onboarding_draft WHERE id = :id FOR UPDATE";

    private static final String SQL_INSERT_ACTIVATED_SOCIETY = """
        INSERT INTO society (id, slug, code, name, city, state, total_units, is_publicly_discoverable, is_verified, status)
        VALUES (:id, :slug, :code, :name, :city, :state, :units, TRUE, TRUE, :st)
        """;

    private static final String SQL_MARK_DRAFT_ACTIVATED =
        "UPDATE platform_onboarding_draft SET status = :st, created_society_id = :sid, updated_at = now() WHERE id = :id";

    private static final String SQL_FIND_ALL_SUPPORT_TICKETS =
        "SELECT * FROM platform_support_ticket ORDER BY created_at DESC";

    private static final String SQL_FIND_SOCIETY_SUPPORT_TICKETS =
        "SELECT * FROM platform_support_ticket WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_INSERT_SUPPORT_TICKET = """
        INSERT INTO platform_support_ticket (id, ticket_number, society_id, society_name, reporter_user_id, reporter_name, subject, category, priority)
        VALUES (:id, :num, :sid, :sname, :rby, :rname, :subj, :cat, :prio)
        """;

    private static final String SQL_FIND_SUPPORT_TICKET =
        "SELECT * FROM platform_support_ticket WHERE id = :id";

    private static final String SQL_LOCK_SUPPORT_TICKET =
        "SELECT * FROM platform_support_ticket WHERE id = :id FOR UPDATE";

    private static final String SQL_ESCALATE_SUPPORT_TICKET = """
        UPDATE platform_support_ticket
        SET status = :st, escalation_level = escalation_level + 1, escalation_reason = :reason,
            assigned_to = COALESCE(:ass, assigned_to), updated_at = now()
        WHERE id = :id
        """;

    private static final String SQL_RESOLVE_SUPPORT_TICKET =
        "UPDATE platform_support_ticket SET status = :st, resolution_summary = :res, updated_at = now() WHERE id = :id";

    private static final String SQL_FIND_PLATFORM_ALERTS =
        "SELECT * FROM platform_operational_alert ORDER BY created_at DESC";

    private static final String SQL_FIND_BACKUPS =
        "SELECT * FROM platform_dr_backup ORDER BY created_at DESC";

    private static final String SQL_INSERT_VERIFIED_BACKUP = """
        INSERT INTO platform_dr_backup (id, backup_label, checksum_sha256, verification_status, restore_tested_at, created_by)
        VALUES (:id, :lbl, :chk, 'VERIFIED', now(), :by)
        """;

    private static final String SQL_FIND_BACKUP_BY_ID =
        "SELECT * FROM platform_dr_backup WHERE id = :id";

    private static final String SQL_FIND_DATA_EXPORTS =
        "SELECT * FROM platform_data_export ORDER BY created_at DESC";

    private static final String SQL_INSERT_DATA_EXPORT = """
        INSERT INTO platform_data_export (id, society_id, export_type, date_range_start, date_range_end, reason, requested_by, completed_at)
        VALUES (:id, :sid, :etype, :ds, :de, :reason, :by, now())
        """;

    private static final String SQL_FIND_DATA_EXPORT_BY_ID =
        "SELECT * FROM platform_data_export WHERE id = :id";

    private static final String SQL_SEARCH_NOTICES =
        "SELECT id, title, category FROM notice WHERE society_id = :sid AND lower(title || ' ' || content) LIKE :q LIMIT 10";

    private static final String SQL_SEARCH_RULES =
        "SELECT id, title, doc_type FROM society_bylaw_rule WHERE society_id = :sid AND lower(title || ' ' || content) LIKE :q LIMIT 10";

    private static final String SQL_SEARCH_COMPLAINTS = """
        SELECT id, ticket_number, title, status FROM complaint
        WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)
          AND lower(title || ' ' || ticket_number) LIKE :q
        LIMIT 10
        """;

    private static final String SQL_INSERT_MIGRATION_BATCH = """
        INSERT INTO migration_batch (id, society_id, entity_type, file_name, status, total_rows, valid_rows, error_rows, preview_json, created_by)
        VALUES (:id, :sid, :etype, :fname, :st, :tot, :tot, 0, :prev, :by)
        """;

    private static final String SQL_FIND_MIGRATION_BATCH_BY_ID =
        "SELECT * FROM migration_batch WHERE id = :id";

    private static final String SQL_ROLLBACK_MIGRATION_BATCH =
        "UPDATE migration_batch SET status = :st, rolled_back_at = now() WHERE id = :id AND society_id = :sid";

    private final DbSupport db;

    public PlatformRepository(DbSupport db) {
        this.db = db;
    }

    public UUID resolveSocietyId(String rawSocietyId) {
        return db.resolveSocietyId(rawSocietyId);
    }

    public Map<String, Object> computeDashboardKpis() {
        return db.queryOneOrThrow(
            SQL_DASHBOARD_KPIS,
            Map.of(
                "activeStatus", ApiConstants.STATUS_ACTIVE,
                "openTicketStatus", SupportTicketStatus.OPEN.name(),
                "inProgressTicketStatus", SupportTicketStatus.IN_PROGRESS.name(),
                "escalatedTicketStatus", SupportTicketStatus.ESCALATED.name(),
                "activatedStatus", OnboardingDraftStatus.ACTIVATED.name()
            ),
            ErrorCode.PLATFORM_DASHBOARD_ERROR.name(),
            "Unable to load platform dashboard metrics"
        );
    }

    public List<Map<String, Object>> findAllSocieties() {
        return db.queryList(SQL_FIND_ALL_SOCIETIES, Map.of());
    }

    public void updateSocietyStatus(UUID societyId, String status) {
        db.update(SQL_UPDATE_SOCIETY_STATUS, Map.of(PARAM_STATUS, status, PARAM_ID, societyId));
    }

    public List<Map<String, Object>> findOnboardingDrafts() {
        return db.queryList(SQL_FIND_ONBOARDING_DRAFTS, Map.of());
    }

    public Map<String, Object> insertOnboardingDraft(
            UUID id, String societyName, String societyType, String city, String state, String address,
            int towersCount, int approximateUnitCount, String primaryContactName, String primaryContactMobile,
            String primaryContactEmail, String initialAdminEmail, String launchMode, String defaultLanguage,
            String enabledModuleTemplate, String notes) {
        db.update(
            SQL_INSERT_ONBOARDING_DRAFT,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue("sname", societyName)
                .addValue("stype", societyType)
                .addValue("city", city)
                .addValue("state", state)
                .addValue("addr", address)
                .addValue("towers", towersCount)
                .addValue("units", approximateUnitCount)
                .addValue("cname", primaryContactName)
                .addValue("cmob", primaryContactMobile)
                .addValue("cemail", primaryContactEmail)
                .addValue("aemail", initialAdminEmail)
                .addValue("lmode", launchMode)
                .addValue("lang", defaultLanguage)
                .addValue("tpl", enabledModuleTemplate)
                .addValue(ApiConstants.KEY_NOTES, notes)
                .addValue(PARAM_STATUS, OnboardingDraftStatus.READY_TO_ACTIVATE.name())
        );
        return findOnboardingDraftOrThrow(id, false);
    }

    public Map<String, Object> findOnboardingDraftOrThrow(UUID id, boolean forUpdate) {
        return db.queryOneOrThrow(
            forUpdate ? SQL_LOCK_ONBOARDING_DRAFT : SQL_FIND_ONBOARDING_DRAFT,
            Map.of(PARAM_ID, id),
            ErrorCode.ONBOARDING_DRAFT_NOT_FOUND.name(),
            "Onboarding draft not found"
        );
    }

    public void insertActivatedSociety(UUID societyId, String slug, String name, Object city, Object state, Object totalUnits) {
        db.update(
            SQL_INSERT_ACTIVATED_SOCIETY,
            DbSupport.params()
                .addValue(PARAM_ID, societyId)
                .addValue("slug", slug)
                .addValue("code", slug)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("city", city)
                .addValue("state", state)
                .addValue("units", totalUnits)
                .addValue(PARAM_STATUS, ApiConstants.STATUS_ACTIVE)
        );
    }

    public void markDraftActivated(UUID draftId, UUID societyId) {
        db.update(
            SQL_MARK_DRAFT_ACTIVATED,
            Map.of(PARAM_STATUS, OnboardingDraftStatus.ACTIVATED.name(), PARAM_SID, societyId, PARAM_ID, draftId)
        );
    }

    public List<Map<String, Object>> findAllSupportTickets() {
        return db.queryList(SQL_FIND_ALL_SUPPORT_TICKETS, Map.of());
    }

    public List<Map<String, Object>> findSocietySupportTickets(UUID societyId) {
        return db.queryList(SQL_FIND_SOCIETY_SUPPORT_TICKETS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> insertSupportTicket(
            UUID id, String ticketNumber, UUID societyId, String societyName, UUID reporterUserId,
            String reporterName, String subject, String category, String priority) {
        db.update(
            SQL_INSERT_SUPPORT_TICKET,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue("num", ticketNumber)
                .addValue(PARAM_SID, societyId)
                .addValue("sname", societyName)
                .addValue("rby", reporterUserId)
                .addValue("rname", reporterName)
                .addValue("subj", subject)
                .addValue("cat", category)
                .addValue("prio", priority)
        );
        return findSupportTicketOrThrow(id, false);
    }

    public Map<String, Object> findSupportTicketOrThrow(UUID id, boolean forUpdate) {
        return db.queryOneOrThrow(
            forUpdate ? SQL_LOCK_SUPPORT_TICKET : SQL_FIND_SUPPORT_TICKET,
            Map.of(PARAM_ID, id),
            ErrorCode.SUPPORT_TICKET_NOT_FOUND.name(),
            "Support ticket not found"
        );
    }

    public Map<String, Object> escalateSupportTicket(UUID id, String reason, String assignedTo) {
        db.update(
            SQL_ESCALATE_SUPPORT_TICKET,
            DbSupport.params()
                .addValue(PARAM_STATUS, SupportTicketStatus.ESCALATED.name())
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue("ass", assignedTo)
                .addValue(PARAM_ID, id)
        );
        return findSupportTicketOrThrow(id, false);
    }

    public Map<String, Object> resolveSupportTicket(UUID id, String resolutionSummary) {
        db.update(
            SQL_RESOLVE_SUPPORT_TICKET,
            DbSupport.params()
                .addValue(PARAM_STATUS, SupportTicketStatus.RESOLVED.name())
                .addValue("res", resolutionSummary)
                .addValue(PARAM_ID, id)
        );
        return findSupportTicketOrThrow(id, false);
    }

    public List<Map<String, Object>> findPlatformAlerts() {
        return db.queryList(SQL_FIND_PLATFORM_ALERTS, Map.of());
    }

    public List<Map<String, Object>> findBackups() {
        return db.queryList(SQL_FIND_BACKUPS, Map.of());
    }

    public Map<String, Object> insertAndVerifyBackup(UUID id, String label, String checksum, String createdBy) {
        db.update(
            SQL_INSERT_VERIFIED_BACKUP,
            DbSupport.params().addValue(PARAM_ID, id).addValue("lbl", label).addValue("chk", checksum).addValue("by", createdBy)
        );
        return db.queryOneOrThrow(SQL_FIND_BACKUP_BY_ID, Map.of(PARAM_ID, id), ErrorCode.BACKUP_NOT_FOUND.name(), "Backup record not found");
    }

    public List<Map<String, Object>> findDataExports() {
        return db.queryList(SQL_FIND_DATA_EXPORTS, Map.of());
    }

    public Map<String, Object> insertDataExport(
            UUID id, UUID societyId, String exportType, LocalDate start, LocalDate end, String reason, String requestedBy) {
        db.update(
            SQL_INSERT_DATA_EXPORT,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("etype", exportType)
                .addValue("ds", Date.valueOf(start))
                .addValue("de", Date.valueOf(end))
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue("by", requestedBy)
        );
        return db.queryOneOrThrow(SQL_FIND_DATA_EXPORT_BY_ID, Map.of(PARAM_ID, id), ErrorCode.EXPORT_NOT_FOUND.name(), "Data export not found");
    }

    public List<Map<String, Object>> searchNotices(UUID societyId, String pattern) {
        return db.queryList(SQL_SEARCH_NOTICES, Map.of(PARAM_SID, societyId, "q", pattern));
    }

    public List<Map<String, Object>> searchRules(UUID societyId, String pattern) {
        return db.queryList(SQL_SEARCH_RULES, Map.of(PARAM_SID, societyId, "q", pattern));
    }

    public List<Map<String, Object>> searchComplaints(UUID societyId, UUID unitFilter, String pattern) {
        return db.queryList(
            SQL_SEARCH_COMPLAINTS,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue("uid", unitFilter).addValue("q", pattern)
        );
    }

    public Map<String, Object> insertMigrationBatch(
            UUID id, UUID societyId, String entityType, String fileName, List<?> rows, String createdBy) {
        db.update(
            SQL_INSERT_MIGRATION_BATCH,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("etype", entityType)
                .addValue("fname", fileName)
                .addValue(PARAM_STATUS, MigrationStatus.COMMITTED.name())
                .addValue("tot", rows.size())
                .addValue("prev", db.toJsonb(rows))
                .addValue("by", createdBy)
        );
        return db.queryOneOrThrow(SQL_FIND_MIGRATION_BATCH_BY_ID, Map.of(PARAM_ID, id), ErrorCode.MIGRATION_NOT_FOUND.name(), "Migration batch not found");
    }

    public void rollbackMigrationBatch(UUID batchId, UUID societyId) {
        int updated = db.update(
            SQL_ROLLBACK_MIGRATION_BATCH,
            Map.of(PARAM_STATUS, MigrationStatus.ROLLED_BACK.name(), PARAM_ID, batchId, PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.MIGRATION_NOT_FOUND.name(), "Migration batch not found");
    }
}
