package com.societyos.accounting.application;

import com.societyos.accounting.domain.AccountingEnums.GlLineInput;
import com.societyos.accounting.domain.AccountingEnums.LedgerReferenceType;
import com.societyos.accounting.domain.AccountingEnums.LedgerTxStatus;
import com.societyos.accounting.infrastructure.LedgerRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Core General Ledger journal engine enforcing double-entry invariants ({@code SUM(debit) == SUM(credit) > 0}),
 * deterministic lock ordering on Chart of Accounts balances, and immutable reversals.
 */
@Service
public class LedgerPostingService {

    private static final String KEY_DEBIT = "debit";
    private static final String KEY_CREDIT = "credit";
    private static final String KEY_ACCOUNT_CODE = "accountCode";
    private static final String KEY_NARRATION = "narration";
    private static final String SYSTEM_ACTOR = "System";

    private final LedgerRepository ledgerRepository;
    private final AuditService auditService;

    public LedgerPostingService(LedgerRepository ledgerRepository, AuditService auditService) {
        this.ledgerRepository = ledgerRepository;
        this.auditService = auditService;
    }

    /**
     * Participates in an existing caller financial transaction ({@link Propagation#MANDATORY})
     * so bill recognition, payment settlement, and GL postings commit or roll back atomically.
     */
    @Transactional(propagation = Propagation.MANDATORY, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> postBalancedEntry(
            UUID societyId,
            LedgerReferenceType refType,
            String refId,
            String description,
            List<GlLineInput> lines,
            UUID reversesTxId) {
        return postBalancedEntry(societyId, refType.name(), refId, description, lines, reversesTxId);
    }

    @Transactional(propagation = Propagation.MANDATORY, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> postBalancedEntry(
            UUID societyId,
            String refType,
            String refId,
            String description,
            List<GlLineInput> lines,
            UUID reversesTxId) {
        if (lines == null || lines.isEmpty()) {
            throw SocietyOsException.of(ErrorCode.EMPTY_LEDGER_ENTRY, "At least two balanced ledger lines are required");
        }
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;
        for (var line : lines) {
            totalDebit = totalDebit.add(line.debit());
            totalCredit = totalCredit.add(line.credit());
        }
        if (totalDebit.compareTo(BigDecimal.ZERO) <= 0 || totalDebit.compareTo(totalCredit) != 0) {
            throw SocietyOsException.of(
                ErrorCode.UNBALANCED_LEDGER_ENTRY,
                "Double-entry invariant violated: total debit (" + totalDebit + ") must equal total credit (" + totalCredit + ")"
            );
        }

        Map<String, Map<String, Object>> accountsByCode = ledgerRepository.lockAccountsByCode(societyId);
        UUID txId = UUID.randomUUID();
        String entryNumber = CodeGenerator.nextReference(CodeGenerator.CodePrefix.JV);
        ActorPrincipal actor = TenantContext.getCurrentActor();
        ledgerRepository.insertLedgerHeader(
            txId,
            societyId,
            entryNumber,
            LocalDate.now(),
            refType,
            refId,
            description,
            totalDebit,
            totalCredit,
            reversesTxId,
            actor != null ? actor.fullName() : SYSTEM_ACTOR
        );

        for (var line : lines) {
            Map<String, Object> accRow = accountsByCode.get(line.accountCode());
            if (accRow == null) {
                throw SocietyOsException.of(ErrorCode.ACCOUNT_NOT_FOUND, "Chart of account code not found: " + line.accountCode());
            }
            ledgerRepository.insertLedgerLineAndAdjustAccount(
                txId,
                societyId,
                accRow.get(ApiConstants.KEY_ID),
                line.accountCode(),
                DbSupport.str(accRow.get("account_name")),
                line.debit(),
                line.credit(),
                line.narration()
            );
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put(ApiConstants.KEY_ID, txId.toString());
        result.put("entryNumber", entryNumber);
        result.put("totalDebit", totalDebit);
        result.put("totalCredit", totalCredit);
        result.put(ApiConstants.KEY_STATUS, LedgerTxStatus.POSTED.name());
        return result;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> postManualJournal(Map<String, Object> body) {
        TenantContext.requireAnyRole(
            ApiConstants.ROLE_TREASURER, ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SUPER_ADMIN
        );
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        List<GlLineInput> lines = DbSupport.toMapList(payload.get("lines")).stream()
            .map(l -> new GlLineInput(
                DbSupport.str(l.get(KEY_ACCOUNT_CODE)),
                DbSupport.dec(l.get(KEY_DEBIT)),
                DbSupport.dec(l.get(KEY_CREDIT)),
                DbSupport.str(l.get(KEY_NARRATION))
            ))
            .toList();
        String desc = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_DESCRIPTION), "Manual Journal Entry");
        return postBalancedEntry(
            sid,
            DbSupport.strOrDefault(payload.get("referenceType"), LedgerReferenceType.JOURNAL.name()),
            DbSupport.str(payload.get("referenceId")),
            desc,
            lines,
            null
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> reverseLedgerTransaction(String txId, Map<String, Object> body) {
        TenantContext.requireAnyRole(
            ApiConstants.ROLE_TREASURER, ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SUPER_ADMIN
        );
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID origId = DbSupport.requireUuid(txId, "txId");

        var orig = ledgerRepository.lockTransactionForReversal(sid, origId);
        if (LedgerTxStatus.REVERSED.name().equals(orig.get(ApiConstants.KEY_STATUS))) {
            throw SocietyOsException.conflict("Ledger transaction is already reversed");
        }
        String entryNum = DbSupport.str(orig.get("entry_number"));
        var reversedLines = ledgerRepository.findTransactionLines(origId).stream()
            .map(l -> new GlLineInput(
                DbSupport.str(l.get("account_code")),
                DbSupport.dec(l.get("credit_amount")),
                DbSupport.dec(l.get("debit_amount")),
                "Reversal of " + entryNum
            ))
            .toList();

        String reason = DbSupport.strOrDefault(DbSupport.safeBody(body).get(ApiConstants.KEY_REASON), "Correction reversal");
        Map<String, Object> reversalTx = postBalancedEntry(
            sid, LedgerReferenceType.REVERSAL, origId.toString(), "Reversal of " + entryNum + ": " + reason, reversedLines, origId
        );
        UUID revId = DbSupport.requireUuid(DbSupport.str(reversalTx.get(ApiConstants.KEY_ID)), "reversalTxId");
        ledgerRepository.markTransactionReversed(sid, origId, revId);
        auditService.record(
            sid, AuditAction.LEDGER_REVERSED, AuditResourceType.LEDGER_TRANSACTION, origId.toString(),
            "Reversed entry by " + actor.fullName(), Map.of("reversalId", revId.toString())
        );
        return reversalTx;
    }
}
