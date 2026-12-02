package com.societyos.accounting.api;

import com.societyos.accounting.application.ResidentBillingService;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Resident Billing & Treasurer Extensions", description = "Resident billing summary/bills/ledger, draft bills, unit ledger, defaulters & opening balance imports")
public class ResidentAndTreasurerBillingExtensionController {

    private final ResidentBillingService residentBillingService;

    public ResidentAndTreasurerBillingExtensionController(ResidentBillingService residentBillingService) {
        this.residentBillingService = residentBillingService;
    }

    @GetMapping("/resident/billing/summary")
    @Operation(summary = "Get resident billing summary matching ResidentBillingSummary DTO")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getResidentBillingSummary(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.getResidentBillingSummary(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/billing/bills")
    @Operation(summary = "List paginated resident bills matching ResidentBillListPageDto")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getResidentBills(
            @RequestParam(defaultValue = "all") String filter,
            @RequestParam(defaultValue = "25") int pageSize,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.getResidentBills(filter, pageSize), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/billing/bills/{billId}")
    @Operation(summary = "Get resident bill detail matching BillDto decoder")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getResidentBillDetail(
            @PathVariable String billId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.getResidentBillDetail(billId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/billing/bills/{billId}/line-items")
    @Operation(summary = "Get bill charge line items")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getBillLineItems(
            @PathVariable String billId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.getBillLineItems(billId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident/billing/ledger")
    @Operation(summary = "Get resident flat billing ledger entries")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getResidentLedger(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.getResidentLedger(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/resident/billing/payments/mock-confirm", "/payments/orders"})
    @Operation(summary = "Confirm resident payment and issue receipt")
    public ResponseEntity<ApiResponse<Map<String, Object>>> confirmPaymentOrder(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.confirmPaymentOrder(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/bills/{billId}/receipt", "/payments/receipts/{receiptId}", "/payments/{paymentId}"})
    @Operation(summary = "Fetch payment or bill receipt detail")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getReceipt(
            @PathVariable(required = false) String billId,
            @PathVariable(required = false) String receiptId,
            @PathVariable(required = false) String paymentId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
            residentBillingService.getReceipt(billId, receiptId, paymentId),
            ApiConstants.extractTraceId(request)
        ));
    }

    @GetMapping("/accounting/billing-cycles/{cycleId}/draft-bills")
    @Operation(summary = "List bills under a billing cycle")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDraftBills(
            @PathVariable String cycleId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.getDraftBills(cycleId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/units/{unitId}/ledger")
    @Operation(summary = "Get flat ledger summary and transactions for Treasurer")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFlatLedger(
            @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.getFlatLedger(unitId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/payments/manual-entry")
    @Operation(summary = "Record manual cheque/NEFT/cash payment entry")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordManualPaymentEntry(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(residentBillingService.recordManualPaymentEntry(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/defaulters")
    @Operation(summary = "List units with overdue/unpaid maintenance dues")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDefaulters(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.listDefaulters(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/accounting/opening-balances/import", "/accounting/imports/commit"})
    @Operation(summary = "Commit opening balance or migration import batch")
    public ResponseEntity<ApiResponse<Map<String, Object>>> commitImport(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(residentBillingService.commitImport(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/accounting/opening-balances/rollback", "/accounting/imports/rollback"})
    @Operation(summary = "Rollback opening balance or import batch")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rollbackImport(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(residentBillingService.rollbackImport(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/migration/check/{entityType}/{field}")
    @Operation(summary = "Validate migration field uniqueness")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkMigrationField(
            @PathVariable String entityType,
            @PathVariable String field,
            @RequestParam(required = false) String value,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
            residentBillingService.checkMigrationField(entityType, field, value),
            ApiConstants.extractTraceId(request)
        ));
    }
}
