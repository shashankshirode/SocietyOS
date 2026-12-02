-- Society OS V8: Admin-Configurable Universal Hardware Drivers, Devices, Telemetry, Platform Support & Data Migration

CREATE TABLE IF NOT EXISTS hardware_vendor_template (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_code          VARCHAR(80)  NOT NULL UNIQUE,
    vendor_name            VARCHAR(120) NOT NULL,
    model_family           VARCHAR(120) NOT NULL,
    device_type            VARCHAR(60)  NOT NULL,
    protocol               VARCHAR(60)  NOT NULL,
    default_port           INTEGER,
    auth_type              VARCHAR(40)  NOT NULL DEFAULT 'BEARER_TOKEN',
    default_config_json    JSONB        NOT NULL DEFAULT '{}'::jsonb,
    payload_mapping_json   JSONB        NOT NULL DEFAULT '{}'::jsonb,
    command_templates_json JSONB        NOT NULL DEFAULT '{}'::jsonb,
    sample_webhook_payload JSONB        NOT NULL DEFAULT '{}'::jsonb,
    documentation_notes    TEXT,
    is_built_in            BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS hardware_device (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id             UUID         NOT NULL REFERENCES society(id),
    device_code            VARCHAR(80)  NOT NULL,
    name                   VARCHAR(180) NOT NULL,
    device_type            VARCHAR(60)  NOT NULL,
    vendor_name            VARCHAR(120) NOT NULL,
    model_name             VARCHAR(120) NOT NULL,
    firmware_version       VARCHAR(60),
    serial_number          VARCHAR(120),
    protocol               VARCHAR(60)  NOT NULL,
    endpoint_url           VARCHAR(500),
    auth_type              VARCHAR(40)  NOT NULL DEFAULT 'BEARER_TOKEN',
    credential_ref_masked  VARCHAR(120),
    secret_hmac_key        VARCHAR(255),
    template_code          VARCHAR(80),
    location               VARCHAR(160) NOT NULL,
    wing                   VARCHAR(60),
    gate_name              VARCHAR(80),
    config_json            JSONB        NOT NULL DEFAULT '{}'::jsonb,
    payload_mapping_json   JSONB        NOT NULL DEFAULT '{}'::jsonb,
    command_templates_json JSONB        NOT NULL DEFAULT '{}'::jsonb,
    poll_interval_seconds  INTEGER      NOT NULL DEFAULT 30,
    connection_status      VARCHAR(40)  NOT NULL DEFAULT 'CONNECTED',
    enabled                BOOLEAN      NOT NULL DEFAULT TRUE,
    circuit_state          VARCHAR(30)  NOT NULL DEFAULT 'CLOSED',
    failure_count          INTEGER      NOT NULL DEFAULT 0,
    last_heartbeat_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_error_message     TEXT,
    created_by             VARCHAR(150) NOT NULL DEFAULT 'Society Admin',
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (society_id, device_code)
);

CREATE TABLE IF NOT EXISTS rfid_tag (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id       UUID         NOT NULL REFERENCES society(id),
    tag_uid          VARCHAR(100) NOT NULL,
    tag_type         VARCHAR(40)  NOT NULL DEFAULT 'VEHICLE_UHF',
    assigned_to_type VARCHAR(40)  NOT NULL DEFAULT 'VEHICLE',
    assigned_to_id   UUID,
    assigned_label   VARCHAR(150) NOT NULL,
    unit_label       VARCHAR(60),
    vehicle_number   VARCHAR(40),
    status           VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    device_ids       JSONB        NOT NULL DEFAULT '[]'::jsonb,
    issued_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ,
    UNIQUE (society_id, tag_uid)
);

CREATE TABLE IF NOT EXISTS anpr_detection (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID         NOT NULL REFERENCES society(id),
    device_id          UUID         REFERENCES hardware_device(id),
    camera_name        VARCHAR(150) NOT NULL,
    gate_name          VARCHAR(80)  NOT NULL,
    plate_number       VARCHAR(40)  NOT NULL,
    confidence         NUMERIC(5,2) NOT NULL DEFAULT 95.0,
    matched_vehicle_id UUID         REFERENCES vehicle(id),
    matched_unit_label VARCHAR(60),
    direction          VARCHAR(20)  NOT NULL DEFAULT 'ENTRY',
    snapshot_url       TEXT,
    barrier_triggered  BOOLEAN      NOT NULL DEFAULT FALSE,
    detected_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    raw_payload        JSONB        NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE IF NOT EXISTS boom_barrier_command (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id       UUID         NOT NULL REFERENCES society(id),
    device_id        UUID         REFERENCES hardware_device(id),
    gate_name        VARCHAR(80)  NOT NULL,
    command          VARCHAR(40)  NOT NULL CHECK (command IN ('OPEN','CLOSE','HOLD_OPEN','EMERGENCY_OPEN','STATUS')),
    reason           TEXT,
    triggered_by     VARCHAR(150) NOT NULL,
    status           VARCHAR(40)  NOT NULL DEFAULT 'EXECUTED',
    latency_ms       INTEGER      NOT NULL DEFAULT 45,
    response_payload JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS cctv_access_log (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id          UUID         NOT NULL REFERENCES society(id),
    device_id           UUID         REFERENCES hardware_device(id),
    camera_name         VARCHAR(150) NOT NULL,
    requested_by        VARCHAR(150) NOT NULL,
    purpose             TEXT         NOT NULL,
    incident_id         UUID,
    status              VARCHAR(40)  NOT NULL DEFAULT 'APPROVED',
    stream_token_masked VARCHAR(120),
    approved_by         VARCHAR(150),
    expires_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS smart_meter_reading (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID          NOT NULL REFERENCES society(id),
    device_id         UUID          REFERENCES hardware_device(id),
    unit_id           UUID          REFERENCES unit(id),
    unit_label        VARCHAR(60)   NOT NULL,
    utility_type      VARCHAR(40)   NOT NULL CHECK (utility_type IN ('ELECTRICITY','WATER','GAS','DG_BACKUP')),
    meter_serial      VARCHAR(100)  NOT NULL,
    reading_value     NUMERIC(14,3) NOT NULL,
    previous_value    NUMERIC(14,3) NOT NULL DEFAULT 0,
    consumption_units NUMERIC(14,3) NOT NULL DEFAULT 0,
    unit_of_measure   VARCHAR(20)   NOT NULL DEFAULT 'kWh',
    reading_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    source            VARCHAR(40)   NOT NULL DEFAULT 'DEVICE_PUSH',
    raw_payload       JSONB         NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE IF NOT EXISTS ev_charging_session (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID          NOT NULL REFERENCES society(id),
    device_id      UUID          REFERENCES hardware_device(id),
    charger_name   VARCHAR(150)  NOT NULL,
    unit_id        UUID          REFERENCES unit(id),
    unit_label     VARCHAR(60)   NOT NULL,
    user_id        UUID          REFERENCES user_account(id),
    connector_id   VARCHAR(40)   NOT NULL DEFAULT '1',
    transaction_id VARCHAR(100)  NOT NULL,
    status         VARCHAR(40)   NOT NULL DEFAULT 'CHARGING' CHECK (status IN ('STARTING','CHARGING','COMPLETED','FAULTED')),
    energy_kwh     NUMERIC(12,3) NOT NULL DEFAULT 0,
    cost_amount    NUMERIC(12,2) NOT NULL DEFAULT 0,
    started_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    stopped_at     TIMESTAMPTZ,
    raw_payload    JSONB         NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE IF NOT EXISTS hardware_event_log (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id         UUID         NOT NULL REFERENCES society(id),
    device_id          UUID         REFERENCES hardware_device(id),
    device_type        VARCHAR(60)  NOT NULL,
    event_type         VARCHAR(80)  NOT NULL,
    direction          VARCHAR(20)  NOT NULL DEFAULT 'INBOUND' CHECK (direction IN ('INBOUND','OUTBOUND')),
    status             VARCHAR(40)  NOT NULL DEFAULT 'PROCESSED' CHECK (status IN ('PROCESSED','FAILED','REPLAYED','DEAD_LETTER')),
    raw_payload        JSONB        NOT NULL DEFAULT '{}'::jsonb,
    normalized_payload JSONB        NOT NULL DEFAULT '{}'::jsonb,
    error_message      TEXT,
    is_dead_letter     BOOLEAN      NOT NULL DEFAULT FALSE,
    retry_count        INTEGER      NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS hardware_sync_job (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id        UUID         NOT NULL REFERENCES society(id),
    device_id         UUID         REFERENCES hardware_device(id),
    job_type          VARCHAR(60)  NOT NULL,
    status            VARCHAR(40)  NOT NULL DEFAULT 'COMPLETED',
    records_processed INTEGER      NOT NULL DEFAULT 0,
    records_failed    INTEGER      NOT NULL DEFAULT 0,
    started_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at       TIMESTAMPTZ,
    error_summary     TEXT
);

CREATE TABLE IF NOT EXISTS platform_onboarding_draft (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_name            VARCHAR(255) NOT NULL,
    society_type            VARCHAR(80)  NOT NULL DEFAULT 'RESIDENTIAL_APARTMENT',
    city                    VARCHAR(100) NOT NULL,
    state                   VARCHAR(100) NOT NULL,
    address                 TEXT,
    number_of_towers_wings  INTEGER      NOT NULL DEFAULT 2,
    approximate_unit_count  INTEGER      NOT NULL DEFAULT 100,
    primary_contact_name    VARCHAR(150) NOT NULL,
    primary_contact_mobile  VARCHAR(20)  NOT NULL,
    primary_contact_email   VARCHAR(255) NOT NULL,
    initial_admin_email     VARCHAR(255) NOT NULL,
    launch_mode             VARCHAR(40)  NOT NULL DEFAULT 'FREE_LAUNCH',
    default_language        VARCHAR(20)  NOT NULL DEFAULT 'en-IN',
    enabled_module_template VARCHAR(80)  NOT NULL DEFAULT 'FULL_ENTERPRISE',
    notes                   TEXT,
    status                  VARCHAR(40)  NOT NULL DEFAULT 'DRAFT'
                                CHECK (status IN ('DRAFT','REVIEW','READY_TO_ACTIVATE','ACTIVATED','REJECTED')),
    created_society_id      UUID         REFERENCES society(id),
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS platform_support_ticket (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_number      VARCHAR(60)  NOT NULL UNIQUE,
    society_id         UUID         REFERENCES society(id),
    society_name       VARCHAR(255) NOT NULL,
    reporter_user_id   UUID         REFERENCES user_account(id),
    reporter_name      VARCHAR(150) NOT NULL,
    subject            VARCHAR(255) NOT NULL,
    category           VARCHAR(80)  NOT NULL,
    priority           VARCHAR(30)  NOT NULL DEFAULT 'HIGH',
    status             VARCHAR(40)  NOT NULL DEFAULT 'OPEN'
                           CHECK (status IN ('OPEN','IN_PROGRESS','ESCALATED','WAITING_SOCIETY','RESOLVED','CLOSED')),
    assigned_to        VARCHAR(150),
    escalation_level   INTEGER      NOT NULL DEFAULT 0,
    escalation_reason  TEXT,
    resolution_summary TEXT,
    sla_deadline       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS platform_operational_alert (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id      UUID         REFERENCES society(id),
    alert_type      VARCHAR(60)  NOT NULL,
    severity        VARCHAR(30)  NOT NULL DEFAULT 'WARNING',
    title           VARCHAR(255) NOT NULL,
    description     TEXT         NOT NULL,
    source          VARCHAR(80)  NOT NULL,
    status          VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    acknowledged_by VARCHAR(150),
    resolved_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS platform_data_export (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id       UUID         REFERENCES society(id),
    export_type      VARCHAR(60)  NOT NULL,
    date_range_start DATE         NOT NULL,
    date_range_end   DATE         NOT NULL,
    reason           TEXT         NOT NULL,
    status           VARCHAR(40)  NOT NULL DEFAULT 'READY',
    download_url     TEXT,
    requested_by     VARCHAR(150) NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    completed_at     TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS platform_release_record (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    version       VARCHAR(60)  NOT NULL UNIQUE,
    channel       VARCHAR(40)  NOT NULL DEFAULT 'PRODUCTION',
    release_notes TEXT         NOT NULL,
    status        VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    published_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS platform_dr_backup (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    backup_label        VARCHAR(120) NOT NULL,
    backup_type         VARCHAR(40)  NOT NULL DEFAULT 'FULL_SNAPSHOT',
    size_bytes          BIGINT       NOT NULL DEFAULT 154820480,
    checksum_sha256     VARCHAR(128) NOT NULL,
    verification_status VARCHAR(40)  NOT NULL DEFAULT 'VERIFIED',
    restore_tested_at   TIMESTAMPTZ,
    created_by          VARCHAR(150) NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS migration_batch (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    society_id     UUID         NOT NULL REFERENCES society(id),
    entity_type    VARCHAR(60)  NOT NULL,
    file_name      VARCHAR(255) NOT NULL,
    status         VARCHAR(40)  NOT NULL DEFAULT 'VALIDATED'
                       CHECK (status IN ('UPLOADED','VALIDATED','COMMITTED','ROLLED_BACK','FAILED')),
    total_rows     INTEGER      NOT NULL DEFAULT 0,
    valid_rows     INTEGER      NOT NULL DEFAULT 0,
    error_rows     INTEGER      NOT NULL DEFAULT 0,
    preview_json   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    errors_json    JSONB        NOT NULL DEFAULT '[]'::jsonb,
    imported_ids   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_by     VARCHAR(150) NOT NULL,
    rolled_back_at TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
