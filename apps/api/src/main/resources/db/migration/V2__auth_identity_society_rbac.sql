-- Society OS V2: Identity, Auth, Hierarchy, Units, Multi-Home Access, Approvals & Immutable Audit

ALTER TABLE society ADD COLUMN IF NOT EXISTS code VARCHAR(100);
CREATE UNIQUE INDEX IF NOT EXISTS idx_society_code ON society (code) WHERE code IS NOT NULL;

UPDATE society SET code = slug WHERE code IS NULL;

CREATE TABLE IF NOT EXISTS user_account (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code              VARCHAR(100) UNIQUE,
    person_id         UUID         REFERENCES person(id),
    phone_e164        VARCHAR(20)  NOT NULL UNIQUE,
    email             VARCHAR(255),
    password_hash     TEXT,
    is_platform_admin BOOLEAN      NOT NULL DEFAULT FALSE,
    is_verified       BOOLEAN      NOT NULL DEFAULT TRUE,
    status            VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE'
                          CHECK (status IN ('ACTIVE','SUSPENDED','PENDING','ARCHIVED')),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS otp_challenge (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    mobile_number  VARCHAR(20)  NOT NULL,
    otp_hash       VARCHAR(128) NOT NULL,
    purpose        VARCHAR(40)  NOT NULL DEFAULT 'LOGIN',
    attempt_count  INTEGER      NOT NULL DEFAULT 0,
    max_attempts   INTEGER      NOT NULL DEFAULT 5,
    expires_at     TIMESTAMPTZ  NOT NULL,
    verified_at    TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_otp_mobile ON otp_challenge (mobile_number, created_at DESC);

CREATE TABLE IF NOT EXISTS user_session (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID         NOT NULL REFERENCES user_account(id),
    society_id         UUID         REFERENCES society(id),
    unit_id            UUID,
    active_role        VARCHAR(60)  NOT NULL,
    refresh_token_hash VARCHAR(128) NOT NULL,
    device_info        VARCHAR(255),
    expires_at         TIMESTAMPTZ  NOT NULL,
    revoked_at         TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_user_session_user ON user_session (user_id, revoked_at);

CREATE TABLE IF NOT EXISTS society_node (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID         NOT NULL REFERENCES society(id),
    parent_node_id UUID         REFERENCES society_node(id),
    node_type      VARCHAR(40)  NOT NULL CHECK (node_type IN ('SOCIETY','PHASE','SECTOR','TOWER','BLOCK','WING','FLOOR','ZONE')),
    name           VARCHAR(150) NOT NULL,
    code           VARCHAR(80)  NOT NULL,
    sort_order     INTEGER      NOT NULL DEFAULT 0,
    metadata       JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, code)
);

CREATE TABLE IF NOT EXISTS unit (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID          NOT NULL REFERENCES society(id),
    node_id            UUID          REFERENCES society_node(id),
    code               VARCHAR(80),
    unit_number        VARCHAR(60)   NOT NULL,
    wing               VARCHAR(60)   NOT NULL DEFAULT 'A',
    floor              INTEGER       NOT NULL DEFAULT 1,
    unit_type          VARCHAR(40)   NOT NULL DEFAULT '2BHK',
    area_sq_ft         INTEGER       NOT NULL DEFAULT 1150,
    occupancy_status   VARCHAR(40)   NOT NULL DEFAULT 'OWNER_OCCUPIED',
    dues_status        VARCHAR(40)   NOT NULL DEFAULT 'CLEAR',
    outstanding_amount NUMERIC(14,2) NOT NULL DEFAULT 0,
    parking_count      INTEGER       NOT NULL DEFAULT 1,
    kyc_status         VARCHAR(40)   NOT NULL DEFAULT 'VERIFIED',
    document_status    VARCHAR(40)   NOT NULL DEFAULT 'COMPLETE',
    owner_person_id    UUID          REFERENCES person(id),
    tenant_person_id   UUID          REFERENCES person(id),
    owner_name         VARCHAR(255),
    tenant_name        VARCHAR(255),
    maintenance_amount NUMERIC(14,2) NOT NULL DEFAULT 4500,
    metadata           JSONB         NOT NULL DEFAULT '{}'::jsonb,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (society_id, unit_number)
);
CREATE INDEX IF NOT EXISTS idx_unit_society ON unit (society_id, wing, floor);

CREATE TABLE IF NOT EXISTS society_membership (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID         NOT NULL REFERENCES user_account(id),
    person_id          UUID         REFERENCES person(id),
    society_id         UUID         NOT NULL REFERENCES society(id),
    unit_id            UUID         REFERENCES unit(id),
    role               VARCHAR(60)  NOT NULL,
    is_household_admin BOOLEAN      NOT NULL DEFAULT FALSE,
    status             VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE'
                           CHECK (status IN ('ACTIVE','PENDING','SUSPENDED','REVOKED','ARCHIVED')),
    permissions_json   JSONB        NOT NULL DEFAULT '{}'::jsonb,
    gate_name          VARCHAR(100),
    shift_label        VARCHAR(100),
    verified_at        TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (user_id, society_id, unit_id, role)
);
CREATE INDEX IF NOT EXISTS idx_membership_society_user ON society_membership (society_id, user_id, status);

CREATE TABLE IF NOT EXISTS unit_occupancy (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id              UUID         NOT NULL REFERENCES society(id),
    unit_id                 UUID         NOT NULL REFERENCES unit(id),
    person_id               UUID         REFERENCES person(id),
    user_id                 UUID         REFERENCES user_account(id),
    occupancy_type          VARCHAR(40)  NOT NULL CHECK (occupancy_type IN ('OWNER','TENANT','FAMILY_MEMBER','NOMINEE')),
    role                    VARCHAR(60)  NOT NULL,
    status                  VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE'
                                CHECK (status IN ('ACTIVE','UPCOMING','MOVED_OUT','REVOKED')),
    is_household_admin      BOOLEAN      NOT NULL DEFAULT FALSE,
    move_in_date            DATE,
    move_out_date           DATE,
    lease_end_date          DATE,
    kyc_verified            BOOLEAN      NOT NULL DEFAULT FALSE,
    emergency_contact_phone VARCHAR(20),
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_occupancy_unit ON unit_occupancy (society_id, unit_id, status);

CREATE TABLE IF NOT EXISTS family_member (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id           UUID         NOT NULL REFERENCES society(id),
    unit_id              UUID         NOT NULL REFERENCES unit(id),
    user_id              UUID         REFERENCES user_account(id),
    name                 VARCHAR(255) NOT NULL,
    relation             VARCHAR(80)  NOT NULL,
    phone                VARCHAR(20),
    email                VARCHAR(255),
    age_group            VARCHAR(40)  NOT NULL DEFAULT 'ADULT',
    can_approve_visitors BOOLEAN      NOT NULL DEFAULT TRUE,
    can_book_facilities  BOOLEAN      NOT NULL DEFAULT TRUE,
    can_view_bills       BOOLEAN      NOT NULL DEFAULT FALSE,
    can_raise_complaints BOOLEAN      NOT NULL DEFAULT TRUE,
    status               VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS vehicle (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID         NOT NULL REFERENCES society(id),
    unit_id             UUID         NOT NULL REFERENCES unit(id),
    owner_user_id       UUID         REFERENCES user_account(id),
    registration_number VARCHAR(40)  NOT NULL,
    vehicle_type        VARCHAR(30)  NOT NULL,
    make_model          VARCHAR(120) NOT NULL,
    color               VARCHAR(40),
    rfid_tag            VARCHAR(80),
    sticker_number      VARCHAR(60),
    ev_compatible       BOOLEAN      NOT NULL DEFAULT FALSE,
    status              VARCHAR(30)  NOT NULL DEFAULT 'ACTIVE',
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, registration_number)
);

CREATE TABLE IF NOT EXISTS residence_access_request (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID         NOT NULL REFERENCES user_account(id),
    society_id       UUID         NOT NULL REFERENCES society(id),
    unit_id          UUID         REFERENCES unit(id),
    requested_role   VARCHAR(60)  NOT NULL,
    occupancy_status VARCHAR(40)  NOT NULL DEFAULT 'OWNER',
    unit_label       VARCHAR(60)  NOT NULL,
    tower_name       VARCHAR(80),
    document_refs    JSONB        NOT NULL DEFAULT '[]'::jsonb,
    notes            TEXT,
    status           VARCHAR(40)  NOT NULL DEFAULT 'PENDING'
                         CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    reviewed_by      UUID         REFERENCES user_account(id),
    reviewed_at      TIMESTAMPTZ,
    rejection_reason TEXT,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS resident_privacy_setting (
    id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                   UUID        NOT NULL REFERENCES user_account(id),
    society_id                UUID        NOT NULL REFERENCES society(id),
    unit_id                   UUID        REFERENCES unit(id),
    directory_visible         BOOLEAN     NOT NULL DEFAULT TRUE,
    share_phone               BOOLEAN     NOT NULL DEFAULT FALSE,
    share_email               BOOLEAN     NOT NULL DEFAULT FALSE,
    share_vehicle             BOOLEAN     NOT NULL DEFAULT FALSE,
    allow_inter_flat_chat     BOOLEAN     NOT NULL DEFAULT TRUE,
    allow_marketplace_contact BOOLEAN     NOT NULL DEFAULT TRUE,
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, society_id)
);

CREATE TABLE IF NOT EXISTS feature_flag (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id  UUID         REFERENCES society(id),
    flag_key    VARCHAR(120) NOT NULL,
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    category    VARCHAR(60)  NOT NULL DEFAULT 'MODULE',
    description TEXT,
    audit_note  TEXT,
    updated_by  UUID         REFERENCES user_account(id),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_feature_flag_scope ON feature_flag (COALESCE(society_id, '00000000-0000-0000-0000-000000000000'::uuid), flag_key);

CREATE TABLE IF NOT EXISTS society_setting (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id    UUID         NOT NULL REFERENCES society(id),
    setting_key   VARCHAR(120) NOT NULL,
    setting_value JSONB        NOT NULL DEFAULT '{}'::jsonb,
    updated_by    UUID         REFERENCES user_account(id),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, setting_key)
);

CREATE TABLE IF NOT EXISTS approval_item (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID         NOT NULL REFERENCES society(id),
    approval_number       VARCHAR(60)  NOT NULL,
    approval_type         VARCHAR(60)  NOT NULL,
    requested_by          VARCHAR(255) NOT NULL,
    requested_by_role     VARCHAR(60)  NOT NULL,
    unit_id               UUID         REFERENCES unit(id),
    unit_number           VARCHAR(60),
    wing                  VARCHAR(60),
    priority              VARCHAR(30)  NOT NULL DEFAULT 'NORMAL',
    status                VARCHAR(40)  NOT NULL DEFAULT 'PENDING',
    assigned_role         VARCHAR(60),
    summary               TEXT         NOT NULL,
    notes                 TEXT,
    reference_entity_type VARCHAR(60),
    reference_entity_id   UUID,
    sla_deadline          TIMESTAMPTZ,
    decided_by            UUID         REFERENCES user_account(id),
    decided_at            TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, approval_number)
);

CREATE TABLE IF NOT EXISTS idempotency_record (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key VARCHAR(200) NOT NULL,
    actor_id        VARCHAR(100) NOT NULL,
    endpoint        VARCHAR(255) NOT NULL,
    request_hash    VARCHAR(128) NOT NULL,
    response_status INTEGER      NOT NULL,
    response_body   JSONB        NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at      TIMESTAMPTZ  NOT NULL DEFAULT (now() + interval '24 hours'),
    UNIQUE (idempotency_key, actor_id, endpoint)
);

CREATE TABLE IF NOT EXISTS audit_log (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID         REFERENCES society(id),
    actor_user_id  UUID         REFERENCES user_account(id),
    actor_role     VARCHAR(60)  NOT NULL,
    actor_name     VARCHAR(255) NOT NULL,
    action         VARCHAR(120) NOT NULL,
    resource_type  VARCHAR(80)  NOT NULL,
    resource_id    VARCHAR(120),
    summary        TEXT         NOT NULL,
    details        JSONB        NOT NULL DEFAULT '{}'::jsonb,
    correlation_id VARCHAR(120),
    ip_address     VARCHAR(60),
    prev_hash      VARCHAR(128) NOT NULL,
    entry_hash     VARCHAR(128) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_audit_log_society_time ON audit_log (society_id, created_at DESC);

CREATE OR REPLACE FUNCTION prevent_audit_log_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Audit logs are strictly append-only and immutable.';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_log_no_update ON audit_log;
CREATE TRIGGER trg_audit_log_no_update BEFORE UPDATE ON audit_log
FOR EACH ROW EXECUTE FUNCTION prevent_audit_log_mutation();

DROP TRIGGER IF EXISTS trg_audit_log_no_delete ON audit_log;
CREATE TRIGGER trg_audit_log_no_delete BEFORE DELETE ON audit_log
FOR EACH ROW EXECUTE FUNCTION prevent_audit_log_mutation();
