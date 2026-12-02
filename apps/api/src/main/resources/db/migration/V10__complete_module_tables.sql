-- Society OS V10: Extended domain persistence tables for complete E2E workflow coverage

CREATE TABLE IF NOT EXISTS user_app_setting (
    user_id       UUID PRIMARY KEY REFERENCES user_account(id) ON DELETE CASCADE,
    settings_json JSONB       NOT NULL DEFAULT '{}'::jsonb,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS contextual_insight_dismissal (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID         NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
    society_id   UUID         NOT NULL REFERENCES society(id) ON DELETE CASCADE,
    insight_id   VARCHAR(120) NOT NULL,
    dismissed_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (user_id, society_id, insight_id)
);

CREATE TABLE IF NOT EXISTS attendance_shift (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id           UUID         NOT NULL REFERENCES society(id),
    shift_name           VARCHAR(100) NOT NULL,
    start_time           VARCHAR(10)  NOT NULL,
    end_time             VARCHAR(10)  NOT NULL,
    grace_period_minutes INTEGER      NOT NULL DEFAULT 15,
    location             VARCHAR(120) NOT NULL DEFAULT 'Main Campus',
    weekly_off_days      JSONB        NOT NULL DEFAULT '["SUNDAY"]'::jsonb,
    status               VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    notes                TEXT,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS attendance_shift_assignment (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID        NOT NULL REFERENCES society(id),
    staff_id        UUID        NOT NULL REFERENCES staff_member(id) ON DELETE CASCADE,
    shift_id        UUID        NOT NULL REFERENCES attendance_shift(id) ON DELETE CASCADE,
    location        VARCHAR(120),
    effective_from  DATE        NOT NULL DEFAULT CURRENT_DATE,
    effective_to    DATE,
    weekly_off_days JSONB       NOT NULL DEFAULT '["SUNDAY"]'::jsonb,
    notes           TEXT,
    is_active       BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS attendance_correction_request (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id           UUID         NOT NULL REFERENCES society(id),
    request_number       VARCHAR(60)  NOT NULL,
    staff_id             UUID         NOT NULL REFERENCES staff_member(id),
    staff_name           VARCHAR(150) NOT NULL,
    staff_code           VARCHAR(60)  NOT NULL,
    attendance_date      DATE         NOT NULL,
    correction_type      VARCHAR(60)  NOT NULL DEFAULT 'MISSED_CHECKOUT',
    existing_value       VARCHAR(120),
    requested_correction VARCHAR(120) NOT NULL,
    reason               TEXT         NOT NULL,
    requested_by         VARCHAR(150) NOT NULL,
    requested_by_role    VARCHAR(60)  NOT NULL,
    status               VARCHAR(40)  NOT NULL DEFAULT 'PENDING',
    reviewed_by          VARCHAR(150),
    reviewed_at          TIMESTAMPTZ,
    rejection_reason     TEXT,
    audit_note           TEXT,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS biometric_employee_mapping (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id              UUID         NOT NULL REFERENCES society(id),
    device_id               UUID         NOT NULL REFERENCES hardware_device(id) ON DELETE CASCADE,
    staff_id                UUID         NOT NULL REFERENCES staff_member(id) ON DELETE CASCADE,
    biometric_employee_code VARCHAR(80)  NOT NULL,
    status                  VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, device_id, biometric_employee_code)
);

CREATE TABLE IF NOT EXISTS biometric_sync_error (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id    UUID         NOT NULL REFERENCES society(id),
    sync_job_id   UUID         NOT NULL REFERENCES hardware_sync_job(id) ON DELETE CASCADE,
    employee_code VARCHAR(80),
    error_code    VARCHAR(60)  NOT NULL,
    message       TEXT         NOT NULL,
    raw_payload   JSONB        NOT NULL DEFAULT '{}'::jsonb,
    status        VARCHAR(40)  NOT NULL DEFAULT 'OPEN',
    resolved_by   UUID         REFERENCES user_account(id),
    resolved_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS inter_flat_timeline_event (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    issue_id    UUID         NOT NULL REFERENCES inter_flat_issue(id) ON DELETE CASCADE,
    society_id  UUID         NOT NULL REFERENCES society(id),
    actor_name  VARCHAR(150) NOT NULL,
    actor_role  VARCHAR(60)  NOT NULL,
    event_type  VARCHAR(60)  NOT NULL,
    title       VARCHAR(255) NOT NULL,
    note        TEXT,
    metadata    JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS inter_flat_inspection (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    issue_id         UUID         NOT NULL REFERENCES inter_flat_issue(id) ON DELETE CASCADE,
    society_id       UUID         NOT NULL REFERENCES society(id),
    inspector_name   VARCHAR(150) NOT NULL DEFAULT 'Facility Supervisor',
    scheduled_at     TIMESTAMPTZ  NOT NULL DEFAULT now() + interval '1 day',
    findings         TEXT,
    recommended_fix  TEXT,
    status           VARCHAR(40)  NOT NULL DEFAULT 'SCHEDULED',
    completed_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS inter_flat_mediation (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    issue_id        UUID         NOT NULL REFERENCES inter_flat_issue(id) ON DELETE CASCADE,
    society_id      UUID         NOT NULL REFERENCES society(id),
    mediator_id     UUID         REFERENCES user_account(id),
    mediator_name   VARCHAR(150) NOT NULL DEFAULT 'Committee Mediator',
    notes_json      JSONB        NOT NULL DEFAULT '[]'::jsonb,
    status          VARCHAR(40)  NOT NULL DEFAULT 'IN_PROGRESS',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS inter_flat_resolution_proposal (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    mediation_id      UUID         NOT NULL REFERENCES inter_flat_mediation(id) ON DELETE CASCADE,
    issue_id          UUID         NOT NULL REFERENCES inter_flat_issue(id) ON DELETE CASCADE,
    society_id        UUID         NOT NULL REFERENCES society(id),
    title             VARCHAR(255) NOT NULL,
    terms             TEXT         NOT NULL,
    closure_proof_url TEXT,
    status            VARCHAR(40)  NOT NULL DEFAULT 'PROPOSED',
    decision_note     TEXT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS rule_violation (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID          NOT NULL REFERENCES society(id),
    rule_id         UUID          REFERENCES society_bylaw_rule(id),
    unit_id         UUID          REFERENCES unit(id),
    unit_label      VARCHAR(60)   NOT NULL,
    description     TEXT          NOT NULL,
    severity        VARCHAR(30)   NOT NULL DEFAULT 'MEDIUM',
    penalty_amount  NUMERIC(12,2) NOT NULL DEFAULT 0,
    status          VARCHAR(40)   NOT NULL DEFAULT 'OPEN',
    reported_by     VARCHAR(150)  NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS resident_contact_request (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID         NOT NULL REFERENCES society(id),
    sender_user_id     UUID         NOT NULL REFERENCES user_account(id),
    sender_name        VARCHAR(150) NOT NULL,
    sender_unit_label  VARCHAR(60)  NOT NULL,
    target_user_id     UUID         NOT NULL REFERENCES user_account(id),
    target_name        VARCHAR(150) NOT NULL,
    target_unit_label  VARCHAR(60)  NOT NULL,
    subject            VARCHAR(200) NOT NULL,
    message            TEXT,
    status             VARCHAR(40)  NOT NULL DEFAULT 'PENDING',
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS resident_blocked_user (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID         NOT NULL REFERENCES society(id),
    user_id           UUID         NOT NULL REFERENCES user_account(id),
    blocked_user_id   UUID         NOT NULL REFERENCES user_account(id),
    blocked_name      VARCHAR(150) NOT NULL,
    blocked_unit      VARCHAR(60),
    reason            TEXT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, user_id, blocked_user_id)
);

CREATE TABLE IF NOT EXISTS resident_moderation_report (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID         NOT NULL REFERENCES society(id),
    reporter_user_id   UUID         NOT NULL REFERENCES user_account(id),
    target_user_id     UUID         REFERENCES user_account(id),
    message_id         UUID         REFERENCES chat_message(id),
    category           VARCHAR(60)  NOT NULL DEFAULT 'SPAM',
    description        TEXT         NOT NULL,
    status             VARCHAR(40)  NOT NULL DEFAULT 'OPEN',
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS facility_inventory_tx (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID        NOT NULL REFERENCES society(id),
    item_id        UUID        NOT NULL REFERENCES inventory_item(id) ON DELETE CASCADE,
    tx_type        VARCHAR(30) NOT NULL CHECK (tx_type IN ('ISSUE','RESTOCK','ADJUSTMENT')),
    quantity       INTEGER     NOT NULL,
    actor_name     VARCHAR(150) NOT NULL,
    notes          TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS visitor_parking_pass (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID        NOT NULL REFERENCES society(id),
    unit_id        UUID        NOT NULL REFERENCES unit(id),
    unit_label     VARCHAR(60) NOT NULL,
    slot_number    VARCHAR(40),
    visitor_name   VARCHAR(150) NOT NULL,
    vehicle_number VARCHAR(40) NOT NULL,
    vehicle_type   VARCHAR(40) NOT NULL DEFAULT 'FOUR_WHEELER',
    valid_from     TIMESTAMPTZ NOT NULL DEFAULT now(),
    valid_until    TIMESTAMPTZ NOT NULL DEFAULT now() + interval '6 hours',
    status         VARCHAR(40) NOT NULL DEFAULT 'ACTIVE',
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS parking_violation (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID          NOT NULL REFERENCES society(id),
    unit_id        UUID          REFERENCES unit(id),
    unit_label     VARCHAR(60),
    vehicle_number VARCHAR(40)   NOT NULL,
    slot_number    VARCHAR(40),
    violation_type VARCHAR(80)   NOT NULL,
    fine_amount    NUMERIC(12,2) NOT NULL DEFAULT 500,
    status         VARCHAR(40)   NOT NULL DEFAULT 'OPEN',
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS vehicle_sticker (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID        NOT NULL REFERENCES society(id),
    unit_id        UUID        NOT NULL REFERENCES unit(id),
    vehicle_number VARCHAR(40) NOT NULL,
    sticker_code   VARCHAR(80) NOT NULL UNIQUE,
    rfid_epc       VARCHAR(128),
    status         VARCHAR(40) NOT NULL DEFAULT 'ACTIVE',
    issued_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS election_nomination (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID         NOT NULL REFERENCES society(id),
    election_id     UUID         NOT NULL REFERENCES election(id) ON DELETE CASCADE,
    candidate_id    UUID         NOT NULL REFERENCES user_account(id),
    candidate_name  VARCHAR(150) NOT NULL,
    unit_label      VARCHAR(60)  NOT NULL,
    position_title  VARCHAR(100) NOT NULL,
    manifesto       TEXT         NOT NULL,
    status          VARCHAR(40)  NOT NULL DEFAULT 'APPROVED',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS short_stay_registration (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id   UUID         NOT NULL REFERENCES society(id),
    unit_id      UUID         NOT NULL REFERENCES unit(id),
    guest_name   VARCHAR(150) NOT NULL,
    guest_phone  VARCHAR(20),
    purpose      VARCHAR(120) NOT NULL DEFAULT 'Family Visit',
    check_in     DATE         NOT NULL,
    check_out    DATE         NOT NULL,
    status       VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS document_access_request (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id       UUID         NOT NULL REFERENCES society(id),
    document_id      UUID         NOT NULL REFERENCES document_record(id) ON DELETE CASCADE,
    requester_user_id UUID        NOT NULL REFERENCES user_account(id),
    requester_name   VARCHAR(150) NOT NULL,
    reason           TEXT,
    status           VARCHAR(40)  NOT NULL DEFAULT 'PENDING',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO attendance_shift (id, society_id, shift_name, start_time, end_time, grace_period_minutes, location, status)
SELECT gen_random_uuid(), id, 'Morning Shift', '06:00', '14:00', 15, 'Main Gate & Campus', 'ACTIVE'
FROM society WHERE code = 'soc-palm-grove-01'
ON CONFLICT DO NOTHING;

INSERT INTO attendance_shift (id, society_id, shift_name, start_time, end_time, grace_period_minutes, location, status)
SELECT gen_random_uuid(), id, 'Evening Shift', '14:00', '22:00', 15, 'Main Gate & Clubhouse', 'ACTIVE'
FROM society WHERE code = 'soc-palm-grove-01'
ON CONFLICT DO NOTHING;
