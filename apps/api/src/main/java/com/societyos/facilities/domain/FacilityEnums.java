package com.societyos.facilities.domain;

/**
 * Domain enums for facility bookings, work orders, parking incidents, AMC, inventory, ops logs, and vehicles.
 */
public final class FacilityEnums {

    private FacilityEnums() {
    }

    public enum BookingStatus {
        PENDING,
        CONFIRMED,
        CHECKED_IN,
        COMPLETED,
        CANCELLED
    }

    public enum FacilityAvailabilityStatus {
        AVAILABLE,
        LIMITED,
        MAINTENANCE
    }

    public enum WorkOrderStatus {
        OPEN,
        ASSIGNED,
        IN_PROGRESS,
        COMPLETED,
        VERIFIED,
        CLOSED
    }

    public enum WorkOrderPriority {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL
    }

    public enum ParkingIncidentStatus {
        OPEN,
        RESOLVED,
        ESCALATED,
        FALSE_ALARM
    }

    public enum VisitorParkingStatus {
        ACTIVE,
        CANCELLED,
        EXPIRED
    }

    public enum AmcStatus {
        ACTIVE,
        RENEWAL_IN_PROGRESS,
        EXPIRED
    }

    public enum InventoryTxType {
        ISSUE,
        RESTOCK,
        ADJUSTMENT
    }

    public enum OpsLogType {
        HOUSEKEEPING,
        WASTE,
        LIFTS,
        FIRE,
        WATER,
        DG,
        INCIDENT
    }

    public enum VehicleType {
        CAR,
        BIKE,
        EV_CAR,
        EV_BIKE,
        SCOOTER
    }
}
