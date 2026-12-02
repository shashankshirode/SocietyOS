package com.societyos.communications.domain;

/**
 * Domain enumerations for Complaints/Helpdesk, Notices, Notifications, Document Vault, NOCs, and Move Lifecycle.
 */
public final class CommunicationEnums {

    private CommunicationEnums() {
    }

    public enum ComplaintStatus {
        OPEN,
        IN_PROGRESS,
        REOPENED,
        RESOLVED,
        CLOSED,
        UPDATED
    }

    public enum ComplaintPriority {
        LOW,
        MEDIUM,
        HIGH,
        URGENT
    }

    public enum ComplaintUpdateType {
        COMMENT,
        STATUS_CHANGE,
        ASSIGNMENT,
        FEEDBACK,
        REOPENED,
        UPDATED
    }

    public enum NoticeStatus {
        DRAFT,
        PUBLISHED,
        ARCHIVED
    }

    public enum NoticeTarget {
        ALL,
        WING,
        OWNERS,
        TENANTS,
        COMMITTEE
    }

    public enum NocStatus {
        PENDING,
        UNDER_REVIEW,
        BLOCKED_BY_DUES,
        APPROVED,
        REJECTED,
        ISSUED
    }

    public enum NocType {
        PASSPORT_AND_ADDRESS,
        TENANT_MOVE_IN,
        OWNERSHIP_TRANSFER,
        LOAN_AND_BANK,
        RENOVATION,
        GENERAL
    }

    public enum MoveRequestType {
        MOVE_IN,
        MOVE_OUT
    }

    public enum MoveRequestStatus {
        PENDING,
        SUBMITTED,
        APPROVED,
        CANCELLED,
        COMPLETED
    }

    public enum DocumentVisibility {
        UNIT_PRIVATE,
        SOCIETY_PUBLIC,
        COMMITTEE_ONLY,
        ADMIN_ONLY
    }

    public enum DocumentVerificationStatus {
        PENDING_VERIFICATION,
        SCANNING,
        VERIFIED,
        FLAGGED,
        REJECTED
    }

    public enum DocumentVerificationFlag {
        BACKGROUND_CHECK_PENDING,
        VERIFIED_AUTHENTIC,
        NEEDS_MANUAL_REVIEW,
        SECURITY_RISK_BLOCKED
    }

    public enum DocumentAccessAction {
        VIEW,
        DOWNLOAD
    }

    public enum VerificationEntityType {
        NOC,
        RECEIPT,
        DOCUMENT
    }
}
