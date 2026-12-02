-- Society OS V3: Visitors, Gate Operations, Offline Sync, Watchlist, Parcels & Emergency Safety

CREATE TABLE IF NOT EXISTS visitor_pass (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID         NOT NULL REFERENCES society(id),
    unit_id             UUID         NOT NULL REFERENCES unit(id),
    unit_label          VARCHAR(60)  NOT NULL,
    created_by_user_id  UUID         REFERENCES user_account(id),
    visitor_name        VARCHAR(255) NOT NULL,
    visitor_phone       VARCHAR(20),
    visitor_type        VARCHAR(50)  NOT NULL DEFAULT 'GUEST',
    company_name        VARCHAR(120),
    purpose             VARCHAR(255),
    vehicle_number      VARCHAR(40),
    pass_code           VARCHAR(20)  NOT NULL,
    qr_token            VARCHAR(128) NOT NULL,
    status              VARCHAR(40)  NOT NULL DEFAULT 'EXPECTED'
                            CHECK (status IN ('EXPECTED','CHECKED_IN','CHECKED_OUT','EXPIRED','CANCELLED','DENIED')),
    valid_from          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    valid_until         TIMESTAMPTZ  NOT NULL DEFAULT (now() + interval '12 hours'),
    expected_arrival_at TIMESTAMPTZ,
    checked_in_at       TIMESTAMPTZ,
    checked_out_at      TIMESTAMPTZ,
    checked_in_gate     VARCHAR(80),
    guard_id            UUID         REFERENCES user_account(id),
    is_frequent         BOOLEAN      NOT NULL DEFAULT FALSE,
    photo_url           TEXT,
    metadata            JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, pass_code)
);
CREATE INDEX IF NOT EXISTS idx_visitor_pass_society ON visitor_pass (society_id, status, valid_until DESC);

CREATE TABLE IF NOT EXISTS gate_entry (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID         NOT NULL REFERENCES society(id),
    pass_id               UUID         REFERENCES visitor_pass(id),
    unit_id               UUID         REFERENCES unit(id),
    unit_label            VARCHAR(60)  NOT NULL,
    person_name           VARCHAR(255) NOT NULL,
    person_phone          VARCHAR(20),
    entry_type            VARCHAR(50)  NOT NULL DEFAULT 'VISITOR',
    gate_name             VARCHAR(80)  NOT NULL DEFAULT 'Main Gate',
    direction             VARCHAR(20)  NOT NULL DEFAULT 'ENTRY' CHECK (direction IN ('ENTRY','EXIT')),
    status                VARCHAR(40)  NOT NULL DEFAULT 'INSIDE',
    vehicle_number        VARCHAR(40),
    guard_user_id         UUID         REFERENCES user_account(id),
    guard_name            VARCHAR(150),
    is_unknown_visitor    BOOLEAN      NOT NULL DEFAULT FALSE,
    approval_status       VARCHAR(40)  NOT NULL DEFAULT 'APPROVED',
    approved_by_user_id   UUID         REFERENCES user_account(id),
    offline_client_id     VARCHAR(120),
    version               INTEGER      NOT NULL DEFAULT 1,
    notes                 TEXT,
    occurred_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_gate_entry_society ON gate_entry (society_id, occurred_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_gate_entry_offline_dedup ON gate_entry (society_id, offline_client_id) WHERE offline_client_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS gate_offline_sync_item (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID         NOT NULL REFERENCES society(id),
    client_event_id    VARCHAR(120) NOT NULL,
    device_id          VARCHAR(120),
    gate_name          VARCHAR(80)  NOT NULL DEFAULT 'Main Gate',
    action_type        VARCHAR(60)  NOT NULL,
    payload            JSONB        NOT NULL,
    sync_status        VARCHAR(40)  NOT NULL DEFAULT 'SYNCED'
                           CHECK (sync_status IN ('PENDING','SYNCED','CONFLICT','FAILED')),
    conflict_reason    TEXT,
    resolution         VARCHAR(40),
    server_entry_id    UUID         REFERENCES gate_entry(id),
    created_by_user_id UUID         REFERENCES user_account(id),
    created_at_client  TIMESTAMPTZ  NOT NULL,
    synced_at          TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, client_event_id)
);

CREATE TABLE IF NOT EXISTS gate_watchlist (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID         NOT NULL REFERENCES society(id),
    person_name    VARCHAR(255) NOT NULL,
    phone          VARCHAR(20),
    vehicle_number VARCHAR(40),
    reason         TEXT         NOT NULL,
    severity       VARCHAR(30)  NOT NULL DEFAULT 'HIGH',
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    added_by       UUID         REFERENCES user_account(id),
    expires_at     TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS gate_shift_handover (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID         NOT NULL REFERENCES society(id),
    gate_name             VARCHAR(80)  NOT NULL,
    outgoing_guard_id     UUID         REFERENCES user_account(id),
    outgoing_guard_name   VARCHAR(150) NOT NULL,
    incoming_guard_id     UUID         REFERENCES user_account(id),
    incoming_guard_name   VARCHAR(150) NOT NULL,
    pending_parcels_count INTEGER      NOT NULL DEFAULT 0,
    active_visitors_count INTEGER      NOT NULL DEFAULT 0,
    open_incidents_count  INTEGER      NOT NULL DEFAULT 0,
    handover_notes        TEXT,
    acknowledged          BOOLEAN      NOT NULL DEFAULT FALSE,
    acknowledged_at       TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS parcel_handover (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID         NOT NULL REFERENCES society(id),
    unit_id               UUID         NOT NULL REFERENCES unit(id),
    unit_label            VARCHAR(60)  NOT NULL,
    resident_user_id      UUID         REFERENCES user_account(id),
    carrier_name          VARCHAR(120) NOT NULL,
    tracking_number       VARCHAR(120),
    parcel_type           VARCHAR(60)  NOT NULL DEFAULT 'PACKAGE',
    description           TEXT,
    otp_code              VARCHAR(12)  NOT NULL,
    status                VARCHAR(40)  NOT NULL DEFAULT 'AT_GATE'
                              CHECK (status IN ('EXPECTED','AT_GATE','HANDED_OVER','RETURNED')),
    received_by_guard_id  UUID         REFERENCES user_account(id),
    received_at_gate      VARCHAR(80)  NOT NULL DEFAULT 'Main Gate',
    collected_by_name     VARCHAR(150),
    collected_at          TIMESTAMPTZ,
    photo_url             TEXT,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS emergency_incident (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id              UUID         NOT NULL REFERENCES society(id),
    unit_id                 UUID         REFERENCES unit(id),
    unit_label              VARCHAR(60),
    reported_by_user_id     UUID         REFERENCES user_account(id),
    reported_by_name        VARCHAR(150) NOT NULL,
    emergency_type          VARCHAR(60)  NOT NULL,
    severity                VARCHAR(30)  NOT NULL DEFAULT 'CRITICAL',
    title                   VARCHAR(255) NOT NULL,
    description             TEXT,
    location                VARCHAR(255) NOT NULL,
    status                  VARCHAR(40)  NOT NULL DEFAULT 'OPEN'
                                CHECK (status IN ('OPEN','ACKNOWLEDGED','ESCALATED','DISPATCHED','RESOLVED','FALSE_ALARM')),
    escalation_level        INTEGER      NOT NULL DEFAULT 1,
    assigned_responder_id   UUID         REFERENCES user_account(id),
    assigned_responder_name VARCHAR(150),
    acknowledged_at         TIMESTAMPTZ,
    resolved_at             TIMESTAMPTZ,
    resolution_notes        TEXT,
    false_alarm             BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS emergency_timeline_event (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id UUID         NOT NULL REFERENCES emergency_incident(id) ON DELETE CASCADE,
    society_id  UUID         NOT NULL REFERENCES society(id),
    actor_id    UUID         REFERENCES user_account(id),
    actor_name  VARCHAR(150) NOT NULL,
    event_type  VARCHAR(60)  NOT NULL,
    message     TEXT         NOT NULL,
    metadata    JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS emergency_contact (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID         NOT NULL REFERENCES society(id),
    unit_id        UUID         REFERENCES unit(id),
    user_id        UUID         REFERENCES user_account(id),
    name           VARCHAR(150) NOT NULL,
    relationship   VARCHAR(80)  NOT NULL,
    phone          VARCHAR(20)  NOT NULL,
    contact_type   VARCHAR(40)  NOT NULL DEFAULT 'PERSONAL',
    is_primary     BOOLEAN      NOT NULL DEFAULT FALSE,
    priority_order INTEGER      NOT NULL DEFAULT 1,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS emergency_volunteer (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID         NOT NULL REFERENCES society(id),
    user_id        UUID         REFERENCES user_account(id),
    name           VARCHAR(150) NOT NULL,
    phone          VARCHAR(20)  NOT NULL,
    unit_label     VARCHAR(60),
    skills         JSONB        NOT NULL DEFAULT '[]'::jsonb,
    certification  VARCHAR(150),
    available      BOOLEAN      NOT NULL DEFAULT TRUE,
    last_active_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS emergency_broadcast (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID         NOT NULL REFERENCES society(id),
    incident_id     UUID         REFERENCES emergency_incident(id),
    title           VARCHAR(255) NOT NULL,
    message         TEXT         NOT NULL,
    severity        VARCHAR(30)  NOT NULL DEFAULT 'HIGH',
    channels        JSONB        NOT NULL DEFAULT '["PUSH","SMS"]'::jsonb,
    sent_by         UUID         REFERENCES user_account(id),
    recipient_count INTEGER      NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS senior_care_profile (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id             UUID         NOT NULL REFERENCES society(id),
    unit_id                UUID         NOT NULL REFERENCES unit(id),
    user_id                UUID         REFERENCES user_account(id),
    resident_name          VARCHAR(150) NOT NULL,
    age                    INTEGER,
    medical_notes          TEXT,
    mobility_status        VARCHAR(60)  NOT NULL DEFAULT 'INDEPENDENT',
    checkin_frequency_hours INTEGER     NOT NULL DEFAULT 24,
    preferred_checkin_time VARCHAR(20)  NOT NULL DEFAULT '09:00',
    emergency_contacts     JSONB        NOT NULL DEFAULT '[]'::jsonb,
    last_checkin_at        TIMESTAMPTZ,
    missed_checkins_count  INTEGER      NOT NULL DEFAULT 0,
    status                 VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS senior_checkin (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id UUID         NOT NULL REFERENCES senior_care_profile(id) ON DELETE CASCADE,
    society_id UUID         NOT NULL REFERENCES society(id),
    status     VARCHAR(40)  NOT NULL DEFAULT 'OK',
    mood_note  TEXT,
    checked_by UUID         REFERENCES user_account(id),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS safety_drill (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID         NOT NULL REFERENCES society(id),
    title              VARCHAR(255) NOT NULL,
    drill_type         VARCHAR(60)  NOT NULL,
    scheduled_at       TIMESTAMPTZ  NOT NULL,
    status             VARCHAR(40)  NOT NULL DEFAULT 'SCHEDULED',
    participants_count INTEGER      NOT NULL DEFAULT 0,
    summary            TEXT,
    conducted_by       VARCHAR(150),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
