-- Society OS V7: Double-Entry Immutable General Ledger, Billing, Payments, Receipts, Bank Reconciliation, Tax & Close

CREATE TABLE IF NOT EXISTS chart_of_account (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID          NOT NULL REFERENCES society(id),
    account_code    VARCHAR(40)   NOT NULL,
    account_name    VARCHAR(200)  NOT NULL,
    account_type    VARCHAR(30)   NOT NULL CHECK (account_type IN ('ASSET','LIABILITY','EQUITY','INCOME','EXPENSE')),
    parent_code     VARCHAR(40),
    opening_balance NUMERIC(16,2) NOT NULL DEFAULT 0,
    current_balance NUMERIC(16,2) NOT NULL DEFAULT 0,
    is_system       BOOLEAN       NOT NULL DEFAULT TRUE,
    active          BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, account_code)
);

CREATE TABLE IF NOT EXISTS charge_head (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID          NOT NULL REFERENCES society(id),
    name                  VARCHAR(150)  NOT NULL,
    charge_type           VARCHAR(60)   NOT NULL DEFAULT 'FIXED',
    calculation_method    VARCHAR(60)   NOT NULL DEFAULT 'FLAT_PER_UNIT',
    default_amount        NUMERIC(14,2) NOT NULL DEFAULT 0,
    default_rate          NUMERIC(10,4),
    tax_applicable        BOOLEAN       NOT NULL DEFAULT FALSE,
    gst_rate              NUMERIC(5,2)  NOT NULL DEFAULT 0,
    sac_code              VARCHAR(20),
    gl_income_account_id  UUID          REFERENCES chart_of_account(id),
    is_active             BOOLEAN       NOT NULL DEFAULT TRUE,
    used_in_billing_cycle BOOLEAN       NOT NULL DEFAULT FALSE,
    description           TEXT,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, name)
);

CREATE TABLE IF NOT EXISTS billing_cycle (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID          NOT NULL REFERENCES society(id),
    cycle_name            VARCHAR(150)  NOT NULL,
    month                 VARCHAR(20)   NOT NULL,
    year                  INTEGER       NOT NULL,
    billing_period_start  DATE          NOT NULL,
    billing_period_end    DATE          NOT NULL,
    due_date              DATE          NOT NULL,
    status                VARCHAR(40)   NOT NULL DEFAULT 'DRAFT'
                              CHECK (status IN ('DRAFT','CALCULATED','PUBLISHED','CLOSED')),
    applicable_towers     JSONB         NOT NULL DEFAULT '["ALL"]'::jsonb,
    charge_head_ids       JSONB         NOT NULL DEFAULT '[]'::jsonb,
    include_penalties     BOOLEAN       NOT NULL DEFAULT TRUE,
    include_previous_dues BOOLEAN       NOT NULL DEFAULT TRUE,
    total_units           INTEGER       NOT NULL DEFAULT 0,
    draft_bills_count     INTEGER       NOT NULL DEFAULT 0,
    published_bills_count INTEGER       NOT NULL DEFAULT 0,
    total_amount          NUMERIC(16,2) NOT NULL DEFAULT 0,
    collected_amount      NUMERIC(16,2) NOT NULL DEFAULT 0,
    outstanding_amount    NUMERIC(16,2) NOT NULL DEFAULT 0,
    notes                 TEXT,
    created_by            VARCHAR(150)  NOT NULL,
    calculated_at         TIMESTAMPTZ,
    published_at          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS bill (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID          NOT NULL REFERENCES society(id),
    billing_cycle_id   UUID          REFERENCES billing_cycle(id),
    bill_number        VARCHAR(80)   NOT NULL,
    unit_id            UUID          NOT NULL REFERENCES unit(id),
    unit_number        VARCHAR(60)   NOT NULL,
    wing               VARCHAR(60)   NOT NULL,
    owner_name         VARCHAR(150)  NOT NULL,
    tenant_name        VARCHAR(150),
    resident_user_id   UUID          REFERENCES user_account(id),
    period_label       VARCHAR(80)   NOT NULL,
    due_date           DATE          NOT NULL,
    previous_due       NUMERIC(14,2) NOT NULL DEFAULT 0,
    current_charges    NUMERIC(14,2) NOT NULL DEFAULT 0,
    tax_amount         NUMERIC(14,2) NOT NULL DEFAULT 0,
    penalty_amount     NUMERIC(14,2) NOT NULL DEFAULT 0,
    adjustments_amount NUMERIC(14,2) NOT NULL DEFAULT 0,
    total_amount       NUMERIC(14,2) NOT NULL DEFAULT 0,
    paid_amount        NUMERIC(14,2) NOT NULL DEFAULT 0,
    balance_amount     NUMERIC(14,2) NOT NULL DEFAULT 0,
    status             VARCHAR(40)   NOT NULL DEFAULT 'DRAFT'
                           CHECK (status IN ('DRAFT','UNPAID','PARTIALLY_PAID','PAID','OVERDUE','WAIVED')),
    has_warning        BOOLEAN       NOT NULL DEFAULT FALSE,
    warning_message    TEXT,
    charge_breakup     JSONB         NOT NULL DEFAULT '[]'::jsonb,
    published_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, bill_number)
);
CREATE INDEX IF NOT EXISTS idx_bill_society_unit ON bill (society_id, unit_id, status);

CREATE TABLE IF NOT EXISTS payment_transaction (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID          NOT NULL REFERENCES society(id),
    bill_id            UUID          REFERENCES bill(id),
    unit_id            UUID          NOT NULL REFERENCES unit(id),
    unit_number        VARCHAR(60)   NOT NULL,
    wing               VARCHAR(60)   NOT NULL,
    resident_user_id   UUID          REFERENCES user_account(id),
    resident_name      VARCHAR(150)  NOT NULL,
    payment_number     VARCHAR(80)   NOT NULL,
    amount             NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    payment_mode       VARCHAR(40)   NOT NULL,
    payment_date       DATE          NOT NULL,
    reference_number   VARCHAR(120)  NOT NULL,
    bank_name          VARCHAR(120),
    cheque_number      VARCHAR(60),
    gateway_provider   VARCHAR(60),
    gateway_order_id   VARCHAR(120),
    gateway_payment_id VARCHAR(120),
    status             VARCHAR(40)   NOT NULL DEFAULT 'COMPLETED'
                           CHECK (status IN ('INITIATED','PENDING_APPROVAL','COMPLETED','FAILED','REVERSED')),
    requires_approval  BOOLEAN       NOT NULL DEFAULT FALSE,
    received_by        VARCHAR(150)  NOT NULL,
    approved_by        UUID          REFERENCES user_account(id),
    notes              TEXT,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, payment_number)
);

CREATE TABLE IF NOT EXISTS receipt (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    payment_id        UUID          NOT NULL REFERENCES payment_transaction(id),
    bill_id           UUID          REFERENCES bill(id),
    unit_id           UUID          NOT NULL REFERENCES unit(id),
    receipt_number    VARCHAR(80)   NOT NULL,
    resident_name     VARCHAR(150)  NOT NULL,
    unit_number       VARCHAR(60)   NOT NULL,
    amount            NUMERIC(14,2) NOT NULL,
    payment_mode      VARCHAR(40)   NOT NULL,
    reference_number  VARCHAR(120)  NOT NULL,
    verification_code VARCHAR(60)   NOT NULL,
    issued_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, receipt_number)
);

CREATE TABLE IF NOT EXISTS ledger_transaction (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    entry_number      VARCHAR(80)   NOT NULL,
    transaction_date  DATE          NOT NULL,
    reference_type    VARCHAR(60)   NOT NULL,
    reference_id      VARCHAR(120),
    description       TEXT          NOT NULL,
    total_debit       NUMERIC(16,2) NOT NULL CHECK (total_debit > 0),
    total_credit      NUMERIC(16,2) NOT NULL CHECK (total_credit > 0),
    status            VARCHAR(30)   NOT NULL DEFAULT 'POSTED' CHECK (status IN ('POSTED','REVERSED')),
    reversed_by_tx_id UUID          REFERENCES ledger_transaction(id),
    reverses_tx_id    UUID          REFERENCES ledger_transaction(id),
    posted_by         VARCHAR(150)  NOT NULL,
    posted_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, entry_number),
    CONSTRAINT chk_gl_balanced CHECK (total_debit = total_credit)
);

CREATE TABLE IF NOT EXISTS ledger_line (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID          NOT NULL REFERENCES ledger_transaction(id),
    society_id     UUID          NOT NULL REFERENCES society(id),
    account_id     UUID          NOT NULL REFERENCES chart_of_account(id),
    account_code   VARCHAR(40)   NOT NULL,
    account_name   VARCHAR(200)  NOT NULL,
    debit_amount   NUMERIC(16,2) NOT NULL DEFAULT 0 CHECK (debit_amount >= 0),
    credit_amount  NUMERIC(16,2) NOT NULL DEFAULT 0 CHECK (credit_amount >= 0),
    unit_id        UUID          REFERENCES unit(id),
    narration      TEXT,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_gl_line_side CHECK ((debit_amount > 0 AND credit_amount = 0) OR (credit_amount > 0 AND debit_amount = 0))
);
CREATE INDEX IF NOT EXISTS idx_ledger_line_tx ON ledger_line (transaction_id, account_id);

CREATE OR REPLACE FUNCTION enforce_immutable_ledger_tx() RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Posted ledger transactions are immutable and cannot be deleted.';
    END IF;
    IF OLD.status = 'POSTED' AND NEW.status = 'REVERSED' AND OLD.reversed_by_tx_id IS NULL AND NEW.reversed_by_tx_id IS NOT NULL THEN
        IF NEW.total_debit = OLD.total_debit AND NEW.total_credit = OLD.total_credit AND NEW.entry_number = OLD.entry_number THEN
            RETURN NEW;
        END IF;
    END IF;
    RAISE EXCEPTION 'Posted ledger transactions cannot be modified; post a reversing entry instead.';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_ledger_tx_immutable ON ledger_transaction;
CREATE TRIGGER trg_ledger_tx_immutable BEFORE UPDATE OR DELETE ON ledger_transaction
FOR EACH ROW EXECUTE FUNCTION enforce_immutable_ledger_tx();

CREATE OR REPLACE FUNCTION enforce_immutable_ledger_line() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Ledger lines are strictly immutable.';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_ledger_line_immutable ON ledger_line;
CREATE TRIGGER trg_ledger_line_immutable BEFORE UPDATE OR DELETE ON ledger_line
FOR EACH ROW EXECUTE FUNCTION enforce_immutable_ledger_line();

CREATE TABLE IF NOT EXISTS bank_statement (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID          NOT NULL REFERENCES society(id),
    bank_account_code     VARCHAR(40)   NOT NULL DEFAULT '1020',
    bank_name             VARCHAR(150)  NOT NULL,
    account_number_masked VARCHAR(40)   NOT NULL,
    period_start          DATE          NOT NULL,
    period_end            DATE          NOT NULL,
    opening_balance       NUMERIC(16,2) NOT NULL DEFAULT 0,
    closing_balance       NUMERIC(16,2) NOT NULL DEFAULT 0,
    status                VARCHAR(40)   NOT NULL DEFAULT 'IN_PROGRESS'
                              CHECK (status IN ('IMPORTED','IN_PROGRESS','COMPLETED')),
    imported_by           VARCHAR(150)  NOT NULL,
    completed_by          VARCHAR(150),
    completed_at          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS bank_transaction (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    statement_id         UUID          NOT NULL REFERENCES bank_statement(id) ON DELETE CASCADE,
    society_id           UUID          NOT NULL REFERENCES society(id),
    txn_date             DATE          NOT NULL,
    value_date           DATE,
    description          TEXT          NOT NULL,
    reference_number     VARCHAR(120),
    txn_type             VARCHAR(20)   NOT NULL CHECK (txn_type IN ('CREDIT','DEBIT')),
    amount               NUMERIC(16,2) NOT NULL CHECK (amount > 0),
    match_status         VARCHAR(30)   NOT NULL DEFAULT 'UNMATCHED'
                             CHECK (match_status IN ('UNMATCHED','AUTO_MATCHED','MANUAL_MATCHED','EXCLUDED')),
    matched_ledger_tx_id UUID          REFERENCES ledger_transaction(id),
    matched_payment_id   UUID          REFERENCES payment_transaction(id),
    match_confidence     NUMERIC(5,2)  NOT NULL DEFAULT 0,
    notes                TEXT,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS tax_compliance_return (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    tax_type          VARCHAR(20)   NOT NULL CHECK (tax_type IN ('GST','TDS')),
    period_label      VARCHAR(40)   NOT NULL,
    section_or_return VARCHAR(50)   NOT NULL,
    taxable_amount    NUMERIC(16,2) NOT NULL DEFAULT 0,
    tax_amount        NUMERIC(16,2) NOT NULL DEFAULT 0,
    cgst_amount       NUMERIC(16,2) NOT NULL DEFAULT 0,
    sgst_amount       NUMERIC(16,2) NOT NULL DEFAULT 0,
    igst_amount       NUMERIC(16,2) NOT NULL DEFAULT 0,
    tds_deducted      NUMERIC(16,2) NOT NULL DEFAULT 0,
    status            VARCHAR(30)   NOT NULL DEFAULT 'DRAFT'
                          CHECK (status IN ('DRAFT','VALIDATED','FILED')),
    filing_reference  VARCHAR(120),
    filed_at          TIMESTAMPTZ,
    payload           JSONB         NOT NULL DEFAULT '{}'::jsonb,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS month_end_close (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id             UUID          NOT NULL REFERENCES society(id),
    period_year            INTEGER       NOT NULL,
    period_month           INTEGER       NOT NULL,
    period_label           VARCHAR(60)   NOT NULL,
    status                 VARCHAR(30)   NOT NULL DEFAULT 'OPEN'
                               CHECK (status IN ('OPEN','IN_PROGRESS','CLOSED','REOPENED')),
    checklist_json         JSONB         NOT NULL DEFAULT '[]'::jsonb,
    total_debits           NUMERIC(16,2) NOT NULL DEFAULT 0,
    total_credits          NUMERIC(16,2) NOT NULL DEFAULT 0,
    unreconciled_bank_count INTEGER      NOT NULL DEFAULT 0,
    closed_by              VARCHAR(150),
    closed_at              TIMESTAMPTZ,
    reopen_reason          TEXT,
    created_at             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, period_year, period_month)
);

CREATE TABLE IF NOT EXISTS opening_balance_batch (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID          NOT NULL REFERENCES society(id),
    as_of_date     DATE          NOT NULL,
    status         VARCHAR(30)   NOT NULL DEFAULT 'COMMITTED' CHECK (status IN ('VALIDATED','COMMITTED','ROLLED_BACK')),
    records_count  INTEGER       NOT NULL DEFAULT 0,
    total_debits   NUMERIC(16,2) NOT NULL DEFAULT 0,
    total_credits  NUMERIC(16,2) NOT NULL DEFAULT 0,
    entries_json   JSONB         NOT NULL DEFAULT '[]'::jsonb,
    imported_by    VARCHAR(150)  NOT NULL,
    rolled_back_at TIMESTAMPTZ,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
