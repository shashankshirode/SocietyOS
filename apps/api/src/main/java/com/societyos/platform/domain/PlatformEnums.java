package com.societyos.platform.domain;

import com.societyos.shared.domain.FeatureCatalog;

import java.util.Locale;
import java.util.Map;

/**
 * Domain enumerations for Platform SuperAdmin operations, onboarding drafts, support cases, migration, and triage automation.
 */
public final class PlatformEnums {

    private PlatformEnums() {
    }

    public enum OnboardingDraftStatus {
        DRAFT,
        REVIEW,
        READY_TO_ACTIVATE,
        ACTIVATED,
        REJECTED
    }

    public enum PackageTemplate {
        FREE_LAUNCH("FREE_LAUNCH", FeatureCatalog.PlanTier.FREE_LAUNCH),
        STARTER("STARTER", FeatureCatalog.PlanTier.STARTER),
        GROWTH("GROWTH", FeatureCatalog.PlanTier.GROWTH),
        PRO("PRO", FeatureCatalog.PlanTier.PRO),
        FULL_ENTERPRISE("FULL_ENTERPRISE", FeatureCatalog.PlanTier.FULL_ENTERPRISE);

        private final String planCode;
        private final FeatureCatalog.PlanTier catalogTier;

        PackageTemplate(String planCode, FeatureCatalog.PlanTier catalogTier) {
            this.planCode = planCode;
            this.catalogTier = catalogTier;
        }

        public String planCode() {
            return planCode;
        }

        public FeatureCatalog.PlanTier catalogTier() {
            return catalogTier;
        }

        public Map<String, Boolean> resolveFlagMap() {
            return FeatureCatalog.defaultFlagsForTier(catalogTier);
        }

        public static PackageTemplate fromRaw(String raw) {
            if (raw == null || raw.isBlank()) {
                return FREE_LAUNCH;
            }
            String token = raw.trim().toUpperCase(Locale.ROOT);
            return switch (token) {
                case "STARTER", "STANDARD", "BASIC" -> STARTER;
                case "GROWTH" -> GROWTH;
                case "PRO", "PROFESSIONAL" -> PRO;
                case "FULL_ENTERPRISE", "ENTERPRISE", "GATED_APARTMENT" -> FULL_ENTERPRISE;
                default -> FREE_LAUNCH;
            };
        }
    }

    public enum SupportTicketStatus {
        OPEN,
        IN_PROGRESS,
        ESCALATED,
        RESOLVED
    }

    public enum TriagePriority {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL
    }

    public enum MigrationStatus {
        COMMITTED,
        ROLLED_BACK
    }

    public enum SubscriptionStatus {
        ACTIVE,
        TRIAL,
        PARTIAL_CANCEL,
        CANCEL_SCHEDULED,
        PAUSED,
        CANCELLED,
        EXPIRED;

        public static SubscriptionStatus fromRawOrDefault(String raw, SubscriptionStatus fallback) {
            if (raw == null || raw.isBlank()) {
                return fallback;
            }
            for (SubscriptionStatus v : values()) {
                if (v.name().equalsIgnoreCase(raw.trim())) {
                    return v;
                }
            }
            return fallback;
        }
    }

    public enum BillingCycle {
        MONTHLY,
        QUARTERLY,
        ANNUAL,
        CUSTOM;

        public static BillingCycle fromRawOrDefault(String raw, BillingCycle fallback) {
            if (raw == null || raw.isBlank()) {
                return fallback;
            }
            for (BillingCycle v : values()) {
                if (v.name().equalsIgnoreCase(raw.trim())) {
                    return v;
                }
            }
            return fallback;
        }
    }

    public enum ServiceTier {
        STANDARD,
        PRIORITY,
        DEDICATED_TAM;

        public static ServiceTier fromRawOrDefault(String raw, ServiceTier fallback) {
            if (raw == null || raw.isBlank()) {
                return fallback;
            }
            for (ServiceTier v : values()) {
                if (v.name().equalsIgnoreCase(raw.trim())) {
                    return v;
                }
            }
            return fallback;
        }
    }
}
