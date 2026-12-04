-- =====================================================================
-- V14: Database-backed Product Feature Catalog & Package Tier Assignment
-- Allows Product Owners to introduce new features, edit metadata, and
-- assign or reassign features to packages (Free Launch -> Enterprise).
-- =====================================================================

CREATE TABLE IF NOT EXISTS platform_feature_catalog (
    flag_key            TEXT PRIMARY KEY,
    title               TEXT NOT NULL,
    description         TEXT NOT NULL DEFAULT '',
    category            TEXT NOT NULL DEFAULT 'MODULE',
    minimum_tier        TEXT NOT NULL DEFAULT 'STARTER',
    client_aliases_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    is_system           BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order          INTEGER NOT NULL DEFAULT 100,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO platform_feature_catalog
    (flag_key, title, description, category, minimum_tier, client_aliases_json, is_system, sort_order)
VALUES
    ('resident.visitorPasses', 'Visitor & Gate Passes', 'Pre-approved QR gate passes, delivery approvals, and security check-in logs.', 'MODULE', 'STARTER', '["visitorManagement"]'::jsonb, TRUE, 10),
    ('resident.complaints', 'Helpdesk & Complaints', 'Resident issue ticketing, SLA escalation timers, and photo proof of resolution.', 'MODULE', 'STARTER', '["complaints"]'::jsonb, TRUE, 20),
    ('resident.billing', 'Maintenance Billing & Ledger', 'Automated monthly dues, UPI payment tracking, receipts, and GL double-entry ledger.', 'MODULE', 'STARTER', '["maintenanceBilling","payments","financialLedger","ledgerAudit"]'::jsonb, TRUE, 30),
    ('resident.notices', 'Notice Board & Broadcasts', 'Official circulars, scheduled maintenance alerts, and resident push announcements.', 'MODULE', 'STARTER', '["notices"]'::jsonb, TRUE, 40),
    ('resident.facilityBooking', 'Clubhouse & Facility Booking', 'Slot reservations, amenity capacity limits, security deposits, and conflict checks.', 'MODULE', 'GROWTH', '["facilityBooking"]'::jsonb, TRUE, 50),
    ('resident.documents', 'Society Document Vault', 'Centralized bylaws, audit reports, AGM minutes, and share-certificate repository.', 'MODULE', 'GROWTH', '["documentVault"]'::jsonb, TRUE, 60),
    ('resident.noc', 'NOC & Move-In Workflows', 'Digital tenant move-in/move-out NOC approvals and renovation permission workflows.', 'MODULE', 'GROWTH', '["nocRequests"]'::jsonb, TRUE, 70),
    ('resident.parking', 'Parking & Vehicle Registry', 'RFID stickers, slot allocation, and visitor parking enforcement.', 'MODULE', 'GROWTH', '["parking","vehicleManagement"]'::jsonb, TRUE, 80),
    ('workforce.attendance', 'Staff & Domestic Help Registry', 'Maid, driver, and guard attendance tracking with shift verification.', 'MODULE', 'GROWTH', '["staffAttendance","domesticHelpManagement","staffAttendanceTracking"]'::jsonb, TRUE, 90),
    ('resident.governance', 'Governance, AGM & Polls', 'Digital resolution voting, committee polls, and quorum-tracked society decisions.', 'MODULE', 'GROWTH', '["governance"]'::jsonb, TRUE, 100),
    ('resident.emergency', 'Emergency SOS & Panic Alerts', 'One-tap security panic alerts, fire/medical escalation, and guard dispatch.', 'MODULE', 'PRO', '["residentEmergency","sosAlerts","emergencyPanicButton"]'::jsonb, TRUE, 110),
    ('community.marketplace', 'Community Marketplace', 'Verified resident-to-resident classifieds, carpooling, and neighborhood listings.', 'MODULE', 'PRO', '["communityMarketplace"]'::jsonb, TRUE, 120),
    ('hardware.universalAdapters', 'ANPR, Boom Barrier & IoT Hardware', 'Automated gate boom-barrier triggers, ANPR cameras, and smart meter webhooks.', 'HARDWARE', 'FULL_ENTERPRISE', '["hardwareIntegration","hardwareIntegrationReadiness","anprGateCamera","smartMeterIngestion"]'::jsonb, TRUE, 130)
ON CONFLICT (flag_key) DO NOTHING;

-- Ensure commercialHidden.* rows have crisp human-readable descriptions
UPDATE feature_flag
SET description = 'Keeps external plan pricing tables hidden across public & resident portals during complimentary rollout.'
WHERE flag_key = 'commercialHidden.pricingPage';

UPDATE feature_flag
SET description = 'Suppresses platform SaaS invoice and subscription renewal menus inside society committee apps.'
WHERE flag_key = 'commercialHidden.subscriptionBillingUI';

UPDATE feature_flag
SET description = 'Disables tier upgrade callouts for locked add-ons so residents see clean feature availability states.'
WHERE flag_key = 'commercialHidden.upgradePrompts';
