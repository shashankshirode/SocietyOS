-- Society OS — Phase 1 Initial Schema
-- Author: Society OS Backend Team
-- Purpose: Foundation tables for identity, society, and audit

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ============================================================
-- AUDIT METADATA
-- ============================================================
-- Global person identity (phone-based, global across all societies)
CREATE TABLE person (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_e164       VARCHAR(20)  NOT NULL,
    country_code     VARCHAR(5)   NOT NULL DEFAULT '+91',
    full_name        VARCHAR(255),
    email            VARCHAR(255),
    avatar_url       TEXT,
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_person_phone_e164 ON person (phone_e164);
CREATE INDEX idx_person_email ON person (email) WHERE email IS NOT NULL;

-- Society (the top-level tenant entity)
CREATE TABLE society (
    id                   UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    slug                 VARCHAR(100) NOT NULL,
    name                 VARCHAR(255) NOT NULL,
    legal_name           VARCHAR(500),
    category             VARCHAR(100) NOT NULL DEFAULT 'Residential Community',
    address_line1        VARCHAR(255),
    address_line2        VARCHAR(255),
    city                 VARCHAR(100) NOT NULL,
    state                VARCHAR(100) NOT NULL,
    pincode              VARCHAR(10),
    country              VARCHAR(100) NOT NULL DEFAULT 'India',
    total_units          INTEGER      NOT NULL DEFAULT 0 CHECK (total_units >= 0),
    image_url            TEXT,
    is_publicly_discoverable BOOLEAN  NOT NULL DEFAULT FALSE,
    is_verified          BOOLEAN      NOT NULL DEFAULT FALSE,
    status               VARCHAR(50)  NOT NULL DEFAULT 'PENDING'
                             CHECK (status IN ('PENDING','ACTIVE','SUSPENDED','EXPIRED','ARCHIVED')),
    plan_code            VARCHAR(50)  NOT NULL DEFAULT 'STANDARD',
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_society_slug ON society (slug);
CREATE INDEX idx_society_status ON society (status);
CREATE INDEX idx_society_city_state ON society (city, state);
CREATE INDEX idx_society_discoverable ON society (is_publicly_discoverable) WHERE is_publicly_discoverable = TRUE;
CREATE INDEX idx_society_name_lower ON society (lower(name));

-- ============================================================
-- DEVELOPMENT SEED DATA
-- (guard: only insert if no societies exist)
-- ============================================================
INSERT INTO society (id, slug, name, legal_name, category, city, state, pincode, total_units, is_publicly_discoverable, is_verified, status, plan_code)
SELECT
    gen_random_uuid(), 'greenwood-heights', 'Greenwood Heights', 'Greenwood Heights CHS Ltd', 'Residential Community', 'Pune', 'Maharashtra', '411001', 180, TRUE, TRUE, 'ACTIVE', 'ENTERPRISE'
WHERE NOT EXISTS (SELECT 1 FROM society LIMIT 1);

INSERT INTO society (id, slug, name, legal_name, category, city, state, pincode, total_units, is_publicly_discoverable, is_verified, status, plan_code)
SELECT
    gen_random_uuid(), 'green-valley-heights', 'Green Valley Heights', 'Green Valley Heights CHS Ltd', 'Residential Community', 'Pune', 'Maharashtra', '411045', 180, TRUE, TRUE, 'ACTIVE', 'ENTERPRISE'
WHERE (SELECT COUNT(*) FROM society) < 5;

INSERT INTO society (id, slug, name, legal_name, category, city, state, pincode, total_units, is_publicly_discoverable, is_verified, status, plan_code)
SELECT
    gen_random_uuid(), 'sunrise-residency', 'Sunrise Residency', 'Sunrise Residency CHS Ltd', 'Residential Community', 'Nashik', 'Maharashtra', '422001', 240, TRUE, TRUE, 'ACTIVE', 'PROFESSIONAL'
WHERE (SELECT COUNT(*) FROM society) < 5;

INSERT INTO society (id, slug, name, legal_name, category, city, state, pincode, total_units, is_publicly_discoverable, is_verified, status, plan_code)
SELECT
    gen_random_uuid(), 'lakeview-apartments', 'Lakeview Apartments', 'Lakeview Apartments Owners Association', 'Residential Community', 'Mumbai', 'Maharashtra', '400001', 96, TRUE, TRUE, 'ACTIVE', 'PROFESSIONAL'
WHERE (SELECT COUNT(*) FROM society) < 5;

INSERT INTO society (id, slug, name, legal_name, category, city, state, pincode, total_units, is_publicly_discoverable, is_verified, status, plan_code)
SELECT
    gen_random_uuid(), 'prestige-gardens', 'Prestige Gardens', 'Prestige Gardens Residents Welfare Association', 'Gated Community', 'Bangalore', 'Karnataka', '560001', 320, TRUE, TRUE, 'ACTIVE', 'ENTERPRISE'
WHERE (SELECT COUNT(*) FROM society) < 5;
