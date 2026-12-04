package com.societyos.shared.domain;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Canonical catalog of SocietyOS product features, package tiers, and mobile/web client keys.
 */
public enum FeatureCatalog {
    VISITOR_PASSES(
        "resident.visitorPasses",
        "Visitor & Gate Passes",
        "Pre-approved QR gate passes, delivery approvals, and security check-in logs.",
        FeatureCategory.MODULE,
        PlanTier.STARTER,
        List.of("visitorManagement")
    ),
    COMPLAINTS_HELPDESK(
        "resident.complaints",
        "Helpdesk & Complaints",
        "Resident issue ticketing, SLA escalation timers, and photo proof of resolution.",
        FeatureCategory.MODULE,
        PlanTier.STARTER,
        List.of("complaints")
    ),
    MAINTENANCE_BILLING(
        "resident.billing",
        "Maintenance Billing & Ledger",
        "Automated monthly dues, UPI payment tracking, receipts, and GL double-entry ledger.",
        FeatureCategory.MODULE,
        PlanTier.STARTER,
        List.of("maintenanceBilling", "payments", "financialLedger", "ledgerAudit")
    ),
    NOTICES_ANNOUNCEMENTS(
        "resident.notices",
        "Notice Board & Broadcasts",
        "Official circulars, scheduled maintenance alerts, and resident push announcements.",
        FeatureCategory.MODULE,
        PlanTier.STARTER,
        List.of("notices")
    ),
    FACILITY_BOOKING(
        "resident.facilityBooking",
        "Clubhouse & Facility Booking",
        "Slot reservations, amenity capacity limits, security deposits, and conflict checks.",
        FeatureCategory.MODULE,
        PlanTier.GROWTH,
        List.of("facilityBooking")
    ),
    DOCUMENT_VAULT(
        "resident.documents",
        "Society Document Vault",
        "Centralized bylaws, audit reports, AGM minutes, and share-certificate repository.",
        FeatureCategory.MODULE,
        PlanTier.GROWTH,
        List.of("documentVault")
    ),
    NOC_WORKFLOWS(
        "resident.noc",
        "NOC & Move-In Workflows",
        "Digital tenant move-in/move-out NOC approvals and renovation permission workflows.",
        FeatureCategory.MODULE,
        PlanTier.GROWTH,
        List.of("nocRequests")
    ),
    PARKING_VEHICLES(
        "resident.parking",
        "Parking & Vehicle Registry",
        "RFID stickers, slot allocation, and visitor parking enforcement.",
        FeatureCategory.MODULE,
        PlanTier.GROWTH,
        List.of("parking", "vehicleManagement")
    ),
    WORKFORCE_ATTENDANCE(
        "workforce.attendance",
        "Staff & Domestic Help Registry",
        "Maid, driver, and guard attendance tracking with shift verification.",
        FeatureCategory.MODULE,
        PlanTier.GROWTH,
        List.of("staffAttendance", "domesticHelpManagement", "staffAttendanceTracking")
    ),
    GOVERNANCE_POLLS(
        "resident.governance",
        "Governance, AGM & Polls",
        "Digital resolution voting, committee polls, and quorum-tracked society decisions.",
        FeatureCategory.MODULE,
        PlanTier.GROWTH,
        List.of("governance")
    ),
    EMERGENCY_SOS(
        "resident.emergency",
        "Emergency SOS & Panic Alerts",
        "One-tap security panic alerts, fire/medical escalation, and guard dispatch.",
        FeatureCategory.MODULE,
        PlanTier.PRO,
        List.of("residentEmergency", "sosAlerts", "emergencyPanicButton")
    ),
    COMMUNITY_MARKETPLACE(
        "community.marketplace",
        "Community Marketplace",
        "Verified resident-to-resident classifieds, carpooling, and neighborhood listings.",
        FeatureCategory.MODULE,
        PlanTier.PRO,
        List.of("communityMarketplace")
    ),
    HARDWARE_ADAPTERS(
        "hardware.universalAdapters",
        "ANPR, Boom Barrier & IoT Hardware",
        "Automated gate boom-barrier triggers, ANPR cameras, and smart meter webhooks.",
        FeatureCategory.HARDWARE,
        PlanTier.FULL_ENTERPRISE,
        List.of("hardwareIntegration", "hardwareIntegrationReadiness", "anprGateCamera", "smartMeterIngestion")
    );

    public enum FeatureCategory {
        MODULE,
        HARDWARE
    }

    public enum PlanTier {
        FREE_LAUNCH(0),
        STARTER(1),
        GROWTH(2),
        PRO(3),
        FULL_ENTERPRISE(4);

        private final int rank;

        PlanTier(int rank) {
            this.rank = rank;
        }

        public int rank() {
            return rank;
        }

        public boolean includes(PlanTier minimumTier) {
            if (this == FREE_LAUNCH) {
                return true;
            }
            return this.rank >= minimumTier.rank;
        }

        public static PlanTier fromRaw(String raw) {
            if (raw == null || raw.isBlank()) {
                return STARTER;
            }
            return switch (raw.trim().toUpperCase(java.util.Locale.ROOT)) {
                case "FREE_LAUNCH", "FREE" -> FREE_LAUNCH;
                case "STARTER", "STANDARD", "BASIC" -> STARTER;
                case "GROWTH" -> GROWTH;
                case "PRO", "PROFESSIONAL" -> PRO;
                case "FULL_ENTERPRISE", "ENTERPRISE", "GATED_APARTMENT" -> FULL_ENTERPRISE;
                default -> STARTER;
            };
        }
    }

    private final String flagKey;
    private final String title;
    private final String description;
    private final FeatureCategory category;
    private final PlanTier minimumTier;
    private final List<String> clientAliases;

    FeatureCatalog(
        String flagKey,
        String title,
        String description,
        FeatureCategory category,
        PlanTier minimumTier,
        List<String> clientAliases
    ) {
        this.flagKey = flagKey;
        this.title = title;
        this.description = description;
        this.category = category;
        this.minimumTier = minimumTier;
        this.clientAliases = clientAliases;
    }

    public String flagKey() {
        return flagKey;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public FeatureCategory category() {
        return category;
    }

    public PlanTier minimumTier() {
        return minimumTier;
    }

    public List<String> clientAliases() {
        return clientAliases;
    }

    public static Optional<FeatureCatalog> fromFlagKey(String flagKey) {
        if (flagKey == null || flagKey.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values())
            .filter(item -> item.flagKey.equals(flagKey) || item.clientAliases.contains(flagKey))
            .findFirst();
    }

    public static boolean isPlatformManagedKey(String flagKey, String requestedCategory) {
        if ("AUTOMATION".equalsIgnoreCase(requestedCategory)) {
            return false;
        }
        if (flagKey != null && (flagKey.startsWith("resident.") || flagKey.startsWith("hardware.")
            || flagKey.startsWith("workforce.") || flagKey.startsWith("community.")
            || flagKey.startsWith("commercialHidden."))) {
            return true;
        }
        return fromFlagKey(flagKey).isPresent();
    }

    public static Map<String, Boolean> defaultFlagsForTier(PlanTier tier) {
        Map<String, Boolean> flags = new LinkedHashMap<>();
        for (FeatureCatalog item : values()) {
            flags.put(item.flagKey, tier.includes(item.minimumTier));
        }
        return flags;
    }
}
