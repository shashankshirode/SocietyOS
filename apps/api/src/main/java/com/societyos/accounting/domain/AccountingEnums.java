package com.societyos.accounting.domain;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

/**
 * Domain enums and value records for billing, double-entry general ledger,
 * bank reconciliation, statutory tax compliance, and society health scoring.
 */
public final class AccountingEnums {

    private AccountingEnums() {
    }

    public enum BillingCycleStatus {
        DRAFT,
        CALCULATED,
        PUBLISHED,
        CLOSED
    }

    public enum BillStatus {
        DRAFT,
        UNPAID,
        PARTIALLY_PAID,
        OVERDUE,
        PAID
    }

    public enum ChargeType {
        FIXED,
        VARIABLE,
        PENALTY,
        UTILITY
    }

    public enum CalculationMethod {
        FLAT_PER_UNIT,
        AREA_SQ_FT,
        METERED,
        CUSTOM
    }

    public enum LedgerTxStatus {
        POSTED,
        REVERSED
    }

    public enum LedgerReferenceType {
        BILLING_CYCLE,
        PAYMENT,
        JOURNAL,
        REVERSAL,
        OPENING_BALANCE
    }

    public enum GlAccountCode {
        CASH_IN_HAND("1010"),
        BANK_OPERATING("1020"),
        ACCOUNTS_RECEIVABLE("1100"),
        DEPOSIT_LIABILITY("2010"),
        MAINTENANCE_INCOME("4010");

        private final String code;

        GlAccountCode(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    public enum ReconciliationStatus {
        UNMATCHED,
        AUTO_MATCHED,
        MANUAL_MATCHED,
        EXCLUDED
    }

    public enum BankTxnType {
        CREDIT,
        DEBIT
    }

    public enum TaxReturnType {
        GST,
        TDS
    }

    public enum TaxReturnStatus {
        DRAFT,
        VALIDATED,
        FILED
    }

    public enum MonthCloseStatus {
        OPEN,
        CLOSED
    }

    public enum OpeningBalanceBatchStatus {
        COMMITTED,
        ROLLED_BACK
    }

    public enum ResidentBillFilter {
        ALL,
        UNPAID,
        PAID,
        OVERDUE;

        public static ResidentBillFilter fromRaw(String raw) {
            if (raw == null || raw.isBlank()) {
                return ALL;
            }
            try {
                return ResidentBillFilter.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException _) {
                return ALL;
            }
        }
    }

    public enum HealthGrade {
        EXCELLENT,
        GOOD,
        NEEDS_ATTENTION;

        public static HealthGrade fromScore(int overallScore) {
            if (overallScore >= 85) {
                return EXCELLENT;
            }
            if (overallScore >= 70) {
                return GOOD;
            }
            return NEEDS_ATTENTION;
        }
    }

    /**
     * Immutable double-entry ledger line input.
     */
    public record GlLineInput(String accountCode, BigDecimal debit, BigDecimal credit, String narration) {
        public static Optional<GlLineInput> of(String accountCode, BigDecimal debit, BigDecimal credit, String narration) {
            if (accountCode == null || accountCode.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(new GlLineInput(accountCode, debit, credit, narration));
        }
    }

    /**
     * Typed outcome for idempotent payment settlement.
     */
    public record PaymentOutcome(java.util.Map<String, Object> payload, boolean replayed) {
    }
}
