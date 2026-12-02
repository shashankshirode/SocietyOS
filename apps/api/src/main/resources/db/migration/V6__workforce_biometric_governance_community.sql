-- Society OS V6: Workforce, Biometric Punches, Governance, Bylaws, Inter-Flat Mediation, Chat & Community

CREATE TABLE IF NOT EXISTS staff_member (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID         NOT NULL REFERENCES society(id),
    employee_code      VARCHAR(40)  NOT NULL,
    user_id            UUID         REFERENCES user_account(id),
    full_name          VARCHAR(150) NOT NULL,
    phone              VARCHAR(20)  NOT NULL,
    role               VARCHAR(60)  NOT NULL,
    department         VARCHAR(80)  NOT NULL,
    shift_name         VARCHAR(60)  NOT NULL DEFAULT 'MORNING',
    assigned_gate      VARCHAR(80),
    vendor_name        VARCHAR(150),
    biometric_enrolled BOOLEAN      NOT NULL DEFAULT TRUE,
    active_status      VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    joined_date        DATE,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, employee_code)
);

CREATE TABLE IF NOT EXISTS domestic_help (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID          NOT NULL REFERENCES society(id),
    full_name           VARCHAR(150)  NOT NULL,
    phone               VARCHAR(20)   NOT NULL,
    help_type           VARCHAR(60)   NOT NULL,
    police_verified     BOOLEAN       NOT NULL DEFAULT TRUE,
    pass_code           VARCHAR(20)   NOT NULL,
    rating              NUMERIC(3,2)  NOT NULL DEFAULT 4.6,
    status              VARCHAR(40)   NOT NULL DEFAULT 'ACTIVE',
    assigned_units_json JSONB         NOT NULL DEFAULT '[]'::jsonb,
    photo_url           TEXT,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS attendance_punch (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id  UUID         NOT NULL REFERENCES society(id),
    staff_id    UUID         NOT NULL REFERENCES staff_member(id),
    staff_name  VARCHAR(150) NOT NULL,
    device_id   UUID,
    punch_time  TIMESTAMPTZ  NOT NULL,
    punch_type  VARCHAR(30)  NOT NULL CHECK (punch_type IN ('CHECK_IN','CHECK_OUT','BREAK_START','BREAK_END')),
    source      VARCHAR(40)  NOT NULL DEFAULT 'BIOMETRIC'
                    CHECK (source IN ('BIOMETRIC','MOBILE_GUARD','SUPERVISOR','MANUAL')),
    punch_hash  VARCHAR(128) NOT NULL,
    gate_name   VARCHAR(80),
    verified    BOOLEAN      NOT NULL DEFAULT TRUE,
    notes       TEXT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, punch_hash)
);

CREATE TABLE IF NOT EXISTS governance_meeting (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id       UUID         NOT NULL REFERENCES society(id),
    title            VARCHAR(255) NOT NULL,
    meeting_type     VARCHAR(60)  NOT NULL,
    description      TEXT,
    venue            VARCHAR(200) NOT NULL,
    meeting_link     VARCHAR(255),
    scheduled_start  TIMESTAMPTZ  NOT NULL,
    scheduled_end    TIMESTAMPTZ  NOT NULL,
    quorum_required  INTEGER      NOT NULL DEFAULT 15,
    status           VARCHAR(40)  NOT NULL DEFAULT 'SCHEDULED',
    agenda_json      JSONB        NOT NULL DEFAULT '[]'::jsonb,
    minutes_text     TEXT,
    minutes_approved BOOLEAN      NOT NULL DEFAULT FALSE,
    called_by        VARCHAR(150) NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS meeting_rsvp (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    meeting_id             UUID         NOT NULL REFERENCES governance_meeting(id) ON DELETE CASCADE,
    society_id             UUID         NOT NULL REFERENCES society(id),
    user_id                UUID         NOT NULL REFERENCES user_account(id),
    unit_id                UUID         REFERENCES unit(id),
    resident_name          VARCHAR(150) NOT NULL,
    status                 VARCHAR(30)  NOT NULL DEFAULT 'ATTENDING',
    proxy_holder_user_id   UUID         REFERENCES user_account(id),
    proxy_holder_name      VARCHAR(150),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (meeting_id, user_id)
);

CREATE TABLE IF NOT EXISTS governance_resolution (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID         NOT NULL REFERENCES society(id),
    meeting_id        UUID         REFERENCES governance_meeting(id),
    resolution_number VARCHAR(60)  NOT NULL,
    title             VARCHAR(255) NOT NULL,
    description       TEXT         NOT NULL,
    category          VARCHAR(60)  NOT NULL,
    voting_type       VARCHAR(40)  NOT NULL DEFAULT 'SIMPLE_MAJORITY',
    status            VARCHAR(40)  NOT NULL DEFAULT 'OPEN',
    quorum_percentage INTEGER      NOT NULL DEFAULT 30,
    starts_at         TIMESTAMPTZ  NOT NULL,
    ends_at           TIMESTAMPTZ  NOT NULL,
    created_by        VARCHAR(150) NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, resolution_number)
);

CREATE TABLE IF NOT EXISTS poll (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID         NOT NULL REFERENCES society(id),
    title          VARCHAR(255) NOT NULL,
    description    TEXT,
    category       VARCHAR(60)  NOT NULL DEFAULT 'COMMUNITY',
    options_json   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    allow_multiple BOOLEAN      NOT NULL DEFAULT FALSE,
    anonymous      BOOLEAN      NOT NULL DEFAULT FALSE,
    status         VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    starts_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    ends_at        TIMESTAMPTZ  NOT NULL,
    created_by     VARCHAR(150) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS election (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID         NOT NULL REFERENCES society(id),
    title               VARCHAR(255) NOT NULL,
    term_label          VARCHAR(80)  NOT NULL,
    status              VARCHAR(40)  NOT NULL DEFAULT 'NOMINATIONS_OPEN',
    nomination_deadline TIMESTAMPTZ  NOT NULL,
    voting_start        TIMESTAMPTZ  NOT NULL,
    voting_end          TIMESTAMPTZ  NOT NULL,
    positions_json      JSONB        NOT NULL DEFAULT '[]'::jsonb,
    candidates_json     JSONB        NOT NULL DEFAULT '[]'::jsonb,
    election_officer_id UUID         REFERENCES user_account(id),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS governance_vote (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID         NOT NULL REFERENCES society(id),
    subject_type        VARCHAR(30)  NOT NULL CHECK (subject_type IN ('RESOLUTION','POLL','ELECTION')),
    subject_id          UUID         NOT NULL,
    voter_user_id       UUID         NOT NULL REFERENCES user_account(id),
    unit_id             UUID         REFERENCES unit(id),
    choice              VARCHAR(200) NOT NULL,
    weight              NUMERIC(6,2) NOT NULL DEFAULT 1.0,
    cast_by_proxy_user_id UUID       REFERENCES user_account(id),
    vote_hash           VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_governance_vote_dedup
    ON governance_vote (society_id, subject_type, subject_id, COALESCE(unit_id, voter_user_id));

CREATE TABLE IF NOT EXISTS society_bylaw_rule (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id               UUID         NOT NULL REFERENCES society(id),
    doc_type                 VARCHAR(40)  NOT NULL CHECK (doc_type IN ('BYLAW','RULE','LEGAL_NOTICE')),
    title                    VARCHAR(255) NOT NULL,
    category                 VARCHAR(80)  NOT NULL,
    version_label            VARCHAR(40)  NOT NULL DEFAULT 'v1.0',
    content                  TEXT         NOT NULL,
    effective_date           DATE         NOT NULL DEFAULT CURRENT_DATE,
    requires_acknowledgement BOOLEAN      NOT NULL DEFAULT FALSE,
    status                   VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    created_by               VARCHAR(150) NOT NULL,
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS rule_acknowledgement (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rule_id         UUID        NOT NULL REFERENCES society_bylaw_rule(id) ON DELETE CASCADE,
    society_id      UUID        NOT NULL REFERENCES society(id),
    user_id         UUID        NOT NULL REFERENCES user_account(id),
    unit_id         UUID        REFERENCES unit(id),
    acknowledged_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (rule_id, user_id)
);

CREATE TABLE IF NOT EXISTS inter_flat_issue (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID         NOT NULL REFERENCES society(id),
    issue_number        VARCHAR(60)  NOT NULL,
    reporter_unit_id    UUID         REFERENCES unit(id),
    reporter_unit_label VARCHAR(60)  NOT NULL,
    reporter_user_id    UUID         NOT NULL REFERENCES user_account(id),
    target_unit_id      UUID         REFERENCES unit(id),
    target_unit_label   VARCHAR(60)  NOT NULL,
    category            VARCHAR(60)  NOT NULL,
    title               VARCHAR(255) NOT NULL,
    description         TEXT         NOT NULL,
    severity            VARCHAR(30)  NOT NULL DEFAULT 'MEDIUM',
    status              VARCHAR(40)  NOT NULL DEFAULT 'REPORTED',
    mediator_id         UUID         REFERENCES user_account(id),
    mediation_notes     TEXT,
    resolution_summary  TEXT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, issue_number)
);

CREATE TABLE IF NOT EXISTS chat_channel (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID         NOT NULL REFERENCES society(id),
    channel_type    VARCHAR(40)  NOT NULL DEFAULT 'DIRECT',
    title           VARCHAR(200) NOT NULL,
    participant_ids JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_by      UUID         REFERENCES user_account(id),
    last_message_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS chat_message (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    channel_id     UUID         NOT NULL REFERENCES chat_channel(id) ON DELETE CASCADE,
    society_id     UUID         NOT NULL REFERENCES society(id),
    sender_user_id UUID         NOT NULL REFERENCES user_account(id),
    sender_name    VARCHAR(150) NOT NULL,
    sender_unit    VARCHAR(60),
    body           TEXT         NOT NULL,
    message_type   VARCHAR(30)  NOT NULL DEFAULT 'TEXT',
    flagged        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS community_listing (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    listing_type      VARCHAR(40)   NOT NULL CHECK (listing_type IN ('MARKETPLACE','BORROW_LEND','LOST_FOUND','SERVICE_OFFER')),
    title             VARCHAR(255)  NOT NULL,
    description       TEXT          NOT NULL,
    category          VARCHAR(80)   NOT NULL,
    price             NUMERIC(12,2) NOT NULL DEFAULT 0,
    condition_label   VARCHAR(60),
    owner_user_id     UUID          NOT NULL REFERENCES user_account(id),
    owner_name        VARCHAR(150)  NOT NULL,
    owner_unit        VARCHAR(60),
    status            VARCHAR(40)   NOT NULL DEFAULT 'ACTIVE',
    moderation_status VARCHAR(40)   NOT NULL DEFAULT 'APPROVED',
    metadata          JSONB         NOT NULL DEFAULT '{}'::jsonb,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS community_request (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID         NOT NULL REFERENCES society(id),
    listing_id        UUID         REFERENCES community_listing(id) ON DELETE CASCADE,
    request_type      VARCHAR(40)  NOT NULL,
    requester_user_id UUID         NOT NULL REFERENCES user_account(id),
    requester_name    VARCHAR(150) NOT NULL,
    requester_unit    VARCHAR(60),
    message           TEXT,
    status            VARCHAR(40)  NOT NULL DEFAULT 'PENDING',
    start_date        DATE,
    end_date          DATE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);
