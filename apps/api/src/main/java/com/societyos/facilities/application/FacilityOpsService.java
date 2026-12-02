package com.societyos.facilities.application;

import com.societyos.facilities.domain.FacilityEnums.AmcStatus;
import com.societyos.facilities.domain.FacilityEnums.InventoryTxType;
import com.societyos.facilities.domain.FacilityEnums.OpsLogType;
import com.societyos.facilities.domain.FacilityEnums.WorkOrderPriority;
import com.societyos.facilities.domain.FacilityEnums.WorkOrderStatus;
import com.societyos.facilities.infrastructure.FacilityOpsRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for vendors, AMC contracts, assets, work orders,
 * facility inventory, purchase requests, operational logs, and compliance tasks.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class FacilityOpsService {

    private static final String KEY_OPEN_WORK_ORDERS = "openWorkOrders";
    private static final String KEY_EXPIRY = "2027-03-31";
    private static final String KEY_ZONE = "zone";
    private static final String PARAM_VENDOR_ID = "vendorId";

    private final FacilityOpsRepository repository;

    public FacilityOpsService(FacilityOpsRepository repository) {
        this.repository = repository;
    }

    public Map<String, Object> getFacilityOpsDashboard() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        Map<String, Object> kpis = repository.computeFacilityOpsDashboardKpis(TenantContext.requireSocietyId());
        return Map.of(
            KEY_OPEN_WORK_ORDERS, DbSupport.longVal(kpis.get("open_wo"), 0L),
            "totalAssets", DbSupport.longVal(kpis.get("assets"), 0L),
            "activeVendors", DbSupport.longVal(kpis.get("vendors"), 0L),
            "pendingPurchaseRequests", DbSupport.longVal(kpis.get("pending_pr"), 0L),
            "openComplaints", DbSupport.longVal(kpis.get("open_complaints"), 0L)
        );
    }

    public Map<String, Object> getFacilityOperationsHome() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        Map<String, Object> kpis = repository.computeFacilityManagerHomeKpis(TenantContext.requireSocietyId());
        return Map.of(
            KEY_OPEN_WORK_ORDERS, DbSupport.longVal(kpis.get("open_wo"), 0L),
            "amcRenewalsDue", DbSupport.longVal(kpis.get("amc_due"), 0L),
            "activeBreakdowns", DbSupport.longVal(kpis.get("breakdowns"), 0L),
            "expiringComplianceCount", DbSupport.longVal(kpis.get("compliance_exp"), 0L),
            "lowInventoryCount", DbSupport.longVal(kpis.get("low_inv"), 0L)
        );
    }

    public List<Map<String, Object>> listVendors() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findVendors(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getVendor(String vendorId) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        return repository.findVendorOrThrow(DbSupport.requireUuid(vendorId, PARAM_VENDOR_ID), sid);
    }

    public List<Map<String, Object>> getVendorDocs(String vendorId) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return List.of(Map.of(PARAM_VENDOR_ID, vendorId, "docType", "GST_CERTIFICATE", "verified", true, "expiresOn", KEY_EXPIRY));
    }

    public Map<String, Object> getVendorScorecard(String vendorId) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return Map.of(PARAM_VENDOR_ID, vendorId, "slaCompliancePercent", 96, "avgResolutionHours", 3.4, "rating", 4.7);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createVendor(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String name = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "Service Vendor");
        return repository.insertVendor(
            id,
            sid,
            name,
            DbSupport.strOrDefault(payload.get("companyName"), name),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "GENERAL"),
            DbSupport.strOrDefault(payload.get("contactPerson"), "Coordinator"),
            DbSupport.strOrDefault(payload.get("phone"), "+919000011122"),
            DbSupport.str(payload.get("email")),
            DbSupport.str(payload.get("gstin"))
        );
    }

    public List<Map<String, Object>> listAmcs() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findAmcContracts(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getAmc(String id) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findAmcOrThrow(DbSupport.requireUuid(id, ApiConstants.KEY_ID), TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> listAmcReminders(String scope) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        boolean dueOnly = scope != null && (scope.equalsIgnoreCase("due") || scope.equalsIgnoreCase("due-soon") || scope.equalsIgnoreCase("expiring"));
        return repository.findAmcReminders(TenantContext.requireSocietyId(), dueOnly);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateAmcRenewal(String id, AmcStatus targetStatus) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID amcId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        return repository.updateAmcStatus(amcId, sid, targetStatus);
    }

    public List<Map<String, Object>> listAssets() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findAssets(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getAsset(String id) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findAssetOrThrow(DbSupport.requireUuid(id, ApiConstants.KEY_ID), TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> getAssetDocs(String id) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return List.of(Map.of("assetId", id, "docType", "SAFETY_CERTIFICATE", "validTill", KEY_EXPIRY));
    }

    public List<Map<String, Object>> listPreventiveSchedules() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findPreventiveSchedules(TenantContext.requireSocietyId());
    }

    public List<Map<String, Object>> listWorkOrders() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findWorkOrders(TenantContext.requireSocietyId());
    }

    public Map<String, Object> getWorkOrder(String id) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findWorkOrderOrThrow(DbSupport.requireUuid(id, ApiConstants.KEY_ID), TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createWorkOrder(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String woNo = CodeGenerator.nextReference(CodeGenerator.CodePrefix.WO);
        WorkOrderPriority priority = DbSupport.enumOrDefault(payload.get("priority"), WorkOrderPriority.class, WorkOrderPriority.MEDIUM);
        return repository.insertWorkOrder(
            id,
            sid,
            woNo,
            DbSupport.tryParseUuid(DbSupport.str(payload.get("assetId"))),
            DbSupport.tryParseUuid(DbSupport.str(payload.get("complaintId"))),
            DbSupport.tryParseUuid(DbSupport.str(payload.get(PARAM_VENDOR_ID))),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Maintenance Work Order"),
            DbSupport.str(payload.get(ApiConstants.KEY_DESCRIPTION)),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "GENERAL"),
            priority,
            DbSupport.strOrDefault(payload.get("assignedTo"), "Maintenance Technician"),
            DbSupport.dec(payload.get("estimatedCost"))
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateWorkOrder(String woId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(woId, "woId");
        Map<String, Object> payload = DbSupport.safeBody(body);
        WorkOrderStatus status = DbSupport.enumOrDefault(payload.get(ApiConstants.KEY_STATUS), WorkOrderStatus.class, WorkOrderStatus.COMPLETED);
        BigDecimal actualCost = payload.get("actualCost") != null ? DbSupport.dec(payload.get("actualCost")) : null;
        return repository.updateWorkOrder(id, sid, status, actualCost);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> transitionWorkOrder(String id, WorkOrderStatus targetStatus) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID woId = DbSupport.requireUuid(id, ApiConstants.KEY_ID);
        return repository.transitionWorkOrder(woId, sid, targetStatus);
    }

    public List<Map<String, Object>> listInventory() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findInventoryItems(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> recordInventoryTx(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID itemId = DbSupport.requireUuid(DbSupport.str(payload.get("itemId")), "itemId");
        InventoryTxType txType = DbSupport.enumOrDefault(payload.get("txType"), InventoryTxType.class, InventoryTxType.ISSUE);
        int qty = DbSupport.intVal(payload.get("quantity"), 1);
        if (qty <= 0) {
            throw SocietyOsException.of(ErrorCode.INVALID_QUANTITY, "Quantity must be greater than zero");
        }
        int delta = txType == InventoryTxType.RESTOCK ? qty : -qty;
        UUID txId = UUID.randomUUID();
        repository.adjustInventoryStockAndInsertTx(
            txId, sid, itemId, txType, qty, delta, actor.fullName(), DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
        return Map.of(ApiConstants.KEY_ID, txId.toString(), "txType", txType.name(), "quantity", qty);
    }

    public List<Map<String, Object>> listPurchaseRequests() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findPurchaseRequests(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createPurchaseRequest(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String prNo = CodeGenerator.nextReference(CodeGenerator.CodePrefix.PR);
        return repository.insertPurchaseRequest(
            id,
            sid,
            prNo,
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Material Purchase Request"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_CATEGORY), "CONSUMABLES"),
            actor.fullName(),
            payload.getOrDefault("items", List.of()),
            DbSupport.dec(payload.get("totalEstimatedAmount"))
        );
    }

    public List<Map<String, Object>> listOpsLogs(int limit) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findOpsLogs(TenantContext.requireSocietyId(), limit);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> recordOpsLog(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        OpsLogType logType = DbSupport.enumOrDefault(payload.get("logType"), OpsLogType.class, OpsLogType.HOUSEKEEPING);
        return repository.insertOpsLog(
            id,
            sid,
            logType,
            DbSupport.strOrDefault(payload.get(KEY_ZONE), "Campus Common"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Daily Inspection"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_STATUS), "NORMAL"),
            payload.getOrDefault("readings", Map.of()),
            actor.fullName()
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> reportBreakdown(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        repository.insertBreakdownLog(
            id,
            sid,
            DbSupport.strOrDefault(payload.get(KEY_ZONE), "Tower Plant"),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_TITLE), "Equipment Breakdown"),
            actor.fullName()
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_OPEN);
    }

    public List<Map<String, Object>> listComplianceExpiry() {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return repository.findComplianceTasks(TenantContext.requireSocietyId());
    }
}
