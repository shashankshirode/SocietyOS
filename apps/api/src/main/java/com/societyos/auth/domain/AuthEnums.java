package com.societyos.auth.domain;

/**
 * Domain enums for authentication challenges, account lifecycle, and occupancy intent.
 */
public final class AuthEnums {

    private AuthEnums() {
    }

    public enum OtpPurpose {
        LOGIN,
        REGISTRATION
    }

    public enum AccountStatus {
        ACTIVE,
        SUSPENDED,
        LOCKED
    }

    public enum OccupancyIntent {
        OWNER,
        TENANT
    }
}
