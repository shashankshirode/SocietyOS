package com.societyos.accounting.infrastructure;

import com.societyos.accounting.domain.AccountingEnums.BillStatus;
import com.societyos.accounting.domain.AccountingEnums.OpeningBalanceBatchStatus;
import com.societyos.communications.domain.CommunicationEnums.ComplaintStatus;
import com.societyos.hardware.domain.HardwareEnums.ConnectionStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence and read-model repository for Treasurer KPIs, Defaulters, Opening Balance imports,
 * and Society Health Score metrics.
 */
@Repository
public class TreasuryReportRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_DRAFT_STATUS = "draftStatus";

    private static final String SQL_TREASURER_KPIS = """
        SELECT
            (SELECT COALESCE(SUM(total_amount), 0) FROM bill WHERE society_id = :sid AND status != :draftStatus) AS billed,
            (SELECT COALESCE(SUM(paid_amount), 0) FROM bill WHERE society_id = :sid AND status != :draftStatus) AS collected,
            (SELECT COALESCE(SUM(balance_amount), 0) FROM bill WHERE society_id = :sid AND status IN (:dueStatuses)) AS outstanding,
            (SELECT COUNT(DISTINCT unit_id) FROM bill WHERE society_id = :sid AND balance_amount > 0 AND status != :draftStatus) AS defaulters,
            (SELECT COUNT(*) FROM payment_transaction WHERE society_id = :sid AND status = 'PENDING_APPROVAL') AS pending_manual,
            (SELECT COUNT(*) FROM bank_transaction WHERE society_id = :sid AND match_status = 'UNMATCHED') AS recon_pending
        """;

    private static final String SQL_HEALTH_SCORE_KPIS = """
        SELECT
            (SELECT COUNT(*) FROM unit WHERE society_id = :sid) AS total_units,
            (SELECT COUNT(DISTINCT unit_id) FROM bill WHERE society_id = :sid AND balance_amount > 0 AND status != :draftStatus) AS defaulter_units,
            (SELECT COUNT(*) FROM complaint WHERE society_id = :sid AND status IN (:openComplaintStatuses)) AS open_complaints,
            (SELECT COUNT(*) FROM compliance_task WHERE society_id = :sid AND status != :completedStatus) AS pending_compliance,
            (SELECT COUNT(*) FROM hardware_device WHERE society_id = :sid AND enabled = TRUE AND connection_status != :connectedStatus) AS offline_devices
        """;

    private static final String SQL_LIST_DEFAULTERS = """
        SELECT b.unit_id, b.unit_number, b.wing, MAX(b.owner_name) AS resident_display_name,
               SUM(b.balance_amount) AS outstanding_amount, MIN(b.period_label) AS oldest_due_month
        FROM bill b
        WHERE b.society_id = :sid AND b.balance_amount > 0 AND b.status != :draftStatus
        GROUP BY b.unit_id, b.unit_number, b.wing
        ORDER BY outstanding_amount DESC
        """;

    private static final String SQL_LIST_OPENING_BALANCES =
        "SELECT * FROM opening_balance_batch WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_INSERT_OPENING_BALANCE = """
        INSERT INTO opening_balance_batch (id, society_id, as_of_date, status, records_count, total_debits, total_credits, entries_json, imported_by)
        VALUES (:id, :sid, :dt, :status, :cnt, :dr, :cr, :entries, :by)
        """;

    private static final String SQL_FIND_OPENING_BALANCE =
        "SELECT * FROM opening_balance_batch WHERE id = :id AND society_id = :sid";

    private static final String SQL_ROLLBACK_OPENING_BALANCE =
        "UPDATE opening_balance_batch SET status = :status, rolled_back_at = now() WHERE id = :id AND society_id = :sid";

    private final DbSupport db;

    public TreasuryReportRepository(DbSupport db) {
        this.db = db;
    }

    public Map<String, Object> fetchTreasurerKpis(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_TREASURER_KPIS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_DRAFT_STATUS, BillStatus.DRAFT.name())
                .addValue("dueStatuses", List.of(BillStatus.UNPAID.name(), BillStatus.PARTIALLY_PAID.name(), BillStatus.OVERDUE.name())),
            "TREASURER_DASHBOARD_ERROR",
            "Unable to compute treasurer dashboard metrics"
        );
    }

    public Map<String, Object> fetchHealthScoreKpis(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_HEALTH_SCORE_KPIS,
            DbSupport.params()
                .addValue(PARAM_SID, societyId)
                .addValue(PARAM_DRAFT_STATUS, BillStatus.DRAFT.name())
                .addValue("openComplaintStatuses", List.of(ComplaintStatus.OPEN.name(), ComplaintStatus.IN_PROGRESS.name(), ComplaintStatus.REOPENED.name()))
                .addValue("completedStatus", ApiConstants.STATUS_COMPLETED)
                .addValue("connectedStatus", ConnectionStatus.CONNECTED.name()),
            "HEALTH_SCORE_ERROR",
            "Unable to compute society health score"
        );
    }

    public List<Map<String, Object>> listDefaultersRaw(UUID societyId) {
        return db.queryList(
            SQL_LIST_DEFAULTERS,
            Map.of(PARAM_SID, societyId, PARAM_DRAFT_STATUS, BillStatus.DRAFT.name())
        );
    }

    public List<Map<String, Object>> listOpeningBalances(UUID societyId) {
        return db.queryList(SQL_LIST_OPENING_BALANCES, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> insertOpeningBalanceBatch(
            UUID societyId, LocalDate asOfDate, int count, BigDecimal debits, BigDecimal credits, Object entries, String importedBy) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_OPENING_BALANCE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("dt", Date.valueOf(asOfDate))
                .addValue(ApiConstants.KEY_STATUS, OpeningBalanceBatchStatus.COMMITTED.name())
                .addValue("cnt", count)
                .addValue("dr", debits)
                .addValue("cr", credits)
                .addValue("entries", db.toJsonb(entries))
                .addValue("by", importedBy)
        );
        return db.queryOneOrThrow(
            SQL_FIND_OPENING_BALANCE,
            Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId),
            "OPENING_BALANCE_NOT_FOUND",
            "Opening balance batch not found"
        );
    }

    public void rollbackOpeningBalanceBatch(UUID societyId, UUID batchId) {
        db.update(
            SQL_ROLLBACK_OPENING_BALANCE,
            Map.of(ApiConstants.KEY_STATUS, OpeningBalanceBatchStatus.ROLLED_BACK.name(), ApiConstants.KEY_ID, batchId, PARAM_SID, societyId)
        );
    }
}
