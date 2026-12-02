-- Society OS V5: Facilities, Parking, Vendors, AMC, Assets, Preventive Maintenance, Inventory, Compliance & Ops

CREATE TABLE IF NOT EXISTS facility (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    name              VARCHAR(150)  NOT NULL,
    category          VARCHAR(60)   NOT NULL,
    location          VARCHAR(150)  NOT NULL,
    description       TEXT,
    capacity          INTEGER       NOT NULL DEFAULT 20,
    hourly_rate       NUMERIC(12,2) NOT NULL DEFAULT 0,
    deposit_amount    NUMERIC(12,2) NOT NULL DEFAULT 0,
    open_time         VARCHAR(10)   NOT NULL DEFAULT '06:00',
    close_time        VARCHAR(10)   NOT NULL DEFAULT '22:00',
    requires_approval BOOLEAN       NOT NULL DEFAULT FALSE,
    max_advance_days  INTEGER       NOT NULL DEFAULT 30,
    status            VARCHAR(40)   NOT NULL DEFAULT 'AVAILABLE',
    rules_json        JSONB         NOT NULL DEFAULT '[]'::jsonb,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS facility_booking (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID          NOT NULL REFERENCES society(id),
    facility_id           UUID          NOT NULL REFERENCES facility(id),
    unit_id               UUID          NOT NULL REFERENCES unit(id),
    user_id               UUID          NOT NULL REFERENCES user_account(id),
    resident_name         VARCHAR(150)  NOT NULL,
    unit_label            VARCHAR(60)   NOT NULL,
    booking_date          DATE          NOT NULL,
    start_time            VARCHAR(10)   NOT NULL,
    end_time              VARCHAR(10)   NOT NULL,
    start_at              TIMESTAMPTZ   NOT NULL,
    end_at                TIMESTAMPTZ   NOT NULL,
    guests_count          INTEGER       NOT NULL DEFAULT 1,
    purpose               TEXT,
    total_amount          NUMERIC(12,2) NOT NULL DEFAULT 0,
    deposit_amount        NUMERIC(12,2) NOT NULL DEFAULT 0,
    payment_status        VARCHAR(40)   NOT NULL DEFAULT 'PAID',
    deposit_refund_status VARCHAR(40)   NOT NULL DEFAULT 'NONE',
    status                VARCHAR(40)   NOT NULL DEFAULT 'CONFIRMED'
                              CHECK (status IN ('PENDING','CONFIRMED','CHECKED_IN','COMPLETED','CANCELLED')),
    qr_token              VARCHAR(128)  NOT NULL,
    checked_in_at         TIMESTAMPTZ,
    checked_out_at        TIMESTAMPTZ,
    cancellation_reason   TEXT,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_facility_booking_slot ON facility_booking (society_id, facility_id, start_at, end_at, status);

CREATE TABLE IF NOT EXISTS guest_room_booking (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID          NOT NULL REFERENCES society(id),
    room_name      VARCHAR(100)  NOT NULL,
    unit_id        UUID          NOT NULL REFERENCES unit(id),
    user_id        UUID          NOT NULL REFERENCES user_account(id),
    guest_name     VARCHAR(150)  NOT NULL,
    guest_phone    VARCHAR(20),
    check_in_date  DATE          NOT NULL,
    check_out_date DATE          NOT NULL,
    total_amount   NUMERIC(12,2) NOT NULL DEFAULT 1500,
    status         VARCHAR(40)   NOT NULL DEFAULT 'CONFIRMED',
    notes          TEXT,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS parking_slot (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id           UUID          NOT NULL REFERENCES society(id),
    slot_number          VARCHAR(40)   NOT NULL,
    zone                 VARCHAR(80)   NOT NULL,
    slot_type            VARCHAR(40)   NOT NULL DEFAULT 'COVERED_CAR',
    ev_charger_available BOOLEAN       NOT NULL DEFAULT FALSE,
    assigned_unit_id     UUID          REFERENCES unit(id),
    assigned_unit_label  VARCHAR(60),
    vehicle_number       VARCHAR(40),
    status               VARCHAR(40)   NOT NULL DEFAULT 'ALLOCATED',
    monthly_fee          NUMERIC(12,2) NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, slot_number)
);

CREATE TABLE IF NOT EXISTS parking_incident (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID          NOT NULL REFERENCES society(id),
    slot_id             UUID          REFERENCES parking_slot(id),
    slot_number         VARCHAR(40),
    reported_by_user_id UUID          REFERENCES user_account(id),
    unit_label          VARCHAR(60),
    vehicle_number      VARCHAR(40),
    incident_type       VARCHAR(60)   NOT NULL,
    description         TEXT          NOT NULL,
    status              VARCHAR(40)   NOT NULL DEFAULT 'OPEN',
    penalty_amount      NUMERIC(12,2) NOT NULL DEFAULT 0,
    resolved_by         UUID          REFERENCES user_account(id),
    resolved_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS vendor (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID          NOT NULL REFERENCES society(id),
    name                VARCHAR(150)  NOT NULL,
    company_name        VARCHAR(200)  NOT NULL,
    category            VARCHAR(80)   NOT NULL,
    contact_person      VARCHAR(150),
    phone               VARCHAR(20)   NOT NULL,
    email               VARCHAR(255),
    gstin               VARCHAR(20),
    pan                 VARCHAR(20),
    bank_account_masked VARCHAR(60),
    status              VARCHAR(40)   NOT NULL DEFAULT 'ACTIVE',
    rating              NUMERIC(3,2)  NOT NULL DEFAULT 4.5,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS amc_contract (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    vendor_id         UUID          NOT NULL REFERENCES vendor(id),
    vendor_name       VARCHAR(200)  NOT NULL,
    title             VARCHAR(255)  NOT NULL,
    contract_number   VARCHAR(80)   NOT NULL,
    category          VARCHAR(80)   NOT NULL,
    start_date        DATE          NOT NULL,
    end_date          DATE          NOT NULL,
    contract_value    NUMERIC(14,2) NOT NULL DEFAULT 0,
    billing_frequency VARCHAR(40)   NOT NULL DEFAULT 'QUARTERLY',
    sla_hours         INTEGER       NOT NULL DEFAULT 4,
    status            VARCHAR(40)   NOT NULL DEFAULT 'ACTIVE',
    auto_renew        BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS asset (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID         NOT NULL REFERENCES society(id),
    asset_code        VARCHAR(60)  NOT NULL,
    name              VARCHAR(200) NOT NULL,
    category          VARCHAR(80)  NOT NULL,
    location          VARCHAR(150) NOT NULL,
    wing              VARCHAR(60),
    manufacturer      VARCHAR(120),
    model_number      VARCHAR(120),
    serial_number     VARCHAR(120),
    purchase_date     DATE,
    warranty_expiry   DATE,
    amc_contract_id   UUID         REFERENCES amc_contract(id),
    health_score      INTEGER      NOT NULL DEFAULT 92,
    status            VARCHAR(40)  NOT NULL DEFAULT 'OPERATIONAL',
    next_service_date DATE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, asset_code)
);

CREATE TABLE IF NOT EXISTS preventive_schedule (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID         NOT NULL REFERENCES society(id),
    asset_id          UUID         REFERENCES asset(id),
    title             VARCHAR(255) NOT NULL,
    frequency         VARCHAR(40)  NOT NULL DEFAULT 'MONTHLY',
    checklist_json    JSONB        NOT NULL DEFAULT '[]'::jsonb,
    assigned_role     VARCHAR(60)  NOT NULL DEFAULT 'FACILITY_MANAGER',
    next_due_date     DATE         NOT NULL,
    last_completed_at TIMESTAMPTZ,
    status            VARCHAR(40)  NOT NULL DEFAULT 'SCHEDULED',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS work_order (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID          NOT NULL REFERENCES society(id),
    work_order_number  VARCHAR(60)   NOT NULL,
    asset_id           UUID          REFERENCES asset(id),
    complaint_id       UUID          REFERENCES complaint(id),
    vendor_id          UUID          REFERENCES vendor(id),
    title              VARCHAR(255)  NOT NULL,
    description        TEXT,
    category           VARCHAR(80)   NOT NULL,
    priority           VARCHAR(30)   NOT NULL DEFAULT 'MEDIUM',
    status             VARCHAR(40)   NOT NULL DEFAULT 'OPEN',
    assigned_to        VARCHAR(150),
    estimated_cost     NUMERIC(14,2) NOT NULL DEFAULT 0,
    actual_cost        NUMERIC(14,2) NOT NULL DEFAULT 0,
    due_date           DATE,
    completed_at       TIMESTAMPTZ,
    checklist_json     JSONB         NOT NULL DEFAULT '[]'::jsonb,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, work_order_number)
);

CREATE TABLE IF NOT EXISTS inventory_item (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID          NOT NULL REFERENCES society(id),
    sku             VARCHAR(60)   NOT NULL,
    name            VARCHAR(200)  NOT NULL,
    category        VARCHAR(80)   NOT NULL,
    unit_of_measure VARCHAR(40)   NOT NULL DEFAULT 'UNITS',
    current_stock   INTEGER       NOT NULL DEFAULT 0,
    reorder_level   INTEGER       NOT NULL DEFAULT 5,
    unit_cost       NUMERIC(12,2) NOT NULL DEFAULT 0,
    location        VARCHAR(120),
    status          VARCHAR(40)   NOT NULL DEFAULT 'IN_STOCK',
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, sku)
);

CREATE TABLE IF NOT EXISTS purchase_request (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id             UUID          NOT NULL REFERENCES society(id),
    request_number         VARCHAR(60)   NOT NULL,
    title                  VARCHAR(255)  NOT NULL,
    category               VARCHAR(80)   NOT NULL,
    requested_by           VARCHAR(150)  NOT NULL,
    vendor_id              UUID          REFERENCES vendor(id),
    items_json             JSONB         NOT NULL DEFAULT '[]'::jsonb,
    total_estimated_amount NUMERIC(14,2) NOT NULL DEFAULT 0,
    status                 VARCHAR(40)   NOT NULL DEFAULT 'PENDING_APPROVAL',
    approved_by            UUID          REFERENCES user_account(id),
    approved_at            TIMESTAMPTZ,
    created_at             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, request_number)
);

CREATE TABLE IF NOT EXISTS compliance_task (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id           UUID         NOT NULL REFERENCES society(id),
    title                VARCHAR(255) NOT NULL,
    category             VARCHAR(80)  NOT NULL,
    authority            VARCHAR(150) NOT NULL,
    frequency            VARCHAR(40)  NOT NULL DEFAULT 'ANNUAL',
    due_date             DATE         NOT NULL,
    completed_at         TIMESTAMPTZ,
    status               VARCHAR(40)  NOT NULL DEFAULT 'DUE_SOON',
    evidence_document_id UUID         REFERENCES document_record(id),
    assigned_to          VARCHAR(150),
    penalty_risk         VARCHAR(150),
    notes                TEXT,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS facility_ops_log (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id    UUID         NOT NULL REFERENCES society(id),
    log_type      VARCHAR(40)  NOT NULL CHECK (log_type IN ('HOUSEKEEPING','WASTE','LIFT','FIRE','WATER','GENERATOR','INCIDENT')),
    zone          VARCHAR(120) NOT NULL,
    title         VARCHAR(255) NOT NULL,
    status        VARCHAR(40)  NOT NULL DEFAULT 'NORMAL',
    readings_json JSONB        NOT NULL DEFAULT '{}'::jsonb,
    recorded_by   VARCHAR(150) NOT NULL,
    recorded_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
