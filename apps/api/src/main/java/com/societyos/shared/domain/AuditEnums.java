package com.societyos.shared.domain;

/**
 * Canonical audit trail action and resource type enumerations.
 */
public final class AuditEnums {

    private AuditEnums() {
    }

    public enum AuditAction {
        USER_REGISTERED,
        CONTEXT_SWITCHED,
        HOME_CONTEXT_SWITCHED,
        UNIT_CREATED,
        APPROVAL_APPROVED,
        APPROVAL_REJECTED,
        FEATURE_FLAG_UPDATED,
        RESIDENCE_REQUEST_SUBMITTED,
        RESIDENCE_REQUEST_APPROVED,
        RESIDENCE_REQUEST_REJECTED,
        FAMILY_MEMBER_ADDED,
        PAYMENT_RECORDED,
        RESIDENT_PAYMENT_CONFIRMED,
        MANUAL_PAYMENT_RECORDED,
        LEDGER_REVERSED,
        MONTH_END_CLOSED,
        NOC_ISSUED,
        NOC_BLOCKED_BY_DUES,
        FACILITY_BOOKED,
        PARKING_SLOT_CHANGE_REQUESTED,
        VISITOR_PASS_CREATED,
        GATE_ENTRY_RECORDED,
        GATE_OFFLINE_SYNC,
        EMERGENCY_TRIGGERED,
        EMERGENCY_ESCALATED,
        POST_INCIDENT_REVIEW,
        INACTIVITY_ALERT_ACKNOWLEDGED,
        GOVERNANCE_VOTE_CAST,
        HARDWARE_DEVICE_CONFIGURED,
        SOCIETY_STATUS_CHANGED,
        STAFF_CHECK_IN,
        STAFF_CHECK_OUT,
        STAFF_PUNCH_RECORDED,
        DOCUMENT_VERIFICATION
    }

    public enum AuditResourceType {
        USER_ACCOUNT,
        USER_SESSION,
        UNIT,
        APPROVAL,
        FEATURE_FLAG,
        RESIDENCE_ACCESS_REQUEST,
        FAMILY_MEMBER,
        PAYMENT,
        LEDGER_TRANSACTION,
        MONTH_END_CLOSE,
        NOC_REQUEST,
        FACILITY_BOOKING,
        PARKING_SLOT,
        VISITOR_PASS,
        GATE_ENTRY,
        GATE_SYNC,
        EMERGENCY_INCIDENT,
        EMERGENCY,
        SENIOR_CARE_PROFILE,
        RESOLUTION,
        POLL,
        ELECTION,
        HARDWARE_DEVICE,
        DOCUMENT,
        SOCIETY,
        STAFF_ATTENDANCE
    }
}
