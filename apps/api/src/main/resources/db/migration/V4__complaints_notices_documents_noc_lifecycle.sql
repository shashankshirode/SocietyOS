-- Society OS V4: Complaints, Helpdesk, Notices, Notifications, Documents Vault, Verification, NOC & Lifecycle

CREATE TABLE IF NOT EXISTS complaint (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID         NOT NULL REFERENCES society(id),
    ticket_number       VARCHAR(60)  NOT NULL,
    unit_id             UUID         REFERENCES unit(id),
    unit_label          VARCHAR(60),
    wing                VARCHAR(60),
    reported_by_user_id UUID         REFERENCES user_account(id),
    reported_by_name    VARCHAR(150) NOT NULL,
    category            VARCHAR(80)  NOT NULL,
    subcategory         VARCHAR(80),
    title               VARCHAR(255) NOT NULL,
    description         TEXT         NOT NULL,
    priority            VARCHAR(30)  NOT NULL DEFAULT 'MEDIUM',
    status              VARCHAR(40)  NOT NULL DEFAULT 'OPEN'
                            CHECK (status IN ('OPEN','ACKNOWLEDGED','IN_PROGRESS','ON_HOLD','RESOLVED','CLOSED','REOPENED')),
    sla_status          VARCHAR(40)  NOT NULL DEFAULT 'ON_TRACK',
    sla_deadline        TIMESTAMPTZ,
    assignee_user_id    UUID         REFERENCES user_account(id),
    assignee_name       VARCHAR(150),
    assignee_role       VARCHAR(60),
    is_vendor_linked    BOOLEAN      NOT NULL DEFAULT FALSE,
    vendor_name         VARCHAR(150),
    parent_incident_id  UUID,
    rating              INTEGER,
    feedback_comment    TEXT,
    reopen_count        INTEGER      NOT NULL DEFAULT 0,
    resolved_at         TIMESTAMPTZ,
    closed_at           TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, ticket_number)
);
CREATE INDEX IF NOT EXISTS idx_complaint_society_status ON complaint (society_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS complaint_update (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    complaint_id UUID         NOT NULL REFERENCES complaint(id) ON DELETE CASCADE,
    society_id   UUID         NOT NULL REFERENCES society(id),
    actor_id     UUID         REFERENCES user_account(id),
    actor_name   VARCHAR(150) NOT NULL,
    actor_role   VARCHAR(60)  NOT NULL,
    update_type  VARCHAR(40)  NOT NULL DEFAULT 'COMMENT',
    message      TEXT         NOT NULL,
    is_internal  BOOLEAN      NOT NULL DEFAULT FALSE,
    attachments  JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS helpdesk_faq (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id    UUID         NOT NULL REFERENCES society(id),
    category      VARCHAR(80)  NOT NULL,
    question      TEXT         NOT NULL,
    answer        TEXT         NOT NULL,
    sort_order    INTEGER      NOT NULL DEFAULT 0,
    helpful_count INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS notice (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id               UUID         NOT NULL REFERENCES society(id),
    title                    VARCHAR(255) NOT NULL,
    content                  TEXT         NOT NULL,
    category                 VARCHAR(60)  NOT NULL DEFAULT 'GENERAL',
    priority                 VARCHAR(30)  NOT NULL DEFAULT 'NORMAL',
    target                   VARCHAR(60)  NOT NULL DEFAULT 'ALL',
    target_wing              VARCHAR(60),
    status                   VARCHAR(40)  NOT NULL DEFAULT 'PUBLISHED'
                                 CHECK (status IN ('DRAFT','SCHEDULED','PUBLISHED','ARCHIVED')),
    requires_acknowledgement BOOLEAN      NOT NULL DEFAULT FALSE,
    published_at             TIMESTAMPTZ,
    scheduled_at             TIMESTAMPTZ,
    expires_at               TIMESTAMPTZ,
    created_by_user_id       UUID         REFERENCES user_account(id),
    created_by_name          VARCHAR(150) NOT NULL,
    attachments              JSONB        NOT NULL DEFAULT '[]'::jsonb,
    total_target_count       INTEGER      NOT NULL DEFAULT 0,
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS notice_acknowledgement (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notice_id       UUID        NOT NULL REFERENCES notice(id) ON DELETE CASCADE,
    society_id      UUID        NOT NULL REFERENCES society(id),
    user_id         UUID        NOT NULL REFERENCES user_account(id),
    unit_id         UUID        REFERENCES unit(id),
    acknowledged_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (notice_id, user_id)
);

CREATE TABLE IF NOT EXISTS notification_item (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id UUID         NOT NULL REFERENCES society(id),
    user_id    UUID         NOT NULL REFERENCES user_account(id),
    title      VARCHAR(255) NOT NULL,
    body       TEXT         NOT NULL,
    category   VARCHAR(60)  NOT NULL DEFAULT 'GENERAL',
    priority   VARCHAR(30)  NOT NULL DEFAULT 'NORMAL',
    channel    VARCHAR(30)  NOT NULL DEFAULT 'IN_APP',
    status     VARCHAR(30)  NOT NULL DEFAULT 'UNREAD' CHECK (status IN ('UNREAD','READ','ARCHIVED')),
    deep_link  VARCHAR(255),
    metadata   JSONB        NOT NULL DEFAULT '{}'::jsonb,
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_notification_user ON notification_item (user_id, society_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS notification_preference (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID        NOT NULL REFERENCES user_account(id),
    society_id       UUID        NOT NULL REFERENCES society(id),
    push_enabled     BOOLEAN     NOT NULL DEFAULT TRUE,
    sms_enabled      BOOLEAN     NOT NULL DEFAULT TRUE,
    email_enabled    BOOLEAN     NOT NULL DEFAULT TRUE,
    visitor_alerts   BOOLEAN     NOT NULL DEFAULT TRUE,
    billing_alerts   BOOLEAN     NOT NULL DEFAULT TRUE,
    emergency_alerts BOOLEAN     NOT NULL DEFAULT TRUE,
    notice_alerts    BOOLEAN     NOT NULL DEFAULT TRUE,
    community_alerts BOOLEAN     NOT NULL DEFAULT TRUE,
    quiet_hours_start VARCHAR(10),
    quiet_hours_end  VARCHAR(10),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, society_id)
);

CREATE TABLE IF NOT EXISTS notification_delivery_job (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id    UUID         NOT NULL REFERENCES society(id),
    user_id       UUID         REFERENCES user_account(id),
    channel       VARCHAR(30)  NOT NULL CHECK (channel IN ('PUSH','SMS','EMAIL','WHATSAPP','IN_APP')),
    recipient     VARCHAR(255) NOT NULL,
    subject       VARCHAR(255),
    payload       JSONB        NOT NULL,
    status        VARCHAR(30)  NOT NULL DEFAULT 'QUEUED'
                      CHECK (status IN ('QUEUED','SENT','RETRYING','DEAD_LETTER')),
    attempt_count INTEGER      NOT NULL DEFAULT 0,
    max_attempts  INTEGER      NOT NULL DEFAULT 3,
    next_retry_at TIMESTAMPTZ,
    last_error    TEXT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS document_record (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID         NOT NULL REFERENCES society(id),
    unit_id         UUID         REFERENCES unit(id),
    owner_user_id   UUID         REFERENCES user_account(id),
    title           VARCHAR(255) NOT NULL,
    category        VARCHAR(80)  NOT NULL,
    file_name       VARCHAR(255) NOT NULL,
    mime_type       VARCHAR(120) NOT NULL DEFAULT 'application/pdf',
    file_size_bytes BIGINT       NOT NULL DEFAULT 0,
    sha256_hash     VARCHAR(128) NOT NULL,
    storage_key     VARCHAR(500) NOT NULL,
    visibility      VARCHAR(40)  NOT NULL DEFAULT 'UNIT_PRIVATE'
                        CHECK (visibility IN ('SOCIETY_PUBLIC','COMMITTEE_ONLY','UNIT_PRIVATE','ADMIN_ONLY')),
    status          VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    version_number  INTEGER      NOT NULL DEFAULT 1,
    verified_by     UUID         REFERENCES user_account(id),
    verified_at     TIMESTAMPTZ,
    expires_at      TIMESTAMPTZ,
    tags            JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS document_version (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id    UUID         NOT NULL REFERENCES document_record(id) ON DELETE CASCADE,
    version_number INTEGER      NOT NULL,
    file_name      VARCHAR(255) NOT NULL,
    sha256_hash    VARCHAR(128) NOT NULL,
    storage_key    VARCHAR(500) NOT NULL,
    uploaded_by    UUID         REFERENCES user_account(id),
    change_note    TEXT,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS document_access_log (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id   UUID         NOT NULL REFERENCES document_record(id) ON DELETE CASCADE,
    society_id    UUID         NOT NULL REFERENCES society(id),
    actor_user_id UUID         REFERENCES user_account(id),
    actor_name    VARCHAR(150) NOT NULL,
    action        VARCHAR(60)  NOT NULL,
    ip_address    VARCHAR(60),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS document_verification_token (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id  UUID         NOT NULL REFERENCES society(id),
    entity_type VARCHAR(60)  NOT NULL,
    entity_id   UUID         NOT NULL,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    public_code VARCHAR(60)  NOT NULL UNIQUE,
    title       VARCHAR(255) NOT NULL,
    issued_to   VARCHAR(255) NOT NULL,
    unit_label  VARCHAR(60),
    metadata    JSONB        NOT NULL DEFAULT '{}'::jsonb,
    expires_at  TIMESTAMPTZ,
    revoked     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS noc_request (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    unit_id           UUID          NOT NULL REFERENCES unit(id),
    unit_label        VARCHAR(60)   NOT NULL,
    requester_user_id UUID          NOT NULL REFERENCES user_account(id),
    requester_name    VARCHAR(150)  NOT NULL,
    noc_type          VARCHAR(80)   NOT NULL,
    purpose           TEXT          NOT NULL,
    recipient_name    VARCHAR(255),
    status            VARCHAR(40)   NOT NULL DEFAULT 'PENDING'
                          CHECK (status IN ('PENDING','UNDER_REVIEW','BLOCKED_BY_DUES','APPROVED','REJECTED','ISSUED')),
    dues_clear        BOOLEAN       NOT NULL DEFAULT TRUE,
    outstanding_dues  NUMERIC(14,2) NOT NULL DEFAULT 0,
    verification_code VARCHAR(60),
    rejection_reason  TEXT,
    approved_by       UUID          REFERENCES user_account(id),
    approved_at       TIMESTAMPTZ,
    issued_at         TIMESTAMPTZ,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS move_lifecycle_request (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id       UUID          NOT NULL REFERENCES society(id),
    unit_id          UUID          NOT NULL REFERENCES unit(id),
    unit_label       VARCHAR(60)   NOT NULL,
    resident_user_id UUID          NOT NULL REFERENCES user_account(id),
    resident_name    VARCHAR(150)  NOT NULL,
    request_type     VARCHAR(40)   NOT NULL CHECK (request_type IN ('MOVE_IN','MOVE_OUT','TENANCY_RENEWAL','POSSESSION')),
    scheduled_date   DATE          NOT NULL,
    time_slot        VARCHAR(60),
    mover_company    VARCHAR(150),
    vehicle_number   VARCHAR(40),
    deposit_amount   NUMERIC(14,2) NOT NULL DEFAULT 0,
    deposit_status   VARCHAR(40)   NOT NULL DEFAULT 'NOT_APPLICABLE',
    status           VARCHAR(40)   NOT NULL DEFAULT 'REQUESTED',
    checklist_json   JSONB         NOT NULL DEFAULT '[]'::jsonb,
    dues_cleared     BOOLEAN       NOT NULL DEFAULT TRUE,
    approved_by      UUID          REFERENCES user_account(id),
    notes            TEXT,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now()
);
