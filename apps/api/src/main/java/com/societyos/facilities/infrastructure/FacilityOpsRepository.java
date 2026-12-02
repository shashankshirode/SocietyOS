package com.societyos.facilities.infrastructure;

import com.societyos.facilities.domain.FacilityEnums.AmcStatus;
import com.societyos.facilities.domain.FacilityEnums.InventoryTxType;
import com.societyos.facilities.domain.FacilityEnums.OpsLogType;
import com.societyos.facilities.domain.FacilityEnums.WorkOrderPriority;
import com.societyos.facilities.domain.FacilityEnums.WorkOrderStatus;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence repository for vendors, AMC contracts, assets, work orders,
 * inventory stock, purchase requests, operational logs, and compliance tasks.
 */
@Repository
public class FacilityOpsRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_STATUS = "status";
    private static final String ERR_VENDOR_NOT_FOUND = "VENDOR_NOT_FOUND";
    private static final String MSG_VENDOR_NOT_FOUND = "Vendor not found";
    private static final String ERR_AMC_NOT_FOUND = "AMC_NOT_FOUND";
    private static final String MSG_AMC_NOT_FOUND = "AMC contract not found";
    private static final String ERR_WORK_ORDER_NOT_FOUND = "WORK_ORDER_NOT_FOUND";
    private static final String MSG_WORK_ORDER_NOT_FOUND = "Work order not found";

    private static final String SQL_DASHBOARD_KPIS = """
        SELECT
            (SELECT COUNT(*) FROM work_order WHERE society_id = :sid AND status IN ('OPEN', 'IN_PROGRESS')) AS open_wo,
            (SELECT COUNT(*) FROM asset WHERE society_id = :sid) AS assets,
            (SELECT COUNT(*) FROM vendor WHERE society_id = :sid AND status = 'ACTIVE') AS vendors,
            (SELECT COUNT(*) FROM purchase_request WHERE society_id = :sid AND status = 'PENDING_APPROVAL') AS pending_pr,
            (SELECT COUNT(*) FROM complaint WHERE society_id = :sid AND status IN ('OPEN', 'IN_PROGRESS')) AS open_complaints
        """;

    private static final String SQL_HOME_KPIS = """
        SELECT
            (SELECT COUNT(*) FROM work_order WHERE society_id = :sid AND status IN ('OPEN', 'IN_PROGRESS')) AS open_wo,
            (SELECT COUNT(*) FROM amc_contract WHERE society_id = :sid AND end_date <= CURRENT_DATE + 45) AS amc_due,
            (SELECT COUNT(*) FROM asset WHERE society_id = :sid AND status != 'OPERATIONAL') AS breakdowns,
            (SELECT COUNT(*) FROM compliance_task WHERE society_id = :sid AND status != 'COMPLIANT') AS compliance_exp,
            (SELECT COUNT(*) FROM inventory_item WHERE society_id = :sid AND current_stock <= reorder_level) AS low_inv
        """;

    private static final String SQL_FIND_VENDORS =
        "SELECT * FROM vendor WHERE society_id = :sid ORDER BY name";

    private static final String SQL_FIND_VENDOR =
        "SELECT * FROM vendor WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_VENDOR = """
        INSERT INTO vendor (id, society_id, name, company_name, category, contact_person, phone, email, gstin)
        VALUES (:id, :sid, :name, :comp, :cat, :cp, :phone, :email, :gst)
        """;

    private static final String SQL_FIND_AMCS =
        "SELECT * FROM amc_contract WHERE society_id = :sid ORDER BY end_date";

    private static final String SQL_FIND_AMC =
        "SELECT * FROM amc_contract WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_AMC_REMINDERS = """
        SELECT id AS contractId, title, vendor_name AS vendorName, end_date AS endDate, status
        FROM amc_contract
        WHERE society_id = :sid AND (:dueOnly = FALSE OR end_date <= CURRENT_DATE + 60)
        ORDER BY end_date
        """;

    private static final String SQL_UPDATE_AMC_STATUS =
        "UPDATE amc_contract SET status = :status WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_ASSETS =
        "SELECT * FROM asset WHERE society_id = :sid ORDER BY asset_code";

    private static final String SQL_FIND_ASSET =
        "SELECT * FROM asset WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_PREVENTIVE =
        "SELECT * FROM preventive_schedule WHERE society_id = :sid ORDER BY next_due_date";

    private static final String SQL_FIND_WORK_ORDERS =
        "SELECT * FROM work_order WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_WORK_ORDER =
        "SELECT * FROM work_order WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_WORK_ORDER = """
        INSERT INTO work_order (id, society_id, work_order_number, asset_id, complaint_id, vendor_id,
                                title, description, category, priority, assigned_to, estimated_cost)
        VALUES (:id, :sid, :num, :aid, :cid, :vid, :title, :desc, :cat, :prio, :ass, :cost)
        """;

    private static final String SQL_UPDATE_WORK_ORDER = """
        UPDATE work_order
        SET status = :status,
            actual_cost = COALESCE(:acost, actual_cost),
            completed_at = CASE WHEN :status = :completedStatus THEN now() ELSE completed_at END,
            updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_TRANSITION_WORK_ORDER =
        "UPDATE work_order SET status = :status, updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_INVENTORY =
        "SELECT * FROM inventory_item WHERE society_id = :sid ORDER BY name";

    private static final String SQL_LOCK_INVENTORY_ITEM =
        "SELECT id FROM inventory_item WHERE id = :id AND society_id = :sid FOR UPDATE";

    private static final String SQL_UPDATE_INVENTORY_STOCK =
        "UPDATE inventory_item SET current_stock = GREATEST(0, current_stock + :d), updated_at = now() WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_INVENTORY_TX = """
        INSERT INTO facility_inventory_tx (id, society_id, item_id, tx_type, quantity, actor_name, notes)
        VALUES (:id, :sid, :iid, :tt, :q, :an, :notes)
        """;

    private static final String SQL_FIND_PURCHASE_REQUESTS =
        "SELECT * FROM purchase_request WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_INSERT_PURCHASE_REQUEST = """
        INSERT INTO purchase_request (id, society_id, request_number, title, category, requested_by, items_json, total_estimated_amount)
        VALUES (:id, :sid, :num, :title, :cat, :by, :items, :amt)
        """;

    private static final String SQL_FIND_PURCHASE_REQUEST =
        "SELECT * FROM purchase_request WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_OPS_LOGS =
        "SELECT * FROM facility_ops_log WHERE society_id = :sid ORDER BY recorded_at DESC LIMIT :lim";

    private static final String SQL_INSERT_OPS_LOG = """
        INSERT INTO facility_ops_log (id, society_id, log_type, zone, title, status, readings_json, recorded_by)
        VALUES (:id, :sid, :ltype, :zone, :title, :status, :readings, :by)
        """;

    private static final String SQL_FIND_OPS_LOG =
        "SELECT * FROM facility_ops_log WHERE id = :id AND society_id = :sid";

    private static final String SQL_INSERT_BREAKDOWN_LOG = """
        INSERT INTO facility_ops_log (id, society_id, log_type, zone, title, status, recorded_by)
        VALUES (:id, :sid, :ltype, :z, :t, :status, :by)
        """;

    private static final String SQL_FIND_COMPLIANCE =
        "SELECT * FROM compliance_task WHERE society_id = :sid ORDER BY due_date";

    private final DbSupport db;

    public FacilityOpsRepository(DbSupport db) {
        this.db = db;
    }

    public Map<String, Object> computeFacilityOpsDashboardKpis(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_DASHBOARD_KPIS,
            Map.of(PARAM_SID, societyId),
            ErrorCode.INTERNAL_ERROR.name(),
            "Unable to compute facility operations metrics"
        );
    }

    public Map<String, Object> computeFacilityManagerHomeKpis(UUID societyId) {
        return db.queryOneOrThrow(
            SQL_HOME_KPIS,
            Map.of(PARAM_SID, societyId),
            ErrorCode.INTERNAL_ERROR.name(),
            "Unable to compute facility operations metrics"
        );
    }

    public List<Map<String, Object>> findVendors(UUID societyId) {
        return db.queryList(SQL_FIND_VENDORS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findVendorOrThrow(UUID vendorId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_VENDOR, Map.of(ApiConstants.KEY_ID, vendorId, PARAM_SID, societyId), ERR_VENDOR_NOT_FOUND, MSG_VENDOR_NOT_FOUND);
    }

    public Map<String, Object> insertVendor(
            UUID id,
            UUID societyId,
            String name,
            String companyName,
            String category,
            String contactPerson,
            String phone,
            String email,
            String gstin) {
        db.update(
            SQL_INSERT_VENDOR,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue("comp", companyName)
                .addValue("cat", category)
                .addValue("cp", contactPerson)
                .addValue("phone", phone)
                .addValue("email", email)
                .addValue("gst", gstin)
        );
        return findVendorOrThrow(id, societyId);
    }

    public List<Map<String, Object>> findAmcContracts(UUID societyId) {
        return db.queryList(SQL_FIND_AMCS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findAmcOrThrow(UUID amcId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_AMC, Map.of(ApiConstants.KEY_ID, amcId, PARAM_SID, societyId), ERR_AMC_NOT_FOUND, MSG_AMC_NOT_FOUND);
    }

    public List<Map<String, Object>> findAmcReminders(UUID societyId, boolean dueOnly) {
        return db.queryList(SQL_FIND_AMC_REMINDERS, Map.of(PARAM_SID, societyId, "dueOnly", dueOnly));
    }

    public Map<String, Object> updateAmcStatus(UUID amcId, UUID societyId, AmcStatus status) {
        int updated = db.update(SQL_UPDATE_AMC_STATUS, Map.of(PARAM_STATUS, status.name(), ApiConstants.KEY_ID, amcId, PARAM_SID, societyId));
        DbSupport.requireUpdated(updated, ERR_AMC_NOT_FOUND, MSG_AMC_NOT_FOUND);
        return findAmcOrThrow(amcId, societyId);
    }

    public List<Map<String, Object>> findAssets(UUID societyId) {
        return db.queryList(SQL_FIND_ASSETS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findAssetOrThrow(UUID assetId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_ASSET, Map.of(ApiConstants.KEY_ID, assetId, PARAM_SID, societyId), "ASSET_NOT_FOUND", "Asset not found");
    }

    public List<Map<String, Object>> findPreventiveSchedules(UUID societyId) {
        return db.queryList(SQL_FIND_PREVENTIVE, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findWorkOrders(UUID societyId) {
        return db.queryList(SQL_FIND_WORK_ORDERS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> findWorkOrderOrThrow(UUID workOrderId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_WORK_ORDER, Map.of(ApiConstants.KEY_ID, workOrderId, PARAM_SID, societyId), ERR_WORK_ORDER_NOT_FOUND, MSG_WORK_ORDER_NOT_FOUND);
    }

    public Map<String, Object> insertWorkOrder(
            UUID id,
            UUID societyId,
            String workOrderNumber,
            UUID assetId,
            UUID complaintId,
            UUID vendorId,
            String title,
            String description,
            String category,
            WorkOrderPriority priority,
            String assignedTo,
            BigDecimal estimatedCost) {
        db.update(
            SQL_INSERT_WORK_ORDER,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("num", workOrderNumber)
                .addValue("aid", assetId)
                .addValue("cid", complaintId)
                .addValue("vid", vendorId)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("desc", description)
                .addValue("cat", category)
                .addValue("prio", priority.name())
                .addValue("ass", assignedTo)
                .addValue("cost", estimatedCost)
        );
        return findWorkOrderOrThrow(id, societyId);
    }

    public Map<String, Object> updateWorkOrder(UUID workOrderId, UUID societyId, WorkOrderStatus status, BigDecimal actualCost) {
        int updated = db.update(
            SQL_UPDATE_WORK_ORDER,
            DbSupport.params()
                .addValue(PARAM_STATUS, status.name())
                .addValue("completedStatus", WorkOrderStatus.COMPLETED.name())
                .addValue("acost", actualCost)
                .addValue(ApiConstants.KEY_ID, workOrderId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ERR_WORK_ORDER_NOT_FOUND, MSG_WORK_ORDER_NOT_FOUND);
        return findWorkOrderOrThrow(workOrderId, societyId);
    }

    public Map<String, Object> transitionWorkOrder(UUID workOrderId, UUID societyId, WorkOrderStatus status) {
        int updated = db.update(SQL_TRANSITION_WORK_ORDER, Map.of(PARAM_STATUS, status.name(), ApiConstants.KEY_ID, workOrderId, PARAM_SID, societyId));
        DbSupport.requireUpdated(updated, ERR_WORK_ORDER_NOT_FOUND, MSG_WORK_ORDER_NOT_FOUND);
        return findWorkOrderOrThrow(workOrderId, societyId);
    }

    public List<Map<String, Object>> findInventoryItems(UUID societyId) {
        return db.queryList(SQL_FIND_INVENTORY, Map.of(PARAM_SID, societyId));
    }

    public void adjustInventoryStockAndInsertTx(
            UUID txId,
            UUID societyId,
            UUID itemId,
            InventoryTxType txType,
            int quantity,
            int stockDelta,
            String actorName,
            String notes) {
        db.queryOneOrThrow(SQL_LOCK_INVENTORY_ITEM, Map.of(ApiConstants.KEY_ID, itemId, PARAM_SID, societyId), "INVENTORY_ITEM_NOT_FOUND", "Inventory item not found");
        db.update(SQL_UPDATE_INVENTORY_STOCK, Map.of("d", stockDelta, ApiConstants.KEY_ID, itemId, PARAM_SID, societyId));
        db.update(
            SQL_INSERT_INVENTORY_TX,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, txId)
                .addValue(PARAM_SID, societyId)
                .addValue("iid", itemId)
                .addValue("tt", txType.name())
                .addValue("q", quantity)
                .addValue("an", actorName)
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
    }

    public List<Map<String, Object>> findPurchaseRequests(UUID societyId) {
        return db.queryList(SQL_FIND_PURCHASE_REQUESTS, Map.of(PARAM_SID, societyId));
    }

    public Map<String, Object> insertPurchaseRequest(
            UUID id,
            UUID societyId,
            String requestNumber,
            String title,
            String category,
            String requestedBy,
            Object items,
            BigDecimal estimatedAmount) {
        db.update(
            SQL_INSERT_PURCHASE_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("num", requestNumber)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue("cat", category)
                .addValue("by", requestedBy)
                .addValue("items", db.toJsonb(items))
                .addValue("amt", estimatedAmount)
        );
        return db.queryOneOrThrow(SQL_FIND_PURCHASE_REQUEST, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId), "PURCHASE_REQUEST_NOT_FOUND", "Purchase request not found");
    }

    public List<Map<String, Object>> findOpsLogs(UUID societyId, int limit) {
        return db.queryList(SQL_FIND_OPS_LOGS, Map.of(PARAM_SID, societyId, "lim", limit));
    }

    public Map<String, Object> insertOpsLog(
            UUID id,
            UUID societyId,
            OpsLogType logType,
            String zone,
            String title,
            String status,
            Object readings,
            String recordedBy) {
        db.update(
            SQL_INSERT_OPS_LOG,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("ltype", logType.name())
                .addValue("zone", zone)
                .addValue(ApiConstants.KEY_TITLE, title)
                .addValue(PARAM_STATUS, status)
                .addValue("readings", db.toJsonb(readings))
                .addValue("by", recordedBy)
        );
        return db.queryOneOrThrow(SQL_FIND_OPS_LOG, Map.of(ApiConstants.KEY_ID, id, PARAM_SID, societyId), "OPS_LOG_NOT_FOUND", "Operations log not found");
    }

    public void insertBreakdownLog(UUID id, UUID societyId, String zone, String title, String recordedBy) {
        db.update(
            SQL_INSERT_BREAKDOWN_LOG,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("ltype", OpsLogType.INCIDENT.name())
                .addValue("z", zone)
                .addValue("t", title)
                .addValue(PARAM_STATUS, ApiConstants.STATUS_OPEN)
                .addValue("by", recordedBy)
        );
    }

    public List<Map<String, Object>> findComplianceTasks(UUID societyId) {
        return db.queryList(SQL_FIND_COMPLIANCE, Map.of(PARAM_SID, societyId));
    }
}
