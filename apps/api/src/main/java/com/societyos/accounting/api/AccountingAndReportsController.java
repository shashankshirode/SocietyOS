package com.societyos.accounting.api;

import com.societyos.accounting.application.BillingOperationsService;
import com.societyos.accounting.application.LedgerPostingService;
import com.societyos.accounting.domain.AccountingEnums.TaxReturnType;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Accounting, Double-Entry GL, Reconciliation, Tax & Reports", description = "Billing cycles, payments, immutable balanced GL + reversals, bank reconciliation, GST/TDS, month-end close & Society Health Score")
public class AccountingAndReportsController {

    private final BillingOperationsService billingOperationsService;
    private final LedgerPostingService ledgerPostingService;

    public AccountingAndReportsController(
            BillingOperationsService billingOperationsService,
            LedgerPostingService ledgerPostingService) {
        this.billingOperationsService = billingOperationsService;
        this.ledgerPostingService = ledgerPostingService;
    }

    @GetMapping("/accounting/dashboard")
    @Operation(summary = "Get Treasurer dashboard KPIs")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getTreasurerDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.getTreasurerDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/charge-heads")
    @Operation(summary = "List billing charge heads")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listChargeHeads(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listChargeHeads(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/charge-heads")
    @Operation(summary = "Create billing charge head")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createChargeHead(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(billingOperationsService.createChargeHead(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/billing-cycles")
    @Operation(summary = "List billing cycles")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBillingCycles(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listBillingCycles(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/billing-cycles")
    @Operation(summary = "Create and generate draft bills for a billing cycle")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createBillingCycle(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(billingOperationsService.createBillingCycle(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/billing-cycles/{cycleId}/publish")
    @Operation(summary = "Publish billing cycle bills and post balanced double-entry GL recognition")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publishBillingCycle(
            @PathVariable String cycleId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.publishBillingCycle(cycleId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/bills", "/accounting/bills"})
    @Operation(summary = "List maintenance bills (unit-scoped for residents, society-wide for Treasurer/Admin)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBills(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listBills(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/bills/{billId}", "/accounting/bills/{billId}"})
    @Operation(summary = "Get bill detail")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getBillDetail(
            @PathVariable String billId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.getBillDetail(billId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/payments", "/accounting/payments", "/accounting/payments/manual"})
    @Operation(summary = "Record online/manual bill payment, prevent overpayment/duplicate payment, issue receipt & post balanced double-entry GL")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordPayment(
            @RequestHeader(value = ApiConstants.HEADER_IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        var outcome = billingOperationsService.recordPayment(idempotencyKey, body);
        return ResponseEntity.status(outcome.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
            .body(ApiResponse.ok(outcome.payload(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/ledger")
    @Operation(summary = "List Chart of Accounts and immutable Double-Entry Journal Transactions")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getGeneralLedger(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.getGeneralLedger(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/ledger")
    @Operation(summary = "Post a balanced immutable Double-Entry Journal Entry (SUM(debit) must equal SUM(credit))")
    public ResponseEntity<ApiResponse<Map<String, Object>>> postJournalEntry(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(ledgerPostingService.postManualJournal(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/ledger/{txId}/reverse")
    @Operation(summary = "Reverse a posted immutable ledger transaction by creating a linked offsetting reversal entry")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reverseLedgerTransaction(
            @PathVariable String txId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(ledgerPostingService.reverseLedgerTransaction(txId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/bank-statements")
    @Operation(summary = "List bank statements and reconciliation items")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBankStatements(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listBankStatements(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/bank-statements")
    @Operation(summary = "Import bank statement and run deterministic reference & amount auto-reconciliation")
    public ResponseEntity<ApiResponse<Map<String, Object>>> importBankStatement(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.importBankStatement(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/bank-statements/{statementId}/auto-match")
    @Operation(summary = "Run auto-match reconciliation against payments and ledger entries")
    public ResponseEntity<ApiResponse<Map<String, Object>>> autoMatchStatement(
            @PathVariable String statementId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.autoMatchStatement(statementId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/bank-transactions/{txnId}/match")
    @Operation(summary = "Manually match or exclude a bank statement transaction")
    public ResponseEntity<ApiResponse<Map<String, Object>>> manualMatchBankTxn(
            @PathVariable String txnId, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.manualMatchBankTxn(txnId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/tax/returns")
    @Operation(summary = "List all GST and TDS compliance returns")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTaxReturns(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listTaxReturns(null), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/tax/gst-returns")
    @Operation(summary = "List GST compliance returns")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listGstReturns(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listTaxReturns(TaxReturnType.GST), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/tax/tds-returns")
    @Operation(summary = "List TDS compliance returns")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTdsReturns(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listTaxReturns(TaxReturnType.TDS), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/tax/returns/generate")
    @Operation(summary = "Generate GST / TDS return draft from live billed taxes & vendor deductions")
    public ResponseEntity<ApiResponse<Map<String, Object>>> generateTaxReturn(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(billingOperationsService.generateTaxReturn(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/month-end-close")
    @Operation(summary = "Get accounting month-end close periods and checklists")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMonthEndClose(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listMonthEndClose(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/month-end-close/{closeId}/close")
    @Operation(summary = "Close accounting period after validating zero GL imbalance")
    public ResponseEntity<ApiResponse<Map<String, Object>>> closeMonthPeriod(
            @PathVariable String closeId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.closeMonthPeriod(closeId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/accounting/opening-balances")
    @Operation(summary = "List opening balance import batches")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listOpeningBalances(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.listOpeningBalances(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/accounting/opening-balances")
    @Operation(summary = "Import balanced opening GL balances")
    public ResponseEntity<ApiResponse<Map<String, Object>>> importOpeningBalances(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(billingOperationsService.importOpeningBalances(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/reports/health-score")
    @Operation(summary = "Compute transparent Society Health Score from live operational & financial DB metrics")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSocietyHealthScore(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(billingOperationsService.getSocietyHealthScore(), ApiConstants.extractTraceId(request)));
    }
}
