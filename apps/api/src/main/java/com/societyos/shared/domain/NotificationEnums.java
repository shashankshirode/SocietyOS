package com.societyos.shared.domain;

/**
 * Canonical notification categories, priorities, channels, and delivery statuses.
 */
public final class NotificationEnums {

    private NotificationEnums() {
    }

    public enum NotificationCategory {
        GENERAL,
        ONBOARDING,
        COMPLAINT,
        EMERGENCY,
        VISITOR,
        BILLING,
        GOVERNANCE,
        DOCUMENT
    }

    public enum NotificationPriority {
        LOW,
        NORMAL,
        HIGH,
        CRITICAL
    }

    public enum NotificationChannel {
        IN_APP,
        PUSH,
        SMS,
        EMAIL
    }

    public enum NotificationStatus {
        UNREAD,
        READ,
        SENT
    }
}
