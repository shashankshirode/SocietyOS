package com.societyos.workforce.domain;

/**
 * Domain enumerations for Staff Roster, Domestic Help, Shifts, Attendance Punches, and Biometric Sync.
 */
public final class WorkforceEnums {

    private WorkforceEnums() {
    }

    public enum PunchType {
        CHECK_IN,
        CHECK_OUT,
        BREAK_START,
        BREAK_END
    }

    public enum PunchSource {
        BIOMETRIC,
        MOBILE_GUARD,
        MANUAL,
        RFID
    }

    public enum StaffActiveStatus {
        ACTIVE,
        INACTIVE,
        SUSPENDED
    }

    public enum DomesticHelpStatus {
        ACTIVE,
        BLOCKED
    }

    public enum CorrectionStatus {
        PENDING,
        APPROVED,
        REJECTED
    }

    public enum SyncErrorResolution {
        RESOLVED,
        IGNORED
    }

    public enum DomesticHelpType {
        MAID,
        COOK,
        NANNY,
        DRIVER,
        GARDENER,
        CAR_CLEANER
    }
}
