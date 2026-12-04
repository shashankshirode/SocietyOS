package com.societyos.platform.infrastructure;

import com.societyos.platform.domain.PlatformEnums.MigrationStatus;
import com.societyos.platform.domain.PlatformEnums.OnboardingDraftStatus;
import com.societyos.platform.domain.PlatformEnums.SupportTicketStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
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
    private static final String PARAM_UID = "uid";
    private static final String PARAM_ROLE = ApiConstants.KEY_ROLE;

    private static final String SQL_DASHBOARD_KPIS = """
        SELECT
            (SELECT COUNT(*) FROM society WHERE status <> 'ARCHIVED') AS total_societies,
            (SELECT COUNT(*) FROM society WHERE status = :activeStatus) AS active_societies,
            (SELECT COUNT(*) FROM user_account WHERE status = :activeStatus) AS active_users,
            (SELECT COUNT(*) FROM platform_support_ticket WHERE status IN (:openTicketStatus, :inProgressTicketStatus, :escalatedTicketStatus)) AS open_tickets,
            (SELECT COUNT(*) FROM platform_operational_alert WHERE status = :activeStatus) AS active_alerts,
            (SELECT COUNT(*) FROM platform_onboarding_draft WHERE status NOT IN (:activatedStatus, :rejectedStatus)) AS pending_drafts
        """;

    private static final String SQL_FIND_ALL_SOCIETIES = """
        SELECT s.*,
               sub.subscription_status,
               sub.billing_cycle,
               sub.service_tier,
               sub.monthly_fee_inr,
               sub.current_period_end,
               sub.auto_renew,
               (SELECT COUNT(*) FROM unit u WHERE u.society_id = s.id) AS unit_count,
               (SELECT COUNT(*) FROM society_membership m WHERE m.society_id = s.id AND m.status = :activeStatus) AS member_count
        FROM society s
        LEFT JOIN society_subscription sub ON sub.society_id = s.id
        ORDER BY s.name
        """;

    private static final String SQL_FIND_SOCIETY_BY_ID = """
        SELECT s.*,
               sub.subscription_status,
               sub.billing_cycle,
               sub.service_tier,
               sub.monthly_fee_inr,
               sub.current_period_end,
               sub.auto_renew,
               (SELECT COUNT(*) FROM unit u WHERE u.society_id = s.id) AS unit_count,
               (SELECT COUNT(*) FROM society_membership m WHERE m.society_id = s.id AND m.status = :activeStatus) AS member_count
        FROM society s
        LEFT JOIN society_subscription sub ON sub.society_id = s.id
        WHERE s.id = :id
        """;

    private static final String SQL_UPDATE_SOCIETY_STATUS =
        "UPDATE society SET status = :st, updated_at = now() WHERE id = :id";

    private static final String SQL_UPDATE_SOCIETY_DETAILS = """
        UPDATE society
        SET name = COALESCE(:name, name),
            legal_name = COALESCE(:legalName, legal_name),
            category = COALESCE(:category, category),
            address_line1 = COALESCE(:addr1, address_line1),
            city = COALESCE(:city, city),
            state = COALESCE(:state, state),
            pincode = COALESCE(:pincode, pincode),
            total_units = COALESCE(:totalUnits, total_units),
            is_publicly_discoverable = COALESCE(:discoverable, is_publicly_discoverable),
            plan_code = COALESCE(:planCode, plan_code),
            updated_at = now()
        WHERE id = :id
        """;

    private static final String SQL_FIND_ONBOARDING_DRAFTS =
        "SELECT * FROM platform_onboarding_draft ORDER BY created_at DESC";

    private static final String SQL_INSERT_ONBOARDING_DRAFT = """
        INSERT INTO platform_onboarding_draft (
            id, society_name, society_type, city, state, address, number_of_towers_wings, approximate_unit_count,
            primary_contact_name, primary_contact_mobile, primary_contact_email, initial_admin_email,
            launch_mode, default_language, enabled_module_template, building_names_json, notes, status
        )
        VALUES (
            :id, :sname, :stype, :city, :state, :addr, :towers, :units,
            :cname, :cmob, :cemail, :aemail,
            :lmode, :lang, :tpl, :bnames, :notes, :st
        )
        """;

    private static final String SQL_FIND_ONBOARDING_DRAFT =
        "SELECT * FROM platform_onboarding_draft WHERE id = :id";

    private static final String SQL_LOCK_ONBOARDING_DRAFT =
        "SELECT * FROM platform_onboarding_draft WHERE id = :id FOR UPDATE";

    private static final String SQL_INSERT_ACTIVATED_SOCIETY = """
        INSERT INTO society (id, slug, code, name, legal_name, category, address_line1, city, state, total_units, is_publicly_discoverable, is_verified, status, plan_code)
        VALUES (:id, :slug, :code, :name, :legalName, :category, :addr1, :city, :state, :units, TRUE, TRUE, :st, :planCode)
        """;

    private static final String SQL_MARK_DRAFT_ACTIVATED =
        "UPDATE platform_onboarding_draft SET status = :st, created_society_id = :sid, updated_at = now() WHERE id = :id";

    private static final String SQL_MARK_DRAFT_REJECTED =
        "UPDATE platform_onboarding_draft SET status = :st, notes = COALESCE(:notes, notes), updated_at = now() WHERE id = :id";

    private static final String SQL_FIND_USER_PERSON_ID =
        "SELECT person_id FROM user_account WHERE id = :uid";

    private static final String SQL_FIND_MEMBERSHIP_BY_ROLE =
        "SELECT id FROM society_membership WHERE user_id = :uid AND society_id = :sid AND role = :role";

    private static final String SQL_ACTIVATE_MEMBERSHIP =
        "UPDATE society_membership SET status = :st, verified_at = COALESCE(verified_at, now()) WHERE id = :id";

    private static final String SQL_INSERT_ADMIN_MEMBERSHIP = """
        INSERT INTO society_membership (id, user_id, person_id, society_id, unit_id, role, is_household_admin, status, verified_at)
        VALUES (:id, :uid, :pid, :sid, NULL, :role, FALSE, :st, now())
        """;

    private static final String SQL_FIND_SOCIETY_ADMINS = """
        SELECT m.id AS membership_id, u.id AS user_id, COALESCE(p.full_name, u.phone_e164) AS full_name,
               u.phone_e164, u.email, m.role, m.status, m.created_at
        FROM society_membership m
        JOIN user_account u ON u.id = m.user_id
        LEFT JOIN person p ON p.id = u.person_id
        WHERE m.society_id = :sid AND m.role IN (:roles)
        ORDER BY m.created_at ASC
        """;

    private static final String SQL_UPDATE_SOCIETY_ADMIN_STATUS = """
        UPDATE society_membership
        SET status = :st
        WHERE society_id = :sid AND user_id = :uid AND role IN (:roles)
        """;

    private static final String SQL_INSERT_TOWER_NODE = """
        INSERT INTO society_node (id, society_id, node_type, name, code, sort_order)
        VALUES (:id, :sid, 'TOWER', :name, :code, :ord)
        ON CONFLICT (society_id, code) DO NOTHING
        """;

    private static final String SQL_INSERT_CHART_ACCOUNT = """
        INSERT INTO chart_of_account (id, society_id, account_code, account_name, account_type, opening_balance, current_balance)
        VALUES (:id, :sid, :acode, :aname, :atype, 0.00, 0.00)
        ON CONFLICT (society_id, account_code) DO NOTHING
        """;

    private static final String SQL_FIND_CHART_ACCOUNT_ID =
        "SELECT id FROM chart_of_account WHERE society_id = :sid AND account_code = :acode";

    private static final String SQL_INSERT_CHARGE_HEAD = """
        INSERT INTO charge_head (id, society_id, name, charge_type, calculation_method, default_amount, tax_applicable, gst_rate, sac_code, gl_income_account_id, description)
        VALUES (:id, :sid, :name, 'RECURRING', :cmethod, :amt, FALSE, 0.00, '999599', :glid, :desc)
        ON CONFLICT (society_id, name) DO NOTHING
        """;

    private static final String SQL_FIND_ALL_SUPPORT_TICKETS =
        "SELECT * FROM platform_support_ticket ORDER BY created_at DESC";

    private static final String SQL_FIND_SOCIETY_SUPPORT_TICKETS =
        "SELECT * FROM platform_support_ticket WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_INSERT_SUPPORT_TICKET = """
        INSERT INTO platform_support_ticket (
            id, ticket_number, society_id, society_name, reporter_user_id, reporter_name,
            subject, issue_type, description, steps_to_reproduce, module_area, environment_info,
            category, priority, evidences_json, comments_json
        )
        VALUES (
            :id, :num, :sid, :sname, :rby, :rname,
            :subj, :itype, :desc, :steps, :mod, :env,
            :cat, :prio, :evid, :comm
        )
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
                "activatedStatus", OnboardingDraftStatus.ACTIVATED.name(),
                "rejectedStatus", OnboardingDraftStatus.REJECTED.name()
            ),
            ErrorCode.PLATFORM_DASHBOARD_ERROR.name(),
            "Unable to load platform dashboard metrics"
        );
    }

    public List<Map<String, Object>> findAllSocieties() {
        return db.queryList(SQL_FIND_ALL_SOCIETIES, Map.of("activeStatus", ApiConstants.STATUS_ACTIVE));
    }

    public Map<String, Object> findSocietyByIdOrThrow(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_FIND_SOCIETY_BY_ID,
            Map.of(PARAM_ID, societyId, "activeStatus", ApiConstants.STATUS_ACTIVE),
            ErrorCode.SOCIETY_NOT_FOUND.name(),
            "Society not found"
        );
    }

    public Map<String, Object> updateSocietyDetails(
            UUID societyId, String name, String legalName, String category, String addressLine1,
            String city, String state, String pincode, Integer totalUnits, Boolean publiclyDiscoverable, String planCode) {
        int updated = db.update(
            SQL_UPDATE_SOCIETY_DETAILS,
            DbSupport.params()
                .addValue(PARAM_ID, societyId)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("legalName", legalName)
                .addValue(ApiConstants.KEY_CATEGORY, category)
                .addValue("addr1", addressLine1)
                .addValue("city", city)
                .addValue("state", state)
                .addValue("pincode", pincode)
                .addValue("totalUnits", totalUnits)
                .addValue("discoverable", publiclyDiscoverable)
                .addValue("planCode", planCode)
        );
        DbSupport.requireUpdated(updated, ErrorCode.SOCIETY_NOT_FOUND.name(), "Society not found");
        return findSocietyByIdOrThrow(societyId);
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
            String enabledModuleTemplate, List<String> buildingNames, String notes, OnboardingDraftStatus status) {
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
                .addValue("bnames", db.toJsonb(buildingNames != null ? buildingNames : List.of()))
                .addValue(ApiConstants.KEY_NOTES, notes)
                .addValue(PARAM_STATUS, status.name())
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

    public void insertActivatedSociety(
            UUID societyId, String slug, String name, String category, String addressLine1,
            Object city, Object state, Object totalUnits, String planCode) {
        db.update(
            SQL_INSERT_ACTIVATED_SOCIETY,
            DbSupport.params()
                .addValue(PARAM_ID, societyId)
                .addValue("slug", slug)
                .addValue("code", slug)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("legalName", name)
                .addValue(ApiConstants.KEY_CATEGORY, category)
                .addValue("addr1", addressLine1)
                .addValue("city", city)
                .addValue("state", state)
                .addValue("units", totalUnits)
                .addValue(PARAM_STATUS, ApiConstants.STATUS_ACTIVE)
                .addValue("planCode", planCode)
        );
    }

    public void markDraftActivated(UUID draftId, UUID societyId) {
        db.update(
            SQL_MARK_DRAFT_ACTIVATED,
            Map.of(PARAM_STATUS, OnboardingDraftStatus.ACTIVATED.name(), PARAM_SID, societyId, PARAM_ID, draftId)
        );
    }

    public void markDraftRejected(UUID draftId, String reason) {
        db.update(
            SQL_MARK_DRAFT_REJECTED,
            DbSupport.params()
                .addValue(PARAM_STATUS, OnboardingDraftStatus.REJECTED.name())
                .addValue(ApiConstants.KEY_NOTES, reason)
                .addValue(PARAM_ID, draftId)
        );
    }

    public UUID upsertSocietyAdminMembership(UUID userId, UUID societyId, String role) {
        var existing = db.queryList(
            SQL_FIND_MEMBERSHIP_BY_ROLE,
            Map.of(PARAM_UID, userId, PARAM_SID, societyId, PARAM_ROLE, role),
            UUID.class
        );
        if (!existing.isEmpty()) {
            UUID membershipId = existing.getFirst();
            db.update(SQL_ACTIVATE_MEMBERSHIP, Map.of(PARAM_STATUS, ApiConstants.STATUS_ACTIVE, PARAM_ID, membershipId));
            return membershipId;
        }
        UUID personId = db.queryObject(SQL_FIND_USER_PERSON_ID, Map.of(PARAM_UID, userId), UUID.class);
        UUID membershipId = UUID.randomUUID();
        db.update(
            SQL_INSERT_ADMIN_MEMBERSHIP,
            DbSupport.params()
                .addValue(PARAM_ID, membershipId)
                .addValue(PARAM_UID, userId)
                .addValue("pid", personId)
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_ROLE, role)
                .addValue(PARAM_STATUS, ApiConstants.STATUS_ACTIVE)
        );
        return membershipId;
    }

    public List<Map<String, Object>> findSocietyAdmins(UUID societyId, List<String> roles) {
        return db.queryList(SQL_FIND_SOCIETY_ADMINS, Map.of(PARAM_SID, societyId, "roles", roles));
    }

    public int updateSocietyAdminStatus(UUID societyId, UUID userId, List<String> roles, String status) {
        return db.update(
            SQL_UPDATE_SOCIETY_ADMIN_STATUS,
            Map.of(PARAM_SID, societyId, PARAM_UID, userId, "roles", roles, PARAM_STATUS, status)
        );
    }

    public int seedDefaultTowers(UUID societyId, int rawTowersCount, List<String> customBuildingNames) {
        if (customBuildingNames != null && !customBuildingNames.isEmpty()) {
            int limit = Math.min(customBuildingNames.size(), 25);
            for (int i = 0; i < limit; i++) {
                String cleanName = customBuildingNames.get(i).trim();
                String codePrefix = cleanName.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]+", "");
                String shortPrefix = codePrefix.substring(0, Math.min(4, codePrefix.length()));
                String code = (shortPrefix.isEmpty() ? "BLD" : shortPrefix) + "-" + String.format("%02d", i + 1);
                db.update(
                    SQL_INSERT_TOWER_NODE,
                    Map.of(
                        PARAM_ID, UUID.randomUUID(),
                        PARAM_SID, societyId,
                        ApiConstants.KEY_NAME, cleanName,
                        "code", code,
                        "ord", i + 1
                    )
                );
            }
            return limit;
        }
        int count = Math.clamp(rawTowersCount, 1, 20);
        for (int i = 0; i < count; i++) {
            char suffix = (char) ('A' + i);
            db.update(
                SQL_INSERT_TOWER_NODE,
                Map.of(
                    PARAM_ID, UUID.randomUUID(),
                    PARAM_SID, societyId,
                    ApiConstants.KEY_NAME, "Tower " + suffix,
                    "code", "TWR-" + suffix,
                    "ord", i + 1
                )
            );
        }
        return count;
    }

    public int seedDefaultChartAndChargeHeads(UUID societyId) {
        List<List<String>> accounts = List.of(
            List.of("1010", "Cash & Imprest on Hand", "ASSET"),
            List.of("1020", "Society Current Bank Account", "ASSET"),
            List.of("1100", "Member Maintenance Receivable", "ASSET"),
            List.of("2010", "Security Deposits Payable", "LIABILITY"),
            List.of("2100", "GST Output & TDS Payable", "LIABILITY"),
            List.of("3000", "Society Sinking & General Reserve", "EQUITY"),
            List.of("4010", "Monthly Maintenance Income", "INCOME"),
            List.of("4020", "Facility & Amenity Revenue", "INCOME"),
            List.of("5010", "Facility, Security & AMC Expenses", "EXPENSE")
        );
        for (var acct : accounts) {
            db.update(
                SQL_INSERT_CHART_ACCOUNT,
                Map.of(
                    PARAM_ID, UUID.randomUUID(),
                    PARAM_SID, societyId,
                    "acode", acct.get(0),
                    "aname", acct.get(1),
                    "atype", acct.get(2)
                )
            );
        }
        UUID incomeGlId = findChartAccountId(societyId, "4010");
        UUID reserveGlId = findChartAccountId(societyId, "3000");
        if (incomeGlId != null) {
            db.update(
                SQL_INSERT_CHARGE_HEAD,
                DbSupport.params()
                    .addValue(PARAM_ID, UUID.randomUUID())
                    .addValue(PARAM_SID, societyId)
                    .addValue(ApiConstants.KEY_NAME, "General Maintenance")
                    .addValue("cmethod", "PER_SQ_FT")
                    .addValue("amt", java.math.BigDecimal.valueOf(3500))
                    .addValue("glid", incomeGlId)
                    .addValue("desc", "Base monthly society maintenance")
            );
        }
        if (reserveGlId != null) {
            db.update(
                SQL_INSERT_CHARGE_HEAD,
                DbSupport.params()
                    .addValue(PARAM_ID, UUID.randomUUID())
                    .addValue(PARAM_SID, societyId)
                    .addValue(ApiConstants.KEY_NAME, "Sinking Fund")
                    .addValue("cmethod", "FLAT_PER_UNIT")
                    .addValue("amt", java.math.BigDecimal.valueOf(800))
                    .addValue("glid", reserveGlId)
                    .addValue("desc", "Statutory building sinking reserve")
            );
        }
        return accounts.size();
    }

    private UUID findChartAccountId(UUID societyId, String accountCode) {
        var rows = db.queryList(SQL_FIND_CHART_ACCOUNT_ID, Map.of(PARAM_SID, societyId, "acode", accountCode), UUID.class);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public List<Map<String, Object>> findAllSupportTickets() {
        return db.queryList(SQL_FIND_ALL_SUPPORT_TICKETS, Map.of()).stream().map(this::enrichTicketRow).toList();
    }

    public List<Map<String, Object>> findSocietySupportTickets(UUID societyId) {
        return db.queryList(SQL_FIND_SOCIETY_SUPPORT_TICKETS, Map.of(PARAM_SID, societyId))
            .stream().map(this::enrichTicketRow).toList();
    }

    public Map<String, Object> insertSupportTicket(
            UUID id, String ticketNumber, UUID societyId, String societyName, UUID reporterUserId,
            String reporterName, String subject, String issueType, String description, String stepsToReproduce,
            String moduleArea, String environmentInfo, String category, String priority,
            List<Map<String, Object>> evidences, List<Map<String, Object>> comments) {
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
                .addValue("itype", issueType)
                .addValue("desc", description)
                .addValue("steps", stepsToReproduce)
                .addValue("mod", moduleArea)
                .addValue("env", environmentInfo)
                .addValue("cat", category)
                .addValue("prio", priority)
                .addValue("evid", db.toJsonb(evidences != null ? evidences : List.of()))
                .addValue("comm", db.toJsonb(comments != null ? comments : List.of()))
        );
        return findSupportTicketOrThrow(id, false);
    }

    public Map<String, Object> findSupportTicketOrThrow(UUID id, boolean forUpdate) {
        Map<String, Object> row = db.queryOneOrThrow(
            forUpdate ? SQL_LOCK_SUPPORT_TICKET : SQL_FIND_SUPPORT_TICKET,
            Map.of(PARAM_ID, id),
            ErrorCode.SUPPORT_TICKET_NOT_FOUND.name(),
            "Support ticket not found"
        );
        return enrichTicketRow(row);
    }

    public Map<String, Object> updateTicketComments(UUID id, List<Map<String, Object>> comments) {
        db.update(
            "UPDATE platform_support_ticket SET comments_json = :comm, updated_at = now() WHERE id = :id",
            DbSupport.params().addValue("comm", db.toJsonb(comments)).addValue(PARAM_ID, id)
        );
        return findSupportTicketOrThrow(id, false);
    }

    public Map<String, Object> updateTicketEvidences(UUID id, List<Map<String, Object>> evidences) {
        db.update(
            "UPDATE platform_support_ticket SET evidences_json = :evid, updated_at = now() WHERE id = :id",
            DbSupport.params().addValue("evid", db.toJsonb(evidences)).addValue(PARAM_ID, id)
        );
        return findSupportTicketOrThrow(id, false);
    }

    public List<Map<String, Object>> parseMapList(Object jsonbVal) {
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (Object item : db.parseJsonList(jsonbVal)) {
            if (item instanceof Map<?, ?> m) {
                Map<String, Object> clean = new java.util.LinkedHashMap<>();
                for (var e : m.entrySet()) {
                    if (e.getKey() != null) {
                        clean.put(e.getKey().toString(), e.getValue());
                    }
                }
                out.add(clean);
            }
        }
        return out;
    }

    private Map<String, Object> enrichTicketRow(Map<String, Object> row) {
        Map<String, Object> out = new java.util.LinkedHashMap<>(row);
        out.put("evidences", parseMapList(row.get("evidences_json")));
        out.put("comments", parseMapList(row.get("comments_json")));
        return out;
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

    public Map<String, Object> ensureSocietySubscription(UUID societyId, String normalizedPlan, int maxUnitsQuota, BigDecimal feeInr) {
        db.update(
            """
            INSERT INTO society_subscription (
                id, society_id, plan_code, subscription_status, billing_cycle, service_tier,
                monthly_fee_inr, max_units_quota, auto_renew
            )
            VALUES (:id, :sid, :plan, 'ACTIVE', 'ANNUAL', 'STANDARD', :fee, :quota, TRUE)
            ON CONFLICT (society_id) DO NOTHING
            """,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("plan", normalizedPlan)
                .addValue("fee", feeInr)
                .addValue("quota", Math.max(50, maxUnitsQuota))
        );
        return findSocietySubscriptionOrThrow(societyId);
    }

    public Map<String, Object> findSocietySubscriptionOrNull(UUID societyId) {
        var rows = db.queryList("SELECT * FROM society_subscription WHERE society_id = :sid", Map.of(PARAM_SID, societyId));
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public Map<String, Object> findSocietySubscriptionOrThrow(UUID societyId) {
        return db.queryOneOrThrow(
            "SELECT * FROM society_subscription WHERE society_id = :sid",
            Map.of(PARAM_SID, societyId),
            ErrorCode.NOT_FOUND.name(),
            "Society subscription record not found"
        );
    }

    public List<String> parseStringList(Object jsonbVal) {
        return db.parseJsonList(jsonbVal).stream()
            .map(Object::toString)
            .filter(s -> !s.isBlank())
            .distinct()
            .toList();
    }

    public Map<String, Object> enrichSubscriptionRow(Map<String, Object> row) {
        Map<String, Object> out = new java.util.LinkedHashMap<>(row);
        out.put("cancelledModules", parseStringList(row.get("cancelled_modules_json")));
        out.put("suspendedModules", parseStringList(row.get("suspended_modules_json")));
        return out;
    }

    public List<Map<String, Object>> findSubscriptionEvents(UUID societyId) {
        return db.queryList(
            "SELECT * FROM society_subscription_event WHERE society_id = :sid ORDER BY created_at DESC LIMIT 30",
            Map.of(PARAM_SID, societyId)
        ).stream().map(row -> {
            Map<String, Object> out = new java.util.LinkedHashMap<>(row);
            out.put("affectedModules", parseStringList(row.get("affected_modules_json")));
            return out;
        }).toList();
    }

    public Map<String, Object> updateSocietySubscription(
            UUID societyId,
            String planCode,
            String status,
            String billingCycle,
            String serviceTier,
            BigDecimal monthlyFeeInr,
            int maxUnitsQuota,
            boolean autoRenew,
            LocalDate periodEnd,
            String scheduledCancelMode,
            LocalDate scheduledCancelAt,
            List<String> cancelledModules,
            List<String> suspendedModules,
            String cancellationReason,
            String cancelledBy,
            Instant cancelledAt,
            String notes) {
        int updated = db.update(
            """
            UPDATE society_subscription
            SET plan_code = :plan,
                subscription_status = :st,
                billing_cycle = :cycle,
                service_tier = :tier,
                monthly_fee_inr = :fee,
                max_units_quota = :quota,
                auto_renew = :renew,
                current_period_end = :pend,
                scheduled_cancel_mode = :scmode,
                scheduled_cancel_at = :scat,
                cancelled_modules_json = :cmods,
                suspended_modules_json = :smods,
                cancellation_reason = :creason,
                cancelled_by = :cby,
                cancelled_at = :cat,
                notes = :notes,
                updated_at = now()
            WHERE society_id = :sid
            """,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue("plan", planCode)
                .addValue(PARAM_STATUS, status)
                .addValue("cycle", billingCycle)
                .addValue("tier", serviceTier)
                .addValue("fee", monthlyFeeInr)
                .addValue("quota", maxUnitsQuota)
                .addValue("renew", autoRenew)
                .addValue("pend", Date.valueOf(periodEnd))
                .addValue("scmode", scheduledCancelMode)
                .addValue("scat", scheduledCancelAt != null ? Date.valueOf(scheduledCancelAt) : null)
                .addValue("cmods", db.toJsonb(cancelledModules))
                .addValue("smods", db.toJsonb(suspendedModules))
                .addValue("creason", cancellationReason)
                .addValue("cby", cancelledBy)
                .addValue("cat", cancelledAt != null ? Timestamp.from(cancelledAt) : null)
                .addValue("notes", notes)
        );
        DbSupport.requireUpdated(updated, ErrorCode.NOT_FOUND.name(), "Society subscription record not found");
        return findSocietySubscriptionOrThrow(societyId);
    }

    public void insertSubscriptionEvent(
            UUID societyId,
            UUID subscriptionId,
            String eventType,
            String prevStatus,
            String newStatus,
            String prevPlan,
            String newPlan,
            List<String> affectedModules,
            String effectiveMode,
            String reason,
            String actorName) {
        db.update(
            """
            INSERT INTO society_subscription_event (
                id, society_id, subscription_id, event_type, previous_status, new_status,
                previous_plan, new_plan, affected_modules_json, effective_mode, reason, actor_name
            )
            VALUES (:id, :sid, :subid, :etype, :pst, :nst, :pplan, :nplan, :mods, :emode, :reason, :actor)
            """,
            DbSupport.params()
                .addValue(PARAM_ID, UUID.randomUUID())
                .addValue(PARAM_SID, societyId)
                .addValue("subid", subscriptionId)
                .addValue("etype", eventType)
                .addValue("pst", prevStatus)
                .addValue("nst", newStatus)
                .addValue("pplan", prevPlan)
                .addValue("nplan", newPlan)
                .addValue("mods", db.toJsonb(affectedModules))
                .addValue("emode", effectiveMode)
                .addValue(ApiConstants.KEY_REASON, reason)
                .addValue("actor", actorName)
        );
    }
}
