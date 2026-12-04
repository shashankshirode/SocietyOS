-- Society OS V12: Society Subscription Lifecycle & Per-Tenant Service Management

CREATE TABLE IF NOT EXISTS society_subscription (
    id                      UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id              UUID          NOT NULL UNIQUE REFERENCES society(id) ON DELETE CASCADE,
    plan_code               VARCHAR(50)   NOT NULL DEFAULT 'FULL_ENTERPRISE',
    subscription_status     VARCHAR(40)   NOT NULL DEFAULT 'ACTIVE'
                                CHECK (subscription_status IN (
                                    'ACTIVE','TRIAL','PARTIAL_CANCEL','CANCEL_SCHEDULED','PAUSED','CANCELLED','EXPIRED'
                                )),
    billing_cycle           VARCHAR(30)   NOT NULL DEFAULT 'ANNUAL'
                                CHECK (billing_cycle IN ('MONTHLY','QUARTERLY','ANNUAL','CUSTOM')),
    service_tier            VARCHAR(40)   NOT NULL DEFAULT 'STANDARD'
                                CHECK (service_tier IN ('STANDARD','PRIORITY','DEDICATED_TAM')),
    monthly_fee_inr         NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    max_units_quota         INTEGER       NOT NULL DEFAULT 250,
    auto_renew              BOOLEAN       NOT NULL DEFAULT TRUE,
    current_period_start    DATE          NOT NULL DEFAULT CURRENT_DATE,
    current_period_end      DATE          NOT NULL DEFAULT (CURRENT_DATE + INTERVAL '365 days')::date,
    scheduled_cancel_mode   VARCHAR(30),
    scheduled_cancel_at     DATE,
    cancelled_modules_json  JSONB         NOT NULL DEFAULT '[]'::jsonb,
    suspended_modules_json  JSONB         NOT NULL DEFAULT '[]'::jsonb,
    cancellation_reason     TEXT,
    cancelled_by            VARCHAR(255),
    cancelled_at            TIMESTAMPTZ,
    notes                   TEXT,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_society_sub_status ON society_subscription (subscription_status);

CREATE TABLE IF NOT EXISTS society_subscription_event (
    id                    UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id            UUID         NOT NULL REFERENCES society(id) ON DELETE CASCADE,
    subscription_id       UUID         NOT NULL REFERENCES society_subscription(id) ON DELETE CASCADE,
    event_type            VARCHAR(50)  NOT NULL,
    previous_status       VARCHAR(40),
    new_status            VARCHAR(40),
    previous_plan         VARCHAR(50),
    new_plan              VARCHAR(50),
    affected_modules_json JSONB        NOT NULL DEFAULT '[]'::jsonb,
    effective_mode        VARCHAR(30)  NOT NULL DEFAULT 'IMMEDIATE',
    reason                TEXT,
    actor_name            VARCHAR(255) NOT NULL DEFAULT 'Platform Admin',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_society_sub_event_sid ON society_subscription_event (society_id, created_at DESC);

-- Backfill subscriptions cleanly for all existing societies
INSERT INTO society_subscription (
    society_id, plan_code, subscription_status, billing_cycle, service_tier,
    monthly_fee_inr, max_units_quota, auto_renew
)
SELECT
    s.id,
    CASE UPPER(s.plan_code)
        WHEN 'ENTERPRISE' THEN 'FULL_ENTERPRISE'
        WHEN 'FULL_ENTERPRISE' THEN 'FULL_ENTERPRISE'
        WHEN 'GATED_APARTMENT' THEN 'FULL_ENTERPRISE'
        WHEN 'PROFESSIONAL' THEN 'PRO'
        WHEN 'PRO' THEN 'PRO'
        WHEN 'GROWTH' THEN 'GROWTH'
        WHEN 'STARTER' THEN 'STARTER'
        WHEN 'STANDARD' THEN 'STARTER'
        WHEN 'BASIC' THEN 'STARTER'
        ELSE 'FREE_LAUNCH'
    END,
    CASE UPPER(s.status)
        WHEN 'SUSPENDED' THEN 'PAUSED'
        WHEN 'EXPIRED' THEN 'EXPIRED'
        WHEN 'ARCHIVED' THEN 'CANCELLED'
        ELSE 'ACTIVE'
    END,
    'ANNUAL',
    CASE WHEN UPPER(s.plan_code) IN ('ENTERPRISE','FULL_ENTERPRISE') THEN 'PRIORITY' ELSE 'STANDARD' END,
    CASE
        WHEN UPPER(s.plan_code) IN ('ENTERPRISE','FULL_ENTERPRISE') THEN 9999.00
        WHEN UPPER(s.plan_code) IN ('PRO','PROFESSIONAL') THEN 4999.00
        WHEN UPPER(s.plan_code) = 'GROWTH' THEN 2499.00
        WHEN UPPER(s.plan_code) IN ('STARTER','STANDARD','BASIC') THEN 999.00
        ELSE 0.00
    END,
    GREATEST(100, s.total_units + 50),
    CASE WHEN UPPER(s.status) IN ('ACTIVE','PENDING') THEN TRUE ELSE FALSE END
FROM society s
ON CONFLICT (society_id) DO NOTHING;

INSERT INTO society_subscription_event (
    society_id, subscription_id, event_type, previous_status, new_status,
    previous_plan, new_plan, effective_mode, reason, actor_name
)
SELECT
    sub.society_id, sub.id, 'CREATED', NULL, sub.subscription_status,
    NULL, sub.plan_code, 'IMMEDIATE', 'Initial subscription baseline provisioned', 'Platform System'
FROM society_subscription sub
WHERE NOT EXISTS (
    SELECT 1 FROM society_subscription_event ev WHERE ev.subscription_id = sub.id
);
