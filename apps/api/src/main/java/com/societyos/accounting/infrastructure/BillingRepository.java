package com.societyos.accounting.infrastructure;

import com.societyos.accounting.domain.AccountingEnums;
import com.societyos.accounting.domain.AccountingEnums.BillStatus;
import com.societyos.accounting.domain.AccountingEnums.BillingCycleStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence and query repository for charge heads, billing cycles, maintenance bills,
 * resident/manual payments, receipts, and unit dues recalculation.
 */
@Repository
public class BillingRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_UID = "uid";
    private static final String COL_UNIT_NUMBER = "unit_number";
    private static final String COL_CALCULATION_METHOD = "calculation_method";
    private static final String COL_DEFAULT_AMOUNT = "default_amount";
    private static final String COL_TAX_APPLICABLE = "tax_applicable";
    private static final String COL_TAX_AMOUNT = "tax_amount";
    private static final String COL_MONTH = "month";
    private static final String COL_TOTAL_UNITS = "total_units";
    private static final String COL_CURRENT_CHARGES = "current_charges";
    private static final String COL_TOTAL_AMOUNT = "total_amount";
    private static final String COL_PAID_AMOUNT = "paid_amount";
    private static final String COL_OWNER_NAME = "owner_name";
    private static final String COL_PAYMENT_MODE = "payment_mode";
    private static final String COL_REFERENCE_NUMBER = "reference_number";
    private static final String MSG_CYCLE_NOT_FOUND = "Billing cycle not found";
    private static final String MSG_BILL_NOT_FOUND = "Bill not found";
    private static final String MSG_UNIT_NOT_FOUND = "Unit not found";
    private static final BigDecimal DEFAULT_UNIT_MAINTENANCE = BigDecimal.valueOf(4500);

    private static final String SQL_LIST_CHARGE_HEADS =
        "SELECT * FROM charge_head WHERE society_id = :sid ORDER BY name";

    private static final String SQL_INSERT_CHARGE_HEAD =
        "INSERT INTO charge_head (id, society_id, name, charge_type, calculation_method, default_amount, tax_applicable, gst_rate, sac_code, description) VALUES (:id, :sid, :name, :ctype, :method, :amt, :tax, :gst, :sac, :desc)";

    private static final String SQL_FIND_CHARGE_HEAD =
        "SELECT * FROM charge_head WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_BILLING_CYCLES =
        "SELECT * FROM billing_cycle WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_BILLING_CYCLE =
        "SELECT * FROM billing_cycle WHERE id = :id AND society_id = :sid";

    private static final String SQL_LOCK_BILLING_CYCLE =
        "SELECT * FROM billing_cycle WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_INSERT_BILLING_CYCLE =
        "INSERT INTO billing_cycle (id, society_id, cycle_name, month, year, billing_period_start, billing_period_end, due_date, status, created_by) VALUES (:id, :sid, :cname, :m, :y, :s, :e, :due, :status, :by)";

    private static final String SQL_LIST_UNITS_FOR_BILLING =
        "SELECT id, unit_number, wing, owner_name, tenant_name, maintenance_amount FROM unit WHERE society_id = :sid";

    private static final String SQL_INSERT_DRAFT_BILL = """
        INSERT INTO bill (id, society_id, billing_cycle_id, bill_number, unit_id, unit_number, wing, owner_name, tenant_name, period_label, due_date, current_charges, total_amount, balance_amount, status, charge_breakup)
        VALUES (:id, :sid, :cid, :bnum, :uid, :unum, :wing, :oname, :tname, :plabel, :due, :curr, :tot, :bal, :status, :breakup)
        """;

    private static final String SQL_FINALIZE_DRAFT_CYCLE =
        "UPDATE billing_cycle SET total_units = :cnt, draft_bills_count = :cnt, total_amount = :tot, outstanding_amount = :tot, calculated_at = now() WHERE id = :id";

    private static final String SQL_PUBLISH_CYCLE_BILLS =
        "UPDATE bill SET status = :unpaidStatus, published_at = now(), updated_at = now() WHERE billing_cycle_id = :cid AND society_id = :sid AND status = :draftStatus";

    private static final String SQL_SUM_CYCLE_BILLS =
        "SELECT COUNT(*) AS cnt, COALESCE(SUM(total_amount), 0) AS tot FROM bill WHERE billing_cycle_id = :cid AND society_id = :sid";

    private static final String SQL_MARK_CYCLE_PUBLISHED =
        "UPDATE billing_cycle SET status = :status, draft_bills_count = 0, published_bills_count = :cnt, published_at = now() WHERE id = :cid AND society_id = :sid";

    private static final String SQL_LIST_BILLS_SCOPED =
        "SELECT * FROM bill WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY due_date DESC, created_at DESC";

    private static final String SQL_GET_BILL_SCOPED =
        "SELECT * FROM bill WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)";

    private static final String SQL_LOCK_BILL_FOR_PAYMENT =
        "SELECT * FROM bill WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_UPDATE_BILL_PAYMENT =
        "UPDATE bill SET paid_amount = :paid, balance_amount = :bal, status = :st, updated_at = now() WHERE id = :id";

    private static final String SQL_INSERT_PAYMENT = """
        INSERT INTO payment_transaction (id, society_id, bill_id, unit_id, unit_number, wing, resident_user_id, resident_name, payment_number, amount, payment_mode, payment_date, reference_number, bank_name, cheque_number, status, received_by, notes)
        VALUES (:id, :sid, :bid, :uid, :unum, :wing, :ruser, :rname, :pnum, :amt, :mode, :pdate, :ref, :bank, :chq, :status, :by, :notes)
        """;

    private static final String SQL_INSERT_RECEIPT =
        "INSERT INTO receipt (id, society_id, payment_id, bill_id, unit_id, receipt_number, resident_name, unit_number, amount, payment_mode, reference_number, verification_code) VALUES (:id, :sid, :pid, :bid, :uid, :rnum, :rname, :unum, :amt, :mode, :ref, :vcode)";

    private static final String SQL_SUM_UNIT_DUE_BILLS =
        "SELECT COALESCE(SUM(balance_amount), 0) FROM bill WHERE unit_id = :uid AND status IN (:dueStatuses)";

    private static final String SQL_UPDATE_UNIT_DUES =
        "UPDATE unit SET outstanding_amount = :amt, dues_status = CASE WHEN :amt <= 0 THEN 'CLEAR' ELSE 'DUE' END, updated_at = now() WHERE id = :uid";

    private static final String SQL_LIST_RESIDENT_BILLS =
        "SELECT * FROM bill WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) AND status != :draftStatus ORDER BY due_date DESC";

    private static final String SQL_LIST_RESIDENT_BILLS_LIMITED =
        "SELECT * FROM bill WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) AND status != :draftStatus ORDER BY due_date DESC LIMIT :lim";

    private static final String SQL_FIND_BILL_BREAKUP =
        "SELECT charge_breakup, current_charges FROM bill WHERE id = :id AND society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)";

    private static final String SQL_LIST_RESIDENT_PAYMENTS =
        "SELECT * FROM payment_transaction WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid) ORDER BY created_at DESC LIMIT 30";

    private static final String SQL_FIND_RECEIPT_SCOPED = """
        SELECT * FROM receipt
        WHERE society_id = :sid AND (CAST(:uid AS uuid) IS NULL OR unit_id = :uid)
          AND (receipt_number = :key OR CAST(id AS varchar) = :key OR CAST(bill_id AS varchar) = :key OR CAST(payment_id AS varchar) = :key)
        ORDER BY issued_at DESC
        LIMIT 1
        """;

    private static final String SQL_LIST_CYCLE_BILLS =
        "SELECT * FROM bill WHERE society_id = :sid AND billing_cycle_id = :cid ORDER BY unit_number";

    private static final String SQL_FIND_UNIT_FOR_LEDGER =
        "SELECT id, unit_number, wing, owner_name FROM unit WHERE id = :id AND society_id = :sid";

    private static final String SQL_LIST_UNIT_BILLS =
        "SELECT * FROM bill WHERE society_id = :sid AND unit_id = :uid ORDER BY created_at DESC";

    private final DbSupport db;

    public BillingRepository(DbSupport db) {
        this.db = db;
    }

    public List<Map<String, Object>> listChargeHeads(UUID societyId) {
        return db.queryList(SQL_LIST_CHARGE_HEADS, Map.of(PARAM_SID, societyId)).stream().map(this::mapChargeHead).toList();
    }

    public Map<String, Object> insertChargeHead(
            UUID societyId, String name, String chargeType, String method, BigDecimal amount, boolean taxApplicable, BigDecimal gstRate, String sacCode, String desc) {
        UUID id = UUID.randomUUID();
        db.update(
            SQL_INSERT_CHARGE_HEAD,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("ctype", chargeType)
                .addValue("method", method)
                .addValue("amt", amount)
                .addValue("tax", taxApplicable)
                .addValue("gst", gstRate)
                .addValue("sac", sacCode)
                .addValue("desc", desc)
        );
        var created = db.queryOneOrThrow(SQL_FIND_CHARGE_HEAD, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId), "CHARGE_HEAD_NOT_FOUND", "Charge head not found");
        return mapChargeHead(created);
    }

    public List<Map<String, Object>> listBillingCycles(UUID societyId) {
        return db.queryList(SQL_LIST_BILLING_CYCLES, Map.of(PARAM_SID, societyId)).stream().map(this::mapBillingCycle).toList();
    }

    public Map<String, Object> insertDraftBillingCycle(
            UUID societyId, UUID cycleId, String cycleName, String month, int year, LocalDate start, LocalDate end, LocalDate dueDate, String actorName) {
        db.update(
            SQL_INSERT_BILLING_CYCLE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, cycleId)
                .addValue(PARAM_SID, societyId)
                .addValue("cname", cycleName)
                .addValue("m", month)
                .addValue("y", year)
                .addValue("s", Date.valueOf(start))
                .addValue("e", Date.valueOf(end))
                .addValue("due", Date.valueOf(dueDate))
                .addValue(ApiConstants.KEY_STATUS, BillingCycleStatus.DRAFT.name())
                .addValue("by", actorName)
        );

        var units = db.queryList(SQL_LIST_UNITS_FOR_BILLING, Map.of(PARAM_SID, societyId));
        BigDecimal totalAmt = BigDecimal.ZERO;
        for (var u : units) {
            BigDecimal base = DbSupport.dec(u.get("maintenance_amount"));
            if (base.compareTo(BigDecimal.ZERO) <= 0) {
                base = DEFAULT_UNIT_MAINTENANCE;
            }
            String billSuffix = CodeGenerator.nextReference(CodeGenerator.CodePrefix.PAY).substring(4, 8);
            db.update(
                SQL_INSERT_DRAFT_BILL,
                DbSupport.params()
                    .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                    .addValue(PARAM_SID, societyId)
                    .addValue("cid", cycleId)
                    .addValue("bnum", "BILL-" + year + "-" + u.get(COL_UNIT_NUMBER) + "-" + billSuffix)
                    .addValue(PARAM_UID, u.get(ApiConstants.KEY_ID))
                    .addValue("unum", u.get(COL_UNIT_NUMBER))
                    .addValue("wing", u.get("wing"))
                    .addValue("oname", DbSupport.strOrDefault(u.get(COL_OWNER_NAME), "Owner"))
                    .addValue("tname", u.get("tenant_name"))
                    .addValue("plabel", month + " " + year)
                    .addValue("due", Date.valueOf(dueDate))
                    .addValue("curr", base)
                    .addValue("tot", base)
                    .addValue("bal", base)
                    .addValue(ApiConstants.KEY_STATUS, BillStatus.DRAFT.name())
                    .addValue("breakup", db.toJsonb(List.of(Map.of("charge_head", "Monthly Maintenance", ApiConstants.KEY_AMOUNT, base))))
            );
            totalAmt = totalAmt.add(base);
        }
        db.update(
            SQL_FINALIZE_DRAFT_CYCLE,
            DbSupport.params().addValue("cnt", units.size()).addValue("tot", totalAmt).addValue(ApiConstants.KEY_ID, cycleId)
        );
        var createdCycle = db.queryOneOrThrow(
            SQL_FIND_BILLING_CYCLE,
            Map.of(ApiConstants.KEY_ID, cycleId, PARAM_SID, societyId),
            ErrorCode.BILLING_CYCLE_NOT_FOUND.name(),
            MSG_CYCLE_NOT_FOUND
        );
        return mapBillingCycle(createdCycle);
    }

    public Map<String, Object> lockBillingCycle(UUID societyId, UUID cycleId) {
        return db.queryOneOrThrow(
            SQL_LOCK_BILLING_CYCLE,
            Map.of(ApiConstants.KEY_ID, cycleId, PARAM_SID, societyId),
            ErrorCode.BILLING_CYCLE_NOT_FOUND.name(),
            MSG_CYCLE_NOT_FOUND
        );
    }

    public Map<String, Object> publishCycleBills(UUID societyId, UUID cycleId) {
        db.update(
            SQL_PUBLISH_CYCLE_BILLS,
            Map.of(
                "cid", cycleId,
                PARAM_SID, societyId,
                "unpaidStatus", BillStatus.UNPAID.name(),
                "draftStatus", BillStatus.DRAFT.name()
            )
        );
        var stats = db.queryOneOrThrow(
            SQL_SUM_CYCLE_BILLS,
            Map.of("cid", cycleId, PARAM_SID, societyId),
            ErrorCode.BILLING_CYCLE_NOT_FOUND.name(),
            "Billing cycle bills not found"
        );
        db.update(
            SQL_MARK_CYCLE_PUBLISHED,
            DbSupport.params()
                .addValue(ApiConstants.KEY_STATUS, BillingCycleStatus.PUBLISHED.name())
                .addValue("cnt", DbSupport.intVal(stats.get("cnt"), 0))
                .addValue("cid", cycleId)
                .addValue(PARAM_SID, societyId)
        );
        return stats;
    }

    public Map<String, Object> getBillingCycle(UUID societyId, UUID cycleId) {
        return mapBillingCycle(db.queryOneOrThrow(
            SQL_FIND_BILLING_CYCLE,
            Map.of(ApiConstants.KEY_ID, cycleId, PARAM_SID, societyId),
            ErrorCode.BILLING_CYCLE_NOT_FOUND.name(),
            MSG_CYCLE_NOT_FOUND
        ));
    }

    public List<Map<String, Object>> listBillsScoped(UUID societyId, UUID unitFilter) {
        return db.queryList(SQL_LIST_BILLS_SCOPED, DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitFilter));
    }

    public Map<String, Object> getBillScoped(UUID societyId, UUID billId, UUID unitFilter) {
        return db.queryOneOrThrow(
            SQL_GET_BILL_SCOPED,
            DbSupport.params().addValue(ApiConstants.KEY_ID, billId).addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitFilter),
            ErrorCode.BILL_NOT_FOUND.name(),
            MSG_BILL_NOT_FOUND
        );
    }

    public Map<String, Object> lockBillForPayment(UUID societyId, UUID billId) {
        return db.queryOneOrThrow(
            SQL_LOCK_BILL_FOR_PAYMENT,
            Map.of(ApiConstants.KEY_ID, billId, PARAM_SID, societyId),
            ErrorCode.BILL_NOT_FOUND.name(),
            MSG_BILL_NOT_FOUND
        );
    }

    public void updateBillBalance(UUID billId, BigDecimal paid, BigDecimal balance, AccountingEnums.BillStatus status) {
        db.update(
            SQL_UPDATE_BILL_PAYMENT,
            DbSupport.params().addValue("paid", paid).addValue("bal", balance).addValue("st", status.name()).addValue(ApiConstants.KEY_ID, billId)
        );
    }

    public void insertPayment(
            UUID paymentId,
            UUID societyId,
            UUID billId,
            UUID unitId,
            String unitNumber,
            String wing,
            UUID residentUserId,
            String residentName,
            String payNumber,
            BigDecimal amount,
            String mode,
            LocalDate paymentDate,
            String refNumber,
            String bankName,
            String chequeNumber,
            String receivedBy,
            String notes) {
        db.update(
            SQL_INSERT_PAYMENT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, paymentId)
                .addValue(PARAM_SID, societyId)
                .addValue("bid", billId)
                .addValue(PARAM_UID, unitId)
                .addValue("unum", unitNumber)
                .addValue("wing", wing)
                .addValue("ruser", residentUserId)
                .addValue("rname", residentName)
                .addValue("pnum", payNumber)
                .addValue("amt", amount)
                .addValue("mode", mode)
                .addValue("pdate", Date.valueOf(paymentDate))
                .addValue("ref", refNumber)
                .addValue("bank", bankName)
                .addValue("chq", chequeNumber)
                .addValue(ApiConstants.KEY_STATUS, ApiConstants.STATUS_COMPLETED)
                .addValue("by", receivedBy)
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
    }

    public void insertReceipt(
            UUID receiptId,
            UUID societyId,
            UUID paymentId,
            UUID billId,
            UUID unitId,
            String receiptNumber,
            String residentName,
            String unitNumber,
            BigDecimal amount,
            String mode,
            String refNumber,
            String verificationCode) {
        db.update(
            SQL_INSERT_RECEIPT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, receiptId)
                .addValue(PARAM_SID, societyId)
                .addValue("pid", paymentId)
                .addValue("bid", billId)
                .addValue(PARAM_UID, unitId)
                .addValue("rnum", receiptNumber)
                .addValue("rname", residentName)
                .addValue("unum", unitNumber)
                .addValue("amt", amount)
                .addValue("mode", mode)
                .addValue("ref", refNumber)
                .addValue("vcode", verificationCode)
        );
    }

    public void recalculateUnitDues(UUID unitId) {
        if (unitId == null) {
            return;
        }
        BigDecimal remainingUnitDues = db.queryObject(
            SQL_SUM_UNIT_DUE_BILLS,
            Map.of(
                PARAM_UID, unitId,
                "dueStatuses", List.of(BillStatus.UNPAID.name(), BillStatus.PARTIALLY_PAID.name(), BillStatus.OVERDUE.name())
            ),
            BigDecimal.class
        );
        db.update(
            SQL_UPDATE_UNIT_DUES,
            Map.of("amt", remainingUnitDues != null ? remainingUnitDues : BigDecimal.ZERO, PARAM_UID, unitId)
        );
    }

    public List<Map<String, Object>> listResidentBills(UUID societyId, UUID unitId, Integer limit) {
        var params = DbSupport.params()
            .addValue(PARAM_SID, societyId)
            .addValue(PARAM_UID, unitId)
            .addValue("draftStatus", BillStatus.DRAFT.name());
        if (limit != null) {
            params.addValue("lim", limit);
            return db.queryList(SQL_LIST_RESIDENT_BILLS_LIMITED, params);
        }
        return db.queryList(SQL_LIST_RESIDENT_BILLS, params);
    }

    public Optional<Map<String, Object>> findBillBreakup(UUID societyId, UUID billId, UUID unitFilter) {
        return db.queryOptional(
            SQL_FIND_BILL_BREAKUP,
            DbSupport.params().addValue(ApiConstants.KEY_ID, billId).addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitFilter)
        );
    }

    public List<Map<String, Object>> listResidentPayments(UUID societyId, UUID unitId) {
        return db.queryList(SQL_LIST_RESIDENT_PAYMENTS, DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitId));
    }

    public Optional<Map<String, Object>> findReceiptScoped(UUID societyId, UUID unitFilter, String key) {
        return db.queryOptional(
            SQL_FIND_RECEIPT_SCOPED,
            DbSupport.params().addValue(PARAM_SID, societyId).addValue(PARAM_UID, unitFilter).addValue("key", key)
        );
    }

    public List<Map<String, Object>> listCycleBills(UUID societyId, UUID cycleId) {
        return db.queryList(SQL_LIST_CYCLE_BILLS, Map.of(PARAM_SID, societyId, "cid", cycleId));
    }

    public Map<String, Object> findUnitForLedger(UUID societyId, UUID unitId) {
        return db.queryOneOrThrow(
            SQL_FIND_UNIT_FOR_LEDGER,
            Map.of(ApiConstants.KEY_ID, unitId, PARAM_SID, societyId),
            ErrorCode.UNIT_NOT_FOUND.name(),
            MSG_UNIT_NOT_FOUND
        );
    }

    public List<Map<String, Object>> listUnitBills(UUID societyId, UUID unitId) {
        return db.queryList(SQL_LIST_UNIT_BILLS, Map.of(PARAM_SID, societyId, PARAM_UID, unitId));
    }

    public List<Object> parseJsonList(Object val) {
        return db.parseJsonList(val);
    }

    private Map<String, Object> mapChargeHead(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(ApiConstants.KEY_NAME, DbSupport.str(r.get(ApiConstants.KEY_NAME)));
        m.put("type", DbSupport.str(r.get("charge_type")));
        m.put(COL_CALCULATION_METHOD, DbSupport.str(r.get(COL_CALCULATION_METHOD)));
        m.put(COL_DEFAULT_AMOUNT, DbSupport.dec(r.get(COL_DEFAULT_AMOUNT)));
        m.put("default_rate", r.get("default_rate"));
        m.put(COL_TAX_APPLICABLE, DbSupport.boolVal(r.get(COL_TAX_APPLICABLE), false));
        m.put("is_active", DbSupport.boolVal(r.get("is_active"), true));
        m.put("used_in_billing_cycle", DbSupport.boolVal(r.get("used_in_billing_cycle"), false));
        m.put(ApiConstants.KEY_DESCRIPTION, DbSupport.str(r.get(ApiConstants.KEY_DESCRIPTION)));
        m.put(ApiConstants.COL_CREATED_AT, DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        m.put("updated_at", DbSupport.iso(r.get("updated_at")));
        m.put(COL_TAX_AMOUNT, r.get(COL_TAX_AMOUNT));
        return m;
    }

    private Map<String, Object> mapBillingCycle(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put("cycle_name", DbSupport.str(r.get("cycle_name")));
        m.put(COL_MONTH, DbSupport.str(r.get(COL_MONTH)));
        m.put("year", DbSupport.intVal(r.get("year"), 2026));
        m.put("billing_period_start", DbSupport.str(r.get("billing_period_start")));
        m.put("billing_period_end", DbSupport.str(r.get("billing_period_end")));
        m.put("due_date", DbSupport.str(r.get("due_date")));
        m.put(ApiConstants.KEY_STATUS, DbSupport.str(r.get(ApiConstants.KEY_STATUS)));
        m.put(COL_TOTAL_UNITS, DbSupport.intVal(r.get(COL_TOTAL_UNITS), 0));
        m.put("draft_bills_count", DbSupport.intVal(r.get("draft_bills_count"), 0));
        m.put("published_bills_count", DbSupport.intVal(r.get("published_bills_count"), 0));
        m.put(COL_TOTAL_AMOUNT, DbSupport.dec(r.get(COL_TOTAL_AMOUNT)));
        m.put("collected_amount", DbSupport.dec(r.get("collected_amount")));
        m.put("outstanding_amount", DbSupport.dec(r.get("outstanding_amount")));
        m.put("created_by", DbSupport.str(r.get("created_by")));
        m.put(ApiConstants.COL_CREATED_AT, DbSupport.iso(r.get(ApiConstants.COL_CREATED_AT)));
        return m;
    }

    public static String paymentModeCol() {
        return COL_PAYMENT_MODE;
    }

    public static String referenceNumberCol() {
        return COL_REFERENCE_NUMBER;
    }

    public static String paidAmountCol() {
        return COL_PAID_AMOUNT;
    }

    public static String totalAmountCol() {
        return COL_TOTAL_AMOUNT;
    }

    public static String unitNumberCol() {
        return COL_UNIT_NUMBER;
    }

    public static String currentChargesCol() {
        return COL_CURRENT_CHARGES;
    }

    public static String ownerNameCol() {
        return COL_OWNER_NAME;
    }
}
