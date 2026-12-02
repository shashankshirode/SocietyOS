package com.societyos.residences.domain;

/**
 * Domain enums for residence access onboarding, membership status, and notifications.
 */
public final class ResidenceEnums {

    private ResidenceEnums() {
    }

    public enum RequestStatus {
        PENDING,
        APPROVED,
        REJECTED,
        CANCELLED,
        WITHDRAWN,
        UPDATED
    }

    public enum OccupancyKind {
        OWNER,
        TENANT
    }

    public enum NotificationStatus {
        UNREAD,
        READ
    }
}
