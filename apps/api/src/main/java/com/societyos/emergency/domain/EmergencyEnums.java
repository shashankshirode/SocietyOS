package com.societyos.emergency.domain;

/**
 * Domain enumerations and workflow constants for Emergency Escalation &amp; Senior Care.
 */
public final class EmergencyEnums {

    private EmergencyEnums() {
    }

    public enum EmergencyType {
        SECURITY_SOS,
        MEDICAL,
        FIRE,
        LIFT,
        SECURITY,
        GAS_LEAK,
        WATER_BURST,
        POWER_OUTAGE
    }

    public enum EmergencySeverity {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL
    }

    public enum IncidentStatus {
        OPEN,
        ACKNOWLEDGED,
        DISPATCHED,
        ESCALATED,
        RESOLVED,
        FALSE_ALARM
    }

    public enum TimelineEventType {
        TRIGGERED,
        SOS_TRIGGERED,
        ACKNOWLEDGED,
        ESCALATED,
        RESOLVED,
        FALSE_ALARM,
        RESPONDER_REACHED,
        MARKED_SAFE,
        RESPONDER_NOTE,
        UPDATE
    }

    public enum DrillType {
        FIRE,
        EARTHQUAKE,
        MEDICAL,
        EVACUATION
    }

    public enum ContactType {
        PERSONAL,
        SOCIETY,
        MEDICAL,
        POLICE,
        FIRE
    }

    public enum CheckInStatus {
        OK,
        NEEDS_ASSISTANCE,
        MISSED,
        CHECKED_IN
    }
}
