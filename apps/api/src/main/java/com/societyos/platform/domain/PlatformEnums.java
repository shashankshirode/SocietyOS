package com.societyos.platform.domain;

/**
 * Domain enumerations for Platform SuperAdmin operations, onboarding drafts, support cases, migration, and triage automation.
 */
public final class PlatformEnums {

    private PlatformEnums() {
    }

    public enum OnboardingDraftStatus {
        DRAFT,
        READY_TO_ACTIVATE,
        ACTIVATED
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
}
