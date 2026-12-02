package com.societyos.admin.domain;

/**
 * Domain enums for Society Admin governance, unit occupancy, and physical hierarchy setup.
 */
public final class AdminEnums {

    private AdminEnums() {
    }

    public enum ApprovalDecision {
        PENDING,
        APPROVED,
        REJECTED,
        INFO_REQUESTED
    }

    public enum UnitOccupancyStatus {
        VACANT,
        OWNER_OCCUPIED,
        TENANT_OCCUPIED,
        UNDER_MAINTENANCE
    }

    public enum SocietyNodeType {
        TOWER,
        WING,
        FLOOR,
        ZONE,
        BLOCK
    }
}
