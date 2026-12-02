package com.societyos.accounting.application;

import com.societyos.accounting.domain.AccountingEnums.BankTxnType;
import com.societyos.accounting.domain.AccountingEnums.BillStatus;
import com.societyos.accounting.domain.AccountingEnums.CalculationMethod;
import com.societyos.accounting.domain.AccountingEnums.ChargeType;
import com.societyos.accounting.domain.AccountingEnums.GlAccountCode;
import com.societyos.accounting.domain.AccountingEnums.GlLineInput;
import com.societyos.accounting.domain.AccountingEnums.HealthGrade;
import com.societyos.accounting.domain.AccountingEnums.LedgerReferenceType;
import com.societyos.accounting.domain.AccountingEnums.PaymentOutcome;
import com.societyos.accounting.domain.AccountingEnums.ReconciliationStatus;
import com.societyos.accounting.domain.AccountingEnums.TaxReturnType;
import com.societyos.accounting.infrastructure.BillingRepository;
import com.societyos.accounting.infrastructure.LedgerRepository;
import com.societyos.accounting.infrastructure.TreasuryReportRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.PaymentMode;
import com.societyos.shared.idempotency.IdempotencyService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Core financial operations service handling Treasurer KPIs, charge heads, billing cycles,
 * idempotent payment settlement, bank reconciliation, statutory tax returns, month-end close, and Health Score.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class BillingOperationsService {

    private static final String[] AUDIT_VIEW_ROLES = {
        ApiConstants.ROLE_TREASURER, ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_AUDITOR, ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String[] TREASURY_WRITE_ROLES = {
        ApiConstants.ROLE_TREASURER, ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String ENDPOINT_PAYMENTS = "/api/v1/payments";
    private static final String KEY_DEBIT = "debit";
    private static final String KEY_CREDIT = "credit";
    private static final String KEY_TRANSACTIONS = "transactions";
    private static final String DEFAULT_SAC_CODE = "999599";

    private final BillingRepository billingRepository;
    private final TreasuryReportRepository treasuryReportRepository;
    private final LedgerRepository ledgerRepository;
    private final LedgerPostingService ledgerPostingService;
    private final AuditService auditService;
    private final IdempotencyService idempotencyService;

    public BillingOperationsService(
            BillingRepository billingRepository,
            TreasuryReportRepository treasuryReportRepository,
            LedgerRepository ledgerRepository,
            LedgerPostingService ledgerPostingService,
            AuditService auditService,
            IdempotencyService idempotencyService) {
        this.billingRepository = billingRepository;
        this.treasuryReportRepository = treasuryReportRepository;
        this.ledgerRepository = ledgerRepository;
        this.ledgerPostingService = ledgerPostingService;
        this.auditService = auditService;
        this.idempotencyService = idempotencyService;
    }

    public Map<String, Object> getTreasurerDashboard() {
        TenantContext.requireAnyRole(ApiConstants.FINANCE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        var kpis = treasuryReportRepository.fetchTreasurerKpis(sid);
        BigDecimal billed = DbSupport.dec(kpis.get("billed"));
        BigDecimal collected = DbSupport.dec(kpis.get("collected"));
        BigDecimal eff = billed.compareTo(BigDecimal.ZERO) > 0
            ? collected.multiply(BigDecimal.valueOf(100)).divide(billed, 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("total_billed_this_month", billed);
        dto.put("total_collected_this_month", collected);
        dto.put("outstanding_dues", DbSupport.dec(kpis.get("outstanding")));
        dto.put("collection_efficiency", eff);
        dto.put("defaulter_count", DbSupport.intVal(kpis.get("defaulters"), 0));
        dto.put("pending_manual_entries", DbSupport.intVal(kpis.get("pending_manual"), 0));
        dto.put("failed_payments", 0);
        dto.put("reconciliation_pending", DbSupport.intVal(kpis.get("recon_pending"), 0));
        dto.put("adjustments_this_month", BigDecimal.ZERO);
        dto.put("advance_excess_payments", BigDecimal.ZERO);
        dto.put("last_updated_at", Instant.now().toString());
        return dto;
    }

    public List<Map<String, Object>> listChargeHeads() {
        return billingRepository.listChargeHeads(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createChargeHead(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        ChargeType chargeType = DbSupport.enumOrDefault(
            payload.getOrDefault("type", payload.get("chargeType")), ChargeType.class, ChargeType.FIXED
        );
        CalculationMethod method = DbSupport.enumOrDefault(
            payload.getOrDefault("calculation_method", payload.get("calculationMethod")),
            CalculationMethod.class,
            CalculationMethod.FLAT_PER_UNIT
        );
        return billingRepository.insertChargeHead(
            sid,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "New Charge Head"),
            chargeType.name(),
            method.name(),
            DbSupport.dec(payload.getOrDefault("default_amount", payload.get("defaultAmount"))),
            DbSupport.boolVal(payload.getOrDefault("tax_applicable", payload.get("taxApplicable")), false),
            DbSupport.dec(payload.get("gstRate")),
            DbSupport.strOrDefault(payload.get("sacCode"), DEFAULT_SAC_CODE),
            DbSupport.str(payload.get(ApiConstants.KEY_DESCRIPTION))
        );
    }

    public List<Map<String, Object>> listBillingCycles() {
        return billingRepository.listBillingCycles(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> createBillingCycle(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        LocalDate now = LocalDate.now();
        String defaultMonth = now.getMonth().getDisplayName(TextStyle.FULL, Locale.ROOT).toUpperCase(Locale.ROOT);
        String month = DbSupport.strOrDefault(payload.get("month"), defaultMonth);
        int year = DbSupport.intVal(payload.get("year"), now.getYear());
        String cycleName = DbSupport.strOrDefault(payload.get("cycleName"), month + " " + year + " Maintenance");
        LocalDate start = now.withDayOfMonth(1);
        LocalDate end = start.plusMonths(1).minusDays(1);
        LocalDate dueDate = end.plusDays(5);
        return billingRepository.insertDraftBillingCycle(
            sid, UUID.randomUUID(), cycleName, month, year, start, end, dueDate, actor.fullName()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> publishBillingCycle(String cycleId) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID cid = DbSupport.requireUuid(cycleId, "cycleId");
        billingRepository.lockBillingCycle(sid, cid);
        var stats = billingRepository.publishCycleBills(sid, cid);
        BigDecimal total = DbSupport.dec(stats.get("tot"));
        if (total.compareTo(BigDecimal.ZERO) > 0) {
            ledgerPostingService.postBalancedEntry(
                sid,
                LedgerReferenceType.BILLING_CYCLE,
                cid.toString(),
                "Billing cycle recognition",
                List.of(
                    new GlLineInput(GlAccountCode.ACCOUNTS_RECEIVABLE.code(), total, BigDecimal.ZERO, "Receivable recognized"),
                    new GlLineInput(GlAccountCode.MAINTENANCE_INCOME.code(), BigDecimal.ZERO, total, "Maintenance income recognized")
                ),
                null
            );
        }
        return billingRepository.getBillingCycle(sid, cid);
    }

    public List<Map<String, Object>> listBills() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean isFin = actor.hasAnyRole(ApiConstants.FINANCE_ROLES);
        return billingRepository.listBillsScoped(sid, isFin ? null : actor.unitId());
    }

    public Map<String, Object> getBillDetail(String billId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(billId, "billId");
        boolean isFin = actor.hasAnyRole(ApiConstants.FINANCE_ROLES);
        return billingRepository.getBillScoped(sid, id, isFin ? null : actor.unitId());
    }

    /**
     * Settles bill payment, inserts receipt, posts balanced double-entry GL entry,
     * and updates unit outstanding dues within a single {@link Isolation#REPEATABLE_READ}
     * transaction using row-level lock ({@code FOR UPDATE}) on the target bill.
     */
    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public PaymentOutcome recordPayment(String idempotencyKey, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        var replay = idempotencyService.findReplay(idempotencyKey, actor.userId().toString(), ENDPOINT_PAYMENTS, payload);
        if (replay.isPresent()) {
            return new PaymentOutcome(replay.get(), true);
        }

        UUID billId = DbSupport.tryParseUuid(DbSupport.str(payload.getOrDefault("billId", payload.get("bill_id"))));
        BigDecimal amount = DbSupport.dec(payload.get(ApiConstants.KEY_AMOUNT));
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw SocietyOsException.of(ErrorCode.INVALID_PAYMENT_AMOUNT, "Payment amount must be positive");
        }

        UUID unitId = actor.unitId();
        String unitNumber = actor.unitLabel() != null ? actor.unitLabel() : ApiConstants.DEFAULT_UNIT_LABEL;
        String wing = CodeGenerator.extractWing(unitNumber);

        if (billId != null) {
            var bill = billingRepository.lockBillForPayment(sid, billId);
            BigDecimal balance = DbSupport.dec(bill.get("balance_amount"));
            if (BillStatus.PAID.name().equals(bill.get(ApiConstants.KEY_STATUS)) || balance.compareTo(BigDecimal.ZERO) <= 0) {
                throw SocietyOsException.conflict("Bill is already paid in full");
            }
            if (amount.compareTo(balance) > 0) {
                throw SocietyOsException.of(ErrorCode.PAYMENT_EXCEEDS_BALANCE, "Payment amount exceeds remaining bill balance of INR " + balance);
            }
            unitId = (UUID) bill.get(ApiConstants.COL_UNIT_ID);
            if (unitId != null && actor.unitId() != null && !actor.hasAnyRole(ApiConstants.FINANCE_ROLES) && !unitId.equals(actor.unitId())) {
                throw SocietyOsException.forbidden("Cannot pay bills belonging to another unit");
            }
            unitNumber = DbSupport.str(bill.get(BillingRepository.unitNumberCol()));
            wing = DbSupport.str(bill.get("wing"));

            BigDecimal newPaid = DbSupport.dec(bill.get(BillingRepository.paidAmountCol())).add(amount);
            BigDecimal newBal = balance.subtract(amount);
            BillStatus newStatus = newBal.compareTo(BigDecimal.ZERO) <= 0 ? BillStatus.PAID : BillStatus.PARTIALLY_PAID;
            billingRepository.updateBillBalance(billId, newPaid, newBal, newStatus);
        }

        UUID paymentId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();
        String payNum = CodeGenerator.nextReference(CodeGenerator.CodePrefix.PAY);
        String recNum = CodeGenerator.nextReference(CodeGenerator.CodePrefix.RCP);
        PaymentMode paymentMode = DbSupport.enumOrDefault(
            payload.getOrDefault(BillingRepository.paymentModeCol(), payload.get("paymentMode")),
            PaymentMode.class,
            PaymentMode.UPI
        );
        String refNum = DbSupport.strOrDefault(
            payload.getOrDefault(BillingRepository.referenceNumberCol(), payload.get("referenceNumber")),
            "REF-" + paymentId.toString().substring(0, 8)
        );

        billingRepository.insertPayment(
            paymentId, sid, billId, unitId, unitNumber, wing, actor.userId(),
            DbSupport.strOrDefault(payload.get("residentName"), actor.fullName()),
            payNum, amount, paymentMode.name(), LocalDate.now(), refNum,
            DbSupport.str(payload.get("bankName")), null, actor.fullName(), DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
        billingRepository.insertReceipt(
            receiptId, sid, paymentId, billId, unitId, recNum, actor.fullName(), unitNumber, amount, paymentMode.name(), refNum, "VRF-" + recNum
        );

        GlAccountCode cashOrBank = paymentMode == PaymentMode.CASH ? GlAccountCode.CASH_IN_HAND : GlAccountCode.BANK_OPERATING;
        ledgerPostingService.postBalancedEntry(
            sid,
            LedgerReferenceType.PAYMENT,
            paymentId.toString(),
            "Payment " + payNum + " for unit " + unitNumber,
            List.of(
                new GlLineInput(cashOrBank.code(), amount, BigDecimal.ZERO, paymentMode.name() + " receipt " + recNum),
                new GlLineInput(GlAccountCode.ACCOUNTS_RECEIVABLE.code(), BigDecimal.ZERO, amount, "Receivable settled")
            ),
            null
        );

        billingRepository.recalculateUnitDues(unitId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, paymentId.toString());
        out.put("payment_number", payNum);
        out.put("receipt_id", receiptId.toString());
        out.put("receipt_number", recNum);
        out.put(ApiConstants.KEY_AMOUNT, amount);
        out.put(ApiConstants.KEY_STATUS, ApiConstants.STATUS_COMPLETED);
        idempotencyService.store(idempotencyKey, actor.userId().toString(), ENDPOINT_PAYMENTS, payload, 201, out);
        auditService.record(
            sid, AuditAction.PAYMENT_RECORDED, AuditResourceType.PAYMENT, paymentId.toString(),
            "Recorded payment " + payNum + " INR " + amount, Map.of("mode", paymentMode.name())
        );
        return new PaymentOutcome(out, false);
    }

    public Map<String, Object> getGeneralLedger() {
        TenantContext.requireAnyRole(ApiConstants.FINANCE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        return Map.of(
            "accounts", ledgerRepository.listAccounts(sid),
            KEY_TRANSACTIONS, ledgerRepository.listLedgerWithLines(sid)
        );
    }

    public List<Map<String, Object>> listBankStatements() {
        TenantContext.requireAnyRole(AUDIT_VIEW_ROLES);
        return ledgerRepository.listBankStatementsWithTransactions(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> importBankStatement(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID stmtId = UUID.randomUUID();
        LocalDate periodStart = DbSupport.parseLocalDateOrDefault(payload.get("periodStart"), LocalDate.now().withDayOfMonth(1));
        LocalDate periodEnd = DbSupport.parseLocalDateOrDefault(payload.get("periodEnd"), LocalDate.now());

        ledgerRepository.insertBankStatement(
            stmtId,
            sid,
            DbSupport.strOrDefault(payload.get("bankName"), "HDFC Bank"),
            DbSupport.strOrDefault(payload.get("accountNumberMasked"), "XXXXXX4821"),
            periodStart,
            periodEnd,
            DbSupport.dec(payload.get("openingBalance")),
            DbSupport.dec(payload.get("closingBalance")),
            actor.fullName()
        );
        for (var t : DbSupport.toMapList(payload.get(KEY_TRANSACTIONS))) {
            LocalDate txnDate = DbSupport.parseLocalDateOrDefault(t.get("txnDate"), LocalDate.now());
            BankTxnType txnType = DbSupport.enumOrDefault(t.get("txnType"), BankTxnType.class, BankTxnType.CREDIT);
            ledgerRepository.insertBankTransaction(
                stmtId,
                sid,
                txnDate,
                DbSupport.strOrDefault(t.get(ApiConstants.KEY_DESCRIPTION), "Bank Entry"),
                DbSupport.str(t.get("referenceNumber")),
                txnType,
                DbSupport.dec(t.get(ApiConstants.KEY_AMOUNT))
            );
        }
        return executeAutoMatch(sid, stmtId);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> autoMatchStatement(String statementId) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID stmtId = DbSupport.requireUuid(statementId, "statementId");
        return executeAutoMatch(sid, stmtId);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> manualMatchBankTxn(String txnId, Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(txnId, "txnId");
        Map<String, Object> payload = DbSupport.safeBody(body);
        ReconciliationStatus status = DbSupport.boolVal(payload.get("exclude"), false)
            ? ReconciliationStatus.EXCLUDED
            : ReconciliationStatus.MANUAL_MATCHED;
        ledgerRepository.markBankTxnManually(
            sid,
            id,
            status,
            DbSupport.tryParseUuid(DbSupport.str(payload.get("paymentId"))),
            DbSupport.tryParseUuid(DbSupport.str(payload.get("ledgerTxId"))),
            DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
        return Map.of(ApiConstants.KEY_ID, txnId, "matchStatus", status.name());
    }

    public List<Map<String, Object>> listTaxReturns(TaxReturnType taxTypeFilter) {
        TenantContext.requireAnyRole(AUDIT_VIEW_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        return ledgerRepository.listTaxReturns(sid, taxTypeFilter != null ? taxTypeFilter.name() : null);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> generateTaxReturn(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        TaxReturnType type = DbSupport.enumOrDefault(payload.get("taxType"), TaxReturnType.class, TaxReturnType.GST);
        String defaultPeriod = LocalDate.now().getMonth().getDisplayName(TextStyle.SHORT, Locale.ROOT) + " " + LocalDate.now().getYear();
        String period = DbSupport.strOrDefault(payload.get("periodLabel"), defaultPeriod);
        Map<String, Object> taxSummary = ledgerRepository.sumPublishedTaxAndTaxableAmount(sid);
        BigDecimal resolvedTax = DbSupport.dec(taxSummary.get("tax_total"));
        BigDecimal taxableBase = DbSupport.dec(taxSummary.get("taxable_total"));
        BigDecimal halfGst = resolvedTax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        String section = type == TaxReturnType.GST ? "GSTR-1 / GSTR-3B" : "Form 26Q (194C/194J)";
        return ledgerRepository.insertTaxReturn(sid, type, period, section, taxableBase, resolvedTax, halfGst);
    }

    public List<Map<String, Object>> listMonthEndClose() {
        TenantContext.requireAnyRole(AUDIT_VIEW_ROLES);
        return ledgerRepository.listMonthEndClose(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.SERIALIZABLE)
    public Map<String, Object> closeMonthPeriod(String closeId) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(closeId, "closeId");
        var sums = ledgerRepository.computeTrialBalance(sid);
        BigDecimal dr = DbSupport.dec(sums.get("dr"));
        BigDecimal cr = DbSupport.dec(sums.get("cr"));
        if (dr.compareTo(cr) != 0) {
            throw SocietyOsException.of(ErrorCode.TRIAL_BALANCE_IMBALANCE, "Cannot close period: Debit and Credit totals do not balance");
        }
        var updatedClose = ledgerRepository.closeMonthPeriod(sid, id, dr, cr, actor.fullName());
        auditService.record(sid, AuditAction.MONTH_END_CLOSED, AuditResourceType.MONTH_END_CLOSE, id.toString(), "Closed accounting period", Map.of());
        return updatedClose;
    }

    public List<Map<String, Object>> listOpeningBalances() {
        TenantContext.requireAnyRole(AUDIT_VIEW_ROLES);
        return treasuryReportRepository.listOpeningBalances(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> importOpeningBalances(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        List<Map<String, Object>> entries = DbSupport.toMapList(payload.get("entries"));
        BigDecimal dr = BigDecimal.ZERO;
        BigDecimal cr = BigDecimal.ZERO;
        for (var e : entries) {
            dr = dr.add(DbSupport.dec(e.get(KEY_DEBIT)));
            cr = cr.add(DbSupport.dec(e.get(KEY_CREDIT)));
        }
        if (dr.compareTo(cr) != 0) {
            throw SocietyOsException.of(ErrorCode.OPENING_BALANCE_UNBALANCED, "Opening balances must have equal total debits and credits");
        }
        LocalDate asOf = DbSupport.parseLocalDateOrDefault(payload.get("asOfDate"), LocalDate.now());
        return treasuryReportRepository.insertOpeningBalanceBatch(sid, asOf, entries.size(), dr, cr, entries, actor.fullName());
    }

    public Map<String, Object> getSocietyHealthScore() {
        UUID sid = TenantContext.requireSocietyId();
        var kpis = treasuryReportRepository.fetchHealthScoreKpis(sid);
        int totalUnits = Math.max(1, DbSupport.intVal(kpis.get("total_units"), 1));
        int defaulterUnits = DbSupport.intVal(kpis.get("defaulter_units"), 0);
        int openComplaints = DbSupport.intVal(kpis.get("open_complaints"), 0);
        int pendingCompliance = DbSupport.intVal(kpis.get("pending_compliance"), 0);
        int offlineDevices = DbSupport.intVal(kpis.get("offline_devices"), 0);

        int financeScore = Math.max(50, 100 - (defaulterUnits * 40 / totalUnits));
        int maintenanceScore = Math.max(60, 100 - (openComplaints * 4));
        int complianceScore = Math.max(60, 100 - (pendingCompliance * 8));
        int hardwareScore = Math.max(70, 100 - (offlineDevices * 10));
        int overall = (financeScore + maintenanceScore + complianceScore + hardwareScore) / 4;

        String dimensionKey = "dimension";
        String scoreKey = "score";
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("overallScore", overall);
        out.put("grade", HealthGrade.fromScore(overall).name());
        out.put("breakdown", List.of(
            Map.of(dimensionKey, "Collection & Dues", scoreKey, financeScore, ApiConstants.KEY_REASON, defaulterUnits + " units with pending dues"),
            Map.of(dimensionKey, "Maintenance & SLA", scoreKey, maintenanceScore, ApiConstants.KEY_REASON, openComplaints + " open complaints"),
            Map.of(dimensionKey, "Statutory Compliance", scoreKey, complianceScore, ApiConstants.KEY_REASON, pendingCompliance + " upcoming statutory filings"),
            Map.of(dimensionKey, "Security & Hardware", scoreKey, hardwareScore, ApiConstants.KEY_REASON, offlineDevices + " offline devices")
        ));
        return out;
    }

    private Map<String, Object> executeAutoMatch(UUID sid, UUID stmtId) {
        var unmatched = ledgerRepository.lockUnmatchedBankTransactions(sid, stmtId);
        int matched = 0;
        for (var bt : unmatched) {
            String ref = DbSupport.str(bt.get(BillingRepository.referenceNumberCol()));
            BigDecimal amt = DbSupport.dec(bt.get(ApiConstants.KEY_AMOUNT));
            var payments = ledgerRepository.findMatchingPayments(sid, amt, ref);
            if (!payments.isEmpty()) {
                ledgerRepository.markBankTxnAutoMatched(bt.get(ApiConstants.KEY_ID), payments.getFirst().get(ApiConstants.KEY_ID));
                matched++;
            }
        }
        return Map.of("statementId", stmtId.toString(), "autoMatchedCount", matched);
    }
}
