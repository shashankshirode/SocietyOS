package com.societyos.accounting.infrastructure;

import com.societyos.accounting.domain.AccountingEnums;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Persistence and query repository for Chart of Accounts, immutable double-entry GL journals,
 * bank statements & reconciliation, statutory tax compliance returns, and period close.
 */
@Repository
public class LedgerRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String COL_TRANSACTION_ID = "transaction_id";
    private static final String COL_STATEMENT_ID = "statement_id";

    private static final String SQL_LIST_COA =
        "SELECT * FROM chart_of_account WHERE society_id = :sid ORDER BY account_code";

    private static final String SQL_LOCK_COA_FOR_POSTING =
        "SELECT id, account_code, account_name FROM chart_of_account WHERE society_id = :sid ORDER BY account_code FOR UPDATE";

    private static final String SQL_LIST_LEDGER_TX =
        "SELECT * FROM ledger_transaction WHERE society_id = :sid ORDER BY posted_at DESC LIMIT 100";

    private static final String SQL_LIST_LINES_BY_TX_IDS =
        "SELECT * FROM ledger_line WHERE transaction_id IN (:txIds) ORDER BY debit_amount DESC";

    private static final String SQL_LOCK_LEDGER_TX =
        "SELECT * FROM ledger_transaction WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_LIST_LINES_BY_TX =
        "SELECT * FROM ledger_line WHERE transaction_id = :id";

    private static final String SQL_INSERT_LEDGER_TX =
        "INSERT INTO ledger_transaction (id, society_id, entry_number, transaction_date, reference_type, reference_id, description, total_debit, total_credit, reverses_tx_id, posted_by) VALUES (:id, :sid, :num, :tdate, :rtype, :rid, :desc, :dr, :cr, :revOf, :by)";

    private static final String SQL_INSERT_LEDGER_LINE =
        "INSERT INTO ledger_line (id, transaction_id, society_id, account_id, account_code, account_name, debit_amount, credit_amount, narration) VALUES (:id, :txId, :sid, :aid, :acode, :aname, :dr, :cr, :narr)";

    private static final String SQL_UPDATE_COA_BALANCE =
        "UPDATE chart_of_account SET current_balance = current_balance + :delta WHERE id = :id";

    private static final String SQL_MARK_TX_REVERSED =
        "UPDATE ledger_transaction SET status = 'REVERSED', reversed_by_tx_id = :revId WHERE id = :origId AND society_id = :sid";

    private static final String SQL_LIST_BANK_STATEMENTS =
        "SELECT * FROM bank_statement WHERE society_id = :sid ORDER BY period_end DESC";

    private static final String SQL_LIST_BANK_TXNS_BY_STMTS =
        "SELECT * FROM bank_transaction WHERE statement_id IN (:stmtIds) ORDER BY txn_date";

    private static final String SQL_INSERT_BANK_STATEMENT =
        "INSERT INTO bank_statement (id, society_id, bank_name, account_number_masked, period_start, period_end, opening_balance, closing_balance, status, imported_by) VALUES (:id, :sid, :bname, :acc, :ps, :pe, :ob, :cb, 'IN_PROGRESS', :by)";

    private static final String SQL_INSERT_BANK_TXN =
        "INSERT INTO bank_transaction (id, statement_id, society_id, txn_date, description, reference_number, txn_type, amount) VALUES (:id, :sid_stmt, :sid, :tdate, :desc, :ref, :ttype, :amt)";

    private static final String SQL_LIST_UNMATCHED_BANK_TXNS =
        "SELECT * FROM bank_transaction WHERE statement_id = :id AND society_id = :sid AND match_status = 'UNMATCHED' FOR UPDATE";

    private static final String SQL_FIND_MATCHING_PAYMENT =
        "SELECT id FROM payment_transaction WHERE society_id = :sid AND amount = :amt AND (CAST(:ref AS varchar) IS NULL OR reference_number = :ref) LIMIT 1";

    private static final String SQL_MARK_BANK_TXN_AUTO_MATCHED =
        "UPDATE bank_transaction SET match_status = 'AUTO_MATCHED', matched_payment_id = :pid, match_confidence = 98.50 WHERE id = :id";

    private static final String SQL_MANUAL_MATCH_BANK_TXN =
        "UPDATE bank_transaction SET match_status = :st, matched_payment_id = :pid, matched_ledger_tx_id = :lid, notes = :notes, match_confidence = 100.0 WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_TAX_RETURNS =
        "SELECT * FROM tax_compliance_return WHERE society_id = :sid AND (CAST(:t AS varchar) IS NULL OR tax_type = :t) ORDER BY created_at DESC";

    private static final String SQL_SUM_TAX_AND_TAXABLE =
        "SELECT COALESCE(SUM(tax_amount), 0) AS tax_total, COALESCE(SUM(current_charges), 0) AS taxable_total FROM bill WHERE society_id = :sid AND status != :draftStatus";

    private static final String SQL_INSERT_TAX_RETURN =
        "INSERT INTO tax_compliance_return (id, society_id, tax_type, period_label, section_or_return, taxable_amount, tax_amount, cgst_amount, sgst_amount, status) VALUES (:id, :sid, :ttype, :plabel, :sec, :taxable, :tamt, :cgst, :sgst, :status)";

    private static final String SQL_FIND_TAX_RETURN =
        "SELECT * FROM tax_compliance_return WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_MONTH_END_CLOSE =
        "SELECT * FROM month_end_close WHERE society_id = :sid ORDER BY period_year DESC, period_month DESC";

    private static final String SQL_COMPUTE_TRIAL_BALANCE =
        "SELECT COALESCE(SUM(total_debit), 0) AS dr, COALESCE(SUM(total_credit), 0) AS cr FROM ledger_transaction WHERE society_id = :sid AND status = 'POSTED'";

    private static final String SQL_CLOSE_MONTH_PERIOD =
        "UPDATE month_end_close SET status = 'CLOSED', total_debits = :dr, total_credits = :cr, closed_by = :by, closed_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_MONTH_END_CLOSE =
        "SELECT * FROM month_end_close WHERE id = :id AND society_id = :sid";

    private final DbSupport db;

    public LedgerRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> listAccounts(UUID societyId) {
        return db.queryList(SQL_LIST_COA, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Map<String, Object>> lockAccountsByCode(UUID societyId) {
        return db.queryList(SQL_LOCK_COA_FOR_POSTING, Map.of(PARAM_SID, societyId))
            .stream()
            .collect(Collectors.toMap(row -> DbSupport.str(row.get("account_code")), row -> row, (a, _) -> a));
    }

    public List<Map<String, Object>> listLedgerWithLines(UUID societyId) {
        var txs = db.queryList(SQL_LIST_LEDGER_TX, Map.of(PARAM_SID, societyId));
        Map<Object, List<Map<String, Object>>> linesByTx = Map.of();
        if (!txs.isEmpty()) {
            List<Object> txIds = txs.stream().map(tx -> tx.get(ApiConstants.KEY_ID)).toList();
            linesByTx = db.queryList(SQL_LIST_LINES_BY_TX_IDS, Map.of("txIds", txIds))
                .stream()
                .collect(Collectors.groupingBy(row -> row.get(COL_TRANSACTION_ID)));
        }
        List<Map<String, Object>> enriched = new ArrayList<>(txs.size());
        for (var tx : txs) {
            Map<String, Object> m = new LinkedHashMap<>(tx);
            m.put("lines", linesByTx.getOrDefault(tx.get(ApiConstants.KEY_ID), List.of()));
            enriched.add(m);
        }
        return enriched;
    }

    public Map<String, Object> lockTransactionForReversal(UUID societyId, UUID txId) {
        return db.queryOneOrThrow(
            SQL_LOCK_LEDGER_TX,
            Map.of(ApiConstants.KEY_ID, txId, PARAM_SID, societyId),
            "LEDGER_TX_NOT_FOUND",
            "Ledger transaction not found"
        );
    }

    public List<Map<String, Object>> findTransactionLines(UUID txId) {
        return db.queryList(SQL_LIST_LINES_BY_TX, Map.of(ApiConstants.KEY_ID, txId));
    }

    public void insertLedgerHeader(
            UUID txId,
            UUID societyId,
            String entryNumber,
            LocalDate date,
            String refType,
            String refId,
            String description,
            BigDecimal totalDebit,
            BigDecimal totalCredit,
            UUID reversesTxId,
            String postedBy) {
        db.update(
            SQL_INSERT_LEDGER_TX,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, txId)
                .addValue(PARAM_SID, societyId)
                .addValue("num", entryNumber)
                .addValue("tdate", Date.valueOf(date))
                .addValue("rtype", refType)
                .addValue("rid", refId)
                .addValue("desc", description)
                .addValue("dr", totalDebit)
                .addValue("cr", totalCredit)
                .addValue("revOf", reversesTxId)
                .addValue("by", postedBy)
        );
    }

    public void insertLedgerLineAndAdjustAccount(
            UUID txId,
            UUID societyId,
            Object accountId,
            String accountCode,
            String accountName,
            BigDecimal debit,
            BigDecimal credit,
            String narration) {
        db.update(
            SQL_INSERT_LEDGER_LINE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue("txId", txId)
                .addValue(PARAM_SID, societyId)
                .addValue("aid", accountId)
                .addValue("acode", accountCode)
                .addValue("aname", accountName)
                .addValue("dr", debit)
                .addValue("cr", credit)
                .addValue("narr", narration)
        );
        db.update(
            SQL_UPDATE_COA_BALANCE,
            Map.of("delta", debit.subtract(credit), ApiConstants.KEY_ID, accountId)
        );
    }

    public void markTransactionReversed(UUID societyId, UUID origId, UUID reversalId) {
        db.update(SQL_MARK_TX_REVERSED, Map.of("revId", reversalId, "origId", origId, PARAM_SID, societyId));
    }

    public List<Map<String, Object>> listBankStatementsWithTransactions(UUID societyId) {
        var stmts = db.queryList(SQL_LIST_BANK_STATEMENTS, Map.of(PARAM_SID, societyId));
        Map<Object, List<Map<String, Object>>> txnsByStmt = Map.of();
        if (!stmts.isEmpty()) {
            List<Object> stmtIds = stmts.stream().map(s -> s.get(ApiConstants.KEY_ID)).toList();
            txnsByStmt = db.queryList(SQL_LIST_BANK_TXNS_BY_STMTS, Map.of("stmtIds", stmtIds))
                .stream()
                .collect(Collectors.groupingBy(t -> t.get(COL_STATEMENT_ID)));
        }
        List<Map<String, Object>> out = new ArrayList<>(stmts.size());
        for (var s : stmts) {
            Map<String, Object> m = new LinkedHashMap<>(s);
            m.put("transactions", txnsByStmt.getOrDefault(s.get(ApiConstants.KEY_ID), List.of()));
            out.add(m);
        }
        return out;
    }

    public void insertBankStatement(
            UUID stmtId,
            UUID societyId,
            String bankName,
            String accountMasked,
            LocalDate start,
            LocalDate end,
            BigDecimal openingBalance,
            BigDecimal closingBalance,
            String importedBy) {
        db.update(
            SQL_INSERT_BANK_STATEMENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, stmtId)
                .addValue(PARAM_SID, societyId)
                .addValue("bname", bankName)
                .addValue("acc", accountMasked)
                .addValue("ps", Date.valueOf(start))
                .addValue("pe", Date.valueOf(end))
                .addValue("ob", openingBalance)
                .addValue("cb", closingBalance)
                .addValue("by", importedBy)
        );
    }

    public void insertBankTransaction(
            UUID stmtId,
            UUID societyId,
            LocalDate txnDate,
            String description,
            String referenceNumber,
            AccountingEnums.BankTxnType txnType,
            BigDecimal amount) {
        db.update(
            SQL_INSERT_BANK_TXN,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue("sid_stmt", stmtId)
                .addValue(PARAM_SID, societyId)
                .addValue("tdate", Date.valueOf(txnDate))
                .addValue("desc", description)
                .addValue("ref", referenceNumber)
                .addValue("ttype", txnType.name())
                .addValue("amt", amount)
        );
    }

    public List<Map<String, Object>> lockUnmatchedBankTransactions(UUID societyId, UUID stmtId) {
        return db.queryList(SQL_LIST_UNMATCHED_BANK_TXNS, Map.of(ApiConstants.KEY_ID, stmtId, PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findMatchingPayments(UUID societyId, BigDecimal amount, String ref) {
        return db.queryList(
            SQL_FIND_MATCHING_PAYMENT,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue("amt", amount).addValue("ref", ref)
        );
    }

    public void markBankTxnAutoMatched(Object bankTxnId, Object paymentId) {
        db.update(SQL_MARK_BANK_TXN_AUTO_MATCHED, Map.of("pid", paymentId, ApiConstants.KEY_ID, bankTxnId));
    }

    public void markBankTxnManually(
            UUID societyId, UUID txnId, AccountingEnums.ReconciliationStatus status, UUID paymentId, UUID ledgerTxId, String notes) {
        int updated = db.update(
            SQL_MANUAL_MATCH_BANK_TXN,
            DbSupport.params()
                .addValue("st", status.name())
                .addValue("pid", paymentId)
                .addValue("lid", ledgerTxId)
                .addValue(ApiConstants.KEY_NOTES, notes)
                .addValue(ApiConstants.KEY_ID, txnId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, "BANK_TXN_NOT_FOUND", "Bank transaction not found");
    }

    public List<Map<String, Object>> listTaxReturns(UUID societyId, String type) {
        return db.queryList(SQL_LIST_TAX_RETURNS, DbSupport.params().addValue(PARAM_SID, societyId).addValue("t", type));
    }

    public Map<String, Object> sumPublishedTaxAndTaxableAmount(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_SUM_TAX_AND_TAXABLE,
            Map.of(PARAM_SID, societyId, "draftStatus", AccountingEnums.BillStatus.DRAFT.name()),
            "TAX_SUMMARY_ERROR",
            "Unable to compute tax summary from bills"
        );
    }

    public Map<String, Object> insertTaxReturn(
            UUID societyId,
            AccountingEnums.TaxReturnType type,
            String periodLabel,
            String section,
            BigDecimal taxable,
            BigDecimal taxAmount,
            BigDecimal halfGst) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_TAX_RETURN,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("ttype", type.name())
                .addValue("plabel", periodLabel)
                .addValue("sec", section)
                .addValue("taxable", taxable)
                .addValue("tamt", taxAmount)
                .addValue("cgst", halfGst)
                .addValue("sgst", halfGst)
                .addValue(ApiConstants.KEY_STATUS, AccountingEnums.TaxReturnStatus.VALIDATED.name())
        );
        return db.queryOneOrThrow(SQL_FIND_TAX_RETURN, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId), "TAX_RETURN_NOT_FOUND", "Tax return not found");
    }

    public List<Map<String, Object>> listMonthEndClose(UUID societyId) {
        return db.queryList(SQL_LIST_MONTH_END_CLOSE, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> computeTrialBalance(UUID societyId) {
        return db.queryOneOrThrow(SQL_COMPUTE_TRIAL_BALANCE, Map.of(PARAM_SID, societyId), "TRIAL_BALANCE_ERROR", "Unable to compute trial balance");
    }

    public Map<String, Object> closeMonthPeriod(UUID societyId, UUID closeId, BigDecimal dr, BigDecimal cr, String actorName) {
        int updated = db.update(
            SQL_CLOSE_MONTH_PERIOD,
            DbSupport.params().addValue("dr", dr).addValue("cr", cr).addValue("by", actorName).addValue(ApiConstants.KEY_ID, closeId).addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, "CLOSE_RECORD_NOT_FOUND", "Month-end close record not found");
        return db.queryOneOrThrow(
            SQL_FIND_MONTH_END_CLOSE,
            Map.of(ApiConstants.KEY_ID, closeId, PARAM_SID, societyId),
            "CLOSE_RECORD_NOT_FOUND",
            "Month-end close record not found"
        );
    }

    public String uidParam() {
        return PARAM_UID;
    }
}
