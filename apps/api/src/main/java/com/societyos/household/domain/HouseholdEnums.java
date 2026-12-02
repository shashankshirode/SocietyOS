package com.societyos.household.domain;

/**
 * Domain enums for household family members, vehicles, and directory visibility.
 */
public final class HouseholdEnums {

    private HouseholdEnums() {
    }

    public enum VehicleType {
        CAR,
        BIKE,
        SCOOTER,
        EV,
        BICYCLE,
        OTHER
    }

    public enum FamilyMemberStatus {
        ACTIVE,
        INACTIVE,
        REVOKED
    }

    public enum VehicleStatus {
        ACTIVE,
        REMOVED
    }

    public enum AgeGroup {
        ADULT,
        SENIOR,
        MINOR,
        CHILD
    }
}
