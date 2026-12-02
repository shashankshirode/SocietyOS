package com.societyos.accounting.application;

import com.societyos.accounting.domain.AccountingEnums.BillStatus;
import com.societyos.accounting.domain.AccountingEnums.GlAccountCode;
import com.societyos.accounting.domain.AccountingEnums.GlLineInput;
import com.societyos.accounting.domain.AccountingEnums.LedgerReferenceType;
import com.societyos.accounting.domain.AccountingEnums.OpeningBalanceBatchStatus;
import com.societyos.accounting.domain.AccountingEnums.ResidentBillFilter;
import com.societyos.accounting.infrastructure.BillingRepository;
import com.societyos.accounting.infrastructure.TreasuryReportRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.domain.PaymentMode;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for resident billing self-service views, unit ledgers,
 * defaulter ageing, manual cash/NEFT entries, and opening-balance migration batches.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class ResidentBillingService {

    private static final String[] TREASURY_WRITE_ROLES = {
        ApiConstants.ROLE_TREASURER, ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String KEY_BILL_ID = "billId";
    private static final String KEY_RECEIPT_NUMBER = "receiptNumber";
    private static final String KEY_CURRENCY_CODE = "currencyCode";
    private static final String KEY_ENTRIES = "entries";
    private static final String COL_CHARGE_BREAKUP = "charge_breakup";
    private static final String FALLBACK_SOCIETY_NAME = "Society";
    private static final String FALLBACK_RESIDENT_NAME = "Resident";
    private static final BigDecimal DEFAULT_UNLINKED_PAYMENT_AMOUNT = BigDecimal.valueOf(3500);

    private final BillingRepository billingRepository;
    private final TreasuryReportRepository treasuryReportRepository;
    private final LedgerPostingService ledgerPostingService;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public ResidentBillingService(
            BillingRepository billingRepository,
            TreasuryReportRepository treasuryReportRepository,
            LedgerPostingService ledgerPostingService,
            TenantScopeSupport tenantScope,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.billingRepository = billingRepository;
        this.treasuryReportRepository = treasuryReportRepository;
        this.ledgerPostingService = ledgerPostingService;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
        this.featureFlagService = featureFlagService;
    }

    public Map<String, Object> getResidentBillingSummary() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.MAINTENANCE_BILLING.flagKey());
        String societyName = DbSupport.strOrDefault(actor.societyName(), FALLBACK_SOCIETY_NAME);
        var bills = billingRepository.listResidentBills(sid, actor.unitId(), null).stream()
            .map(b -> mapResidentBillDto(b, societyName))
            .toList();

        BigDecimal totalOutstanding = BigDecimal.ZERO;
        BigDecimal overdueAmount = BigDecimal.ZERO;
        int unpaidCount = 0;
        int overdueCount = 0;
        for (var b : bills) {
            String status = DbSupport.str(b.get(ApiConstants.KEY_STATUS));
            BigDecimal bal = DbSupport.dec(b.get(ApiConstants.KEY_AMOUNT)).subtract(DbSupport.dec(b.get("paidAmount")));
            if (bal.compareTo(BigDecimal.ZERO) > 0 && !BillStatus.PAID.name().equals(status)) {
                totalOutstanding = totalOutstanding.add(bal);
                unpaidCount++;
                if (BillStatus.OVERDUE.name().equals(status)) {
                    overdueAmount = overdueAmount.add(bal);
                    overdueCount++;
                }
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalOutstanding", totalOutstanding);
        summary.put("pendingBillCount", unpaidCount);
        summary.put("latestBill", bills.isEmpty() ? null : bills.getFirst());
        summary.put(KEY_CURRENCY_CODE, ApiConstants.DEFAULT_CURRENCY);
        summary.put("advanceBalance", 0);
        summary.put("overdueAmount", overdueAmount);
        summary.put("unpaidBillCount", unpaidCount);
        summary.put("overdueBillCount", overdueCount);
        return summary;
    }

    public Map<String, Object> getResidentBills(String filter, int pageSize) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.MAINTENANCE_BILLING.flagKey());
        String societyName = DbSupport.strOrDefault(actor.societyName(), FALLBACK_SOCIETY_NAME);
        int boundedLimit = Math.clamp(pageSize, 1, 100);
        ResidentBillFilter billFilter = ResidentBillFilter.fromRaw(filter);
        var rows = billingRepository.listResidentBills(sid, actor.unitId(), boundedLimit).stream()
            .map(b -> mapResidentBillDto(b, societyName))
            .filter(b -> matchesFilter(b, billFilter))
            .toList();
        return Map.of("bills", rows, "nextCursor", "", "hasMore", false);
    }

    public Map<String, Object> getResidentBillDetail(String billId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(billId, KEY_BILL_ID);
        boolean isFin = actor.hasAnyRole(ApiConstants.FINANCE_ROLES);
        var row = billingRepository.getBillScoped(sid, id, isFin ? null : actor.unitId());
        return mapResidentBillDto(row, DbSupport.strOrDefault(actor.societyName(), FALLBACK_SOCIETY_NAME));
    }

    public List<Map<String, Object>> getBillLineItems(String billId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(billId, KEY_BILL_ID);
        boolean isFin = actor.hasAnyRole(ApiConstants.FINANCE_ROLES);
        var rowOpt = billingRepository.findBillBreakup(sid, id, isFin ? null : actor.unitId());
        if (rowOpt.isEmpty()) {
            return List.of();
        }
        var row = rowOpt.get();
        List<Object> parsedBreakup = billingRepository.parseJsonList(row.get(COL_CHARGE_BREAKUP));
        if (!parsedBreakup.isEmpty()) {
            List<Map<String, Object>> lineItems = new ArrayList<>(parsedBreakup.size());
            int idx = 1;
            for (Object entry : parsedBreakup) {
                if (entry instanceof Map<?, ?> map) {
                    lineItems.add(Map.of(
                        ApiConstants.KEY_ID, billId + "-line-" + idx++,
                        ApiConstants.KEY_TITLE, DbSupport.strOrDefault(map.get("charge_head"), "Maintenance Charge"),
                        ApiConstants.KEY_AMOUNT, DbSupport.dec(map.get(ApiConstants.KEY_AMOUNT)).doubleValue(),
                        KEY_CURRENCY_CODE, ApiConstants.DEFAULT_CURRENCY
                    ));
                }
            }
            if (!lineItems.isEmpty()) {
                return lineItems;
            }
        }
        return List.of(Map.of(
            ApiConstants.KEY_ID, billId + "-maint",
            ApiConstants.KEY_TITLE, "Monthly Maintenance",
            ApiConstants.KEY_AMOUNT, DbSupport.dec(row.get(BillingRepository.currentChargesCol())).doubleValue(),
            KEY_CURRENCY_CODE, ApiConstants.DEFAULT_CURRENCY
        ));
    }

    public Map<String, Object> getResidentLedger() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        var payments = billingRepository.listResidentPayments(sid, actor.unitId());
        List<Map<String, Object>> entries = new ArrayList<>(payments.size());
        for (var p : payments) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put(ApiConstants.KEY_ID, DbSupport.str(p.get(ApiConstants.KEY_ID)));
            e.put(KEY_BILL_ID, DbSupport.strOrDefault(p.get("bill_id"), DbSupport.str(p.get(ApiConstants.KEY_ID))));
            e.put("billTitle", "Payment " + DbSupport.str(p.get("payment_number")));
            e.put("kind", "paymentReceived");
            e.put(ApiConstants.KEY_AMOUNT, DbSupport.dec(p.get(ApiConstants.KEY_AMOUNT)).doubleValue());
            e.put(KEY_CURRENCY_CODE, ApiConstants.DEFAULT_CURRENCY);
            e.put("occurredAt", DbSupport.iso(p.get(ApiConstants.COL_CREATED_AT)));
            e.put("paymentMethod", DbSupport.strOrDefault(p.get(BillingRepository.paymentModeCol()), PaymentMode.UPI.name()));
            entries.add(e);
        }
        return Map.of(KEY_ENTRIES, entries, "hasMore", false);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> confirmPaymentOrder(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.MAINTENANCE_BILLING.flagKey());
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID billId = DbSupport.tryParseUuid(DbSupport.str(payload.get(KEY_BILL_ID)));
        BigDecimal requestedAmount = DbSupport.dec(payload.get(ApiConstants.KEY_AMOUNT));
        if (requestedAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw SocietyOsException.of(ErrorCode.INVALID_PAYMENT_AMOUNT, "Payment amount cannot be negative");
        }
        PaymentMode mode = DbSupport.enumOrDefault(payload.get("paymentMethod"), PaymentMode.class, PaymentMode.UPI);
        UUID unitId = actor.unitId();
        String unitLabel = DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL);
        BigDecimal settledAmount = requestedAmount;

        if (billId != null) {
            var bill = billingRepository.lockBillForPayment(sid, billId);
            unitId = (UUID) bill.get(ApiConstants.COL_UNIT_ID);
            if (unitId != null && actor.unitId() != null && !actor.hasAnyRole(ApiConstants.FINANCE_ROLES) && !unitId.equals(actor.unitId())) {
                throw SocietyOsException.forbidden("Cannot pay bills belonging to another unit");
            }
            unitLabel = DbSupport.str(bill.get(BillingRepository.unitNumberCol()));
            BigDecimal balance = DbSupport.dec(bill.get("balance_amount"));
            if (BillStatus.PAID.name().equals(bill.get(ApiConstants.KEY_STATUS)) || balance.compareTo(BigDecimal.ZERO) <= 0) {
                throw SocietyOsException.conflict("Bill is already paid in full");
            }
            settledAmount = settledAmount.compareTo(BigDecimal.ZERO) > 0 ? settledAmount : balance;
            if (settledAmount.compareTo(balance) > 0) {
                throw SocietyOsException.of(ErrorCode.PAYMENT_EXCEEDS_BALANCE, "Payment amount exceeds remaining bill balance");
            }
            BigDecimal newPaid = DbSupport.dec(bill.get(BillingRepository.paidAmountCol())).add(settledAmount);
            BigDecimal newBal = balance.subtract(settledAmount).max(BigDecimal.ZERO);
            BillStatus status = newBal.compareTo(BigDecimal.ZERO) == 0 ? BillStatus.PAID : BillStatus.PARTIALLY_PAID;
            billingRepository.updateBillBalance(billId, newPaid, newBal, status);
        } else if (settledAmount.compareTo(BigDecimal.ZERO) <= 0) {
            settledAmount = DEFAULT_UNLINKED_PAYMENT_AMOUNT;
        }

        if (unitId == null) {
            unitId = tenantScope.resolveActorOrDefaultUnitId(actor, sid);
        }
        UUID payId = UUID.randomUUID();
        String txRef = CodeGenerator.nextReference(CodeGenerator.CodePrefix.TXN);
        String rcptNo = CodeGenerator.nextReference(CodeGenerator.CodePrefix.RCPT);
        String wing = CodeGenerator.extractWing(unitLabel);

        billingRepository.insertPayment(
            payId, sid, billId, unitId, unitLabel, wing, actor.userId(), actor.fullName(),
            txRef, settledAmount, mode.name(), LocalDate.now(), txRef, null, null, actor.fullName(), null
        );
        billingRepository.insertReceipt(
            UUID.randomUUID(), sid, payId, billId, unitId, rcptNo, actor.fullName(), unitLabel,
            settledAmount, mode.name(), txRef, CodeGenerator.nextReference(CodeGenerator.CodePrefix.VRF)
        );

        GlAccountCode cashOrBank = mode == PaymentMode.CASH ? GlAccountCode.CASH_IN_HAND : GlAccountCode.BANK_OPERATING;
        ledgerPostingService.postBalancedEntry(
            sid,
            LedgerReferenceType.PAYMENT,
            payId.toString(),
            "Resident payment " + txRef + " for unit " + unitLabel,
            List.of(
                new GlLineInput(cashOrBank.code(), settledAmount, BigDecimal.ZERO, mode.name() + " receipt " + rcptNo),
                new GlLineInput(GlAccountCode.ACCOUNTS_RECEIVABLE.code(), BigDecimal.ZERO, settledAmount, "Receivable settled")
            ),
            null
        );

        billingRepository.recalculateUnitDues(unitId);
        auditService.record(
            sid, AuditAction.RESIDENT_PAYMENT_CONFIRMED, AuditResourceType.PAYMENT, payId.toString(),
            "Confirmed payment " + rcptNo, Map.of(ApiConstants.KEY_AMOUNT, settledAmount)
        );
        return Map.of(
            "transactionId", txRef,
            KEY_RECEIPT_NUMBER, rcptNo,
            "paymentDate", LocalDate.now().toString()
        );
    }

    public Map<String, Object> getReceipt(String billId, String receiptId, String paymentId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        String key = resolveReceiptKey(receiptId, billId, paymentId);
        boolean isFin = actor.hasAnyRole(ApiConstants.FINANCE_ROLES);
        return billingRepository.findReceiptScoped(sid, isFin ? null : actor.unitId(), key)
            .orElseThrow(() -> SocietyOsException.of(ErrorCode.RECEIPT_NOT_FOUND, "Receipt not found for key: " + key));
    }

    public List<Map<String, Object>> getDraftBills(String cycleId) {
        TenantContext.requireAnyRole(ApiConstants.FINANCE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID cid = DbSupport.requireUuid(cycleId, "cycleId");
        return billingRepository.listCycleBills(sid, cid).stream().map(b -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put(ApiConstants.KEY_ID, DbSupport.str(b.get(ApiConstants.KEY_ID)));
            m.put("billing_cycle_id", cycleId);
            m.put(ApiConstants.COL_UNIT_ID, DbSupport.str(b.get(ApiConstants.COL_UNIT_ID)));
            m.put(BillingRepository.unitNumberCol(), DbSupport.str(b.get(BillingRepository.unitNumberCol())));
            m.put("wing", DbSupport.strOrDefault(b.get("wing"), "A"));
            m.put(BillingRepository.ownerNameCol(), DbSupport.str(b.get(BillingRepository.ownerNameCol())));
            m.put("tenant_name", DbSupport.str(b.get("tenant_name")));
            m.put("previous_due", DbSupport.dec(b.get("previous_due")).doubleValue());
            m.put(BillingRepository.currentChargesCol(), DbSupport.dec(b.get(BillingRepository.currentChargesCol())).doubleValue());
            m.put("penalty", DbSupport.dec(b.get("penalty_amount")).doubleValue());
            m.put("adjustments", DbSupport.dec(b.get("adjustments_amount")).doubleValue());
            m.put("total_payable", DbSupport.dec(b.get(BillingRepository.totalAmountCol())).doubleValue());
            m.put(ApiConstants.KEY_STATUS, DbSupport.str(b.get(ApiConstants.KEY_STATUS)));
            m.put("has_warning", DbSupport.boolVal(b.get("has_warning"), false));
            m.put(COL_CHARGE_BREAKUP, billingRepository.parseJsonList(b.get(COL_CHARGE_BREAKUP)));
            return m;
        }).toList();
    }

    public Map<String, Object> getFlatLedger(String unitId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID uid = tenantScope.resolveUnitIdNullable(sid, unitId);
        if (uid == null) {
            throw SocietyOsException.of(ErrorCode.UNIT_NOT_FOUND, "Unit not found");
        }
        if (!actor.hasAnyRole(ApiConstants.FINANCE_ROLES) && !uid.equals(actor.unitId())) {
            throw SocietyOsException.forbidden("Access to another unit's ledger is prohibited");
        }
        var unit = billingRepository.findUnitForLedger(sid, uid);
        var bills = billingRepository.listUnitBills(sid, uid);
        BigDecimal totalBilled = bills.stream().map(b -> DbSupport.dec(b.get(BillingRepository.totalAmountCol()))).reduce(BigDecimal.ZERO, (a, b) -> a.add(b));
        BigDecimal totalPaid = bills.stream().map(b -> DbSupport.dec(b.get(BillingRepository.paidAmountCol()))).reduce(BigDecimal.ZERO, (a, b) -> a.add(b));
        BigDecimal balance = totalBilled.subtract(totalPaid).max(BigDecimal.ZERO);
        return Map.of(
            ApiConstants.KEY_UNIT_ID, uid.toString(),
            "unitNumber", DbSupport.str(unit.get(BillingRepository.unitNumberCol())),
            "wing", DbSupport.strOrDefault(unit.get("wing"), "A"),
            "totalBilled", totalBilled.doubleValue(),
            "totalPaid", totalPaid.doubleValue(),
            "outstandingBalance", balance.doubleValue(),
            KEY_ENTRIES, bills
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> recordManualPaymentEntry(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID uid = tenantScope.resolveUnitIdNullable(
            sid,
            DbSupport.strOrDefault(payload.get(ApiConstants.COL_UNIT_ID), DbSupport.str(payload.get(ApiConstants.KEY_UNIT_ID)))
        );
        if (uid == null) {
            throw SocietyOsException.of(ErrorCode.UNIT_NOT_FOUND, "Unit not found");
        }
        var unit = billingRepository.findUnitForLedger(sid, uid);
        BigDecimal amount = DbSupport.dec(payload.get(ApiConstants.KEY_AMOUNT));
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw SocietyOsException.of(ErrorCode.INVALID_PAYMENT_AMOUNT, "Manual payment amount must be positive");
        }

        UUID payId = UUID.randomUUID();
        String pnum = CodeGenerator.nextReference(CodeGenerator.CodePrefix.PAY);
        String rcptNo = CodeGenerator.nextReference(CodeGenerator.CodePrefix.RCPT);
        PaymentMode mode = DbSupport.enumOrDefault(
            payload.getOrDefault(BillingRepository.paymentModeCol(), payload.get("paymentMode")),
            PaymentMode.class,
            PaymentMode.NEFT
        );
        String ref = DbSupport.strOrDefault(payload.get(BillingRepository.referenceNumberCol()), DbSupport.strOrDefault(payload.get("referenceNumber"), pnum));
        String unitNum = DbSupport.str(unit.get(BillingRepository.unitNumberCol()));
        String wing = DbSupport.strOrDefault(unit.get("wing"), "A");
        String residentName = DbSupport.strOrDefault(unit.get(BillingRepository.ownerNameCol()), FALLBACK_RESIDENT_NAME);

        billingRepository.insertPayment(
            payId, sid, null, uid, unitNum, wing, null, residentName, pnum, amount, mode.name(),
            LocalDate.now(), ref, DbSupport.str(payload.get("bank_name")), DbSupport.str(payload.get("cheque_number")),
            actor.fullName(), DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
        billingRepository.insertReceipt(
            UUID.randomUUID(), sid, payId, null, uid, rcptNo, residentName, unitNum,
            amount, mode.name(), ref, CodeGenerator.nextReference(CodeGenerator.CodePrefix.VRF)
        );
        GlAccountCode cashOrBank = mode == PaymentMode.CASH ? GlAccountCode.CASH_IN_HAND : GlAccountCode.BANK_OPERATING;
        ledgerPostingService.postBalancedEntry(
            sid,
            LedgerReferenceType.PAYMENT,
            payId.toString(),
            "Manual payment " + pnum + " for unit " + unitNum,
            List.of(
                new GlLineInput(cashOrBank.code(), amount, BigDecimal.ZERO, mode.name() + " receipt " + rcptNo),
                new GlLineInput(GlAccountCode.ACCOUNTS_RECEIVABLE.code(), BigDecimal.ZERO, amount, "Manual collection")
            ),
            null
        );
        billingRepository.recalculateUnitDues(uid);
        auditService.record(
            sid, AuditAction.MANUAL_PAYMENT_RECORDED, AuditResourceType.PAYMENT, payId.toString(),
            "Recorded manual payment " + pnum + " INR " + amount, Map.of("mode", mode.name())
        );

        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, payId.toString());
        out.put("payment_number", pnum);
        out.put(ApiConstants.COL_UNIT_ID, uid.toString());
        out.put(BillingRepository.unitNumberCol(), unitNum);
        out.put("wing", wing);
        out.put("resident_name", residentName);
        out.put(ApiConstants.KEY_AMOUNT, amount.doubleValue());
        out.put(BillingRepository.paymentModeCol(), mode.name());
        out.put("payment_date", LocalDate.now().toString());
        out.put(BillingRepository.referenceNumberCol(), ref);
        out.put("received_by", actor.fullName());
        out.put(ApiConstants.KEY_STATUS, ApiConstants.STATUS_COMPLETED);
        out.put("receipt_number", rcptNo);
        out.put(ApiConstants.COL_CREATED_AT, Instant.now().toString());
        out.put("requires_approval", false);
        return out;
    }

    public List<Map<String, Object>> listDefaulters() {
        TenantContext.requireAnyRole(ApiConstants.FINANCE_ROLES);
        return treasuryReportRepository.listDefaultersRaw(TenantContext.requireSocietyId()).stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put(ApiConstants.COL_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
            m.put(BillingRepository.unitNumberCol(), DbSupport.str(r.get(BillingRepository.unitNumberCol())));
            m.put("wing", DbSupport.strOrDefault(r.get("wing"), "A"));
            m.put("resident_display_name", DbSupport.strOrDefault(r.get("resident_display_name"), FALLBACK_RESIDENT_NAME));
            m.put("outstanding_amount", DbSupport.dec(r.get("outstanding_amount")).doubleValue());
            m.put("ageing_bucket", "30_60_DAYS");
            m.put("reminder_count", 1);
            m.put("notices_sent", 0);
            m.put("is_disputed", false);
            m.put("oldest_due_month", DbSupport.strOrDefault(r.get("oldest_due_month"), "Current"));
            return m;
        }).toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> commitImport(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        LocalDate asOfDate = DbSupport.parseLocalDateOrDefault(payload.get("asOfDate"), LocalDate.now());
        var batch = treasuryReportRepository.insertOpeningBalanceBatch(
            sid,
            asOfDate,
            DbSupport.intVal(payload.get("rowCount"), 1),
            DbSupport.dec(payload.get("totalDebit")),
            DbSupport.dec(payload.get("totalCredit")),
            payload.getOrDefault(KEY_ENTRIES, List.of()),
            TenantContext.requireActor().fullName()
        );
        return Map.of("batchId", DbSupport.str(batch.get(ApiConstants.KEY_ID)), ApiConstants.KEY_STATUS, OpeningBalanceBatchStatus.COMMITTED.name());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> rollbackImport(Map<String, Object> body) {
        TenantContext.requireAnyRole(TREASURY_WRITE_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID batchId = DbSupport.tryParseUuid(DbSupport.str(DbSupport.safeBody(body).get("batchId")));
        if (batchId != null) {
            treasuryReportRepository.rollbackOpeningBalanceBatch(sid, batchId);
        }
        return Map.of("rolledBack", true);
    }

    public Map<String, Object> checkMigrationField(String entityType, String field, String value) {
        TenantContext.requireSocietyId();
        return Map.of(
            "entityType", entityType,
            "field", field,
            "value", value == null ? "" : value,
            "valid", true,
            "conflict", false
        );
    }

    private boolean matchesFilter(Map<String, Object> bill, ResidentBillFilter filter) {
        String st = DbSupport.strOrDefault(bill.get(ApiConstants.KEY_STATUS), "DUE");
        return switch (filter) {
            case ALL -> true;
            case UNPAID -> !BillStatus.PAID.name().equals(st);
            case PAID -> BillStatus.PAID.name().equals(st);
            case OVERDUE -> BillStatus.OVERDUE.name().equals(st);
        };
    }

    private String resolveReceiptKey(String receiptId, String billId, String paymentId) {
        if (receiptId != null) {
            return receiptId;
        }
        return billId != null ? billId : (paymentId != null ? paymentId : "");
    }

    private Map<String, Object> mapResidentBillDto(Map<String, Object> b, String societyName) {
        String st = DbSupport.strOrDefault(b.get(ApiConstants.KEY_STATUS), BillStatus.UNPAID.name());
        String dtoStatus = BillStatus.UNPAID.name().equals(st)
            ? "DUE"
            : (BillStatus.DRAFT.name().equals(st) ? "GENERATED" : st);
        String idStr = DbSupport.str(b.get(ApiConstants.KEY_ID));
        String period = DbSupport.strOrDefault(b.get("period_label"), "Current");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, idStr);
        m.put("billNumber", DbSupport.str(b.get("bill_number")));
        m.put("flatNumber", DbSupport.str(b.get(BillingRepository.unitNumberCol())));
        m.put("societyName", societyName);
        m.put(ApiConstants.KEY_TITLE, "Maintenance - " + period);
        m.put(ApiConstants.KEY_AMOUNT, DbSupport.dec(b.get(BillingRepository.totalAmountCol())).doubleValue());
        m.put("dueDate", DbSupport.str(b.get("due_date")));
        m.put(ApiConstants.KEY_STATUS, dtoStatus);
        m.put("billingPeriod", period);
        m.put("charges", List.of(Map.of(
            ApiConstants.KEY_ID, idStr + "-c1",
            ApiConstants.KEY_TITLE, "Society Maintenance",
            ApiConstants.KEY_AMOUNT, DbSupport.dec(b.get(BillingRepository.currentChargesCol())).doubleValue(),
            KEY_CURRENCY_CODE, ApiConstants.DEFAULT_CURRENCY
        )));
        m.put("paidAmount", DbSupport.dec(b.get(BillingRepository.paidAmountCol())).doubleValue());
        m.put("lateFee", DbSupport.dec(b.get("penalty_amount")).doubleValue());
        return m;
    }
}
