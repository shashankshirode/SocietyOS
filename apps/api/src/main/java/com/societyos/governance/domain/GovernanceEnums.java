package com.societyos.governance.domain;

/**
 * Domain enumerations for Committee Governance, E-Voting, Inter-Flat Mediation, Resident Connect, and Community.
 */
public final class GovernanceEnums {

    private GovernanceEnums() {
    }

    public enum VoteSubjectType {
        RESOLUTION,
        POLL,
        ELECTION
    }

    public enum MeetingType {
        MANAGING_COMMITTEE,
        AGM,
        EGM,
        FINANCE_REVIEW
    }

    public enum RsvpStatus {
        ATTENDING,
        PROXY,
        DECLINED
    }

    public enum ListingType {
        MARKETPLACE,
        BORROW_LEND,
        LOST_FOUND,
        SERVICE_OFFER
    }

    public enum InterFlatStatus {
        REPORTED,
        UNDER_MEDIATION,
        INSPECTION_SCHEDULED,
        PROPOSED,
        RESOLVED,
        ESCALATED,
        CLOSED
    }

    public enum InterFlatAction {
        SUBMIT_RESPONSE,
        ADD_EVIDENCE,
        NOTIFY_INVOLVED_FLAT,
        ESCALATE,
        CLOSE
    }

    public enum MediationAction {
        ASSIGN_MEDIATOR,
        ADD_NOTE,
        CREATE_PROPOSAL
    }

    public enum ProposalAction {
        ACCEPT,
        REJECT,
        CLOSURE_PROOF
    }

    public enum ConnectRequestStatus {
        PENDING,
        ACCEPTED,
        REJECTED,
        BLOCKED,
        CANCELLED
    }

    public enum ConnectPostAction {
        SEND_MESSAGE,
        MARK_READ,
        REPORT_MESSAGE
    }

    public enum InterFlatRulesMetaKind {
        SETTINGS,
        AUDIT_LOGS,
        RULE_CATEGORIES,
        MY_ACKNOWLEDGEMENTS,
        RULE_VIOLATIONS,
        PENALTY_READINESS
    }

    public enum OccupancyView {
        RECORDS,
        UNIT_DOCUMENTS,
        TIMELINE,
        OWNER_HISTORY,
        TENANT_HISTORY,
        OVERVIEW,
        CURRENT_OWNER,
        CURRENT_TENANT,
        ACCESS_STATUS,
        FAMILY_MEMBERS
    }

    public enum OccupancyMutationAction {
        ACTIVATE_ACCESS,
        REVOKE_ACCESS,
        COPY_FAMILY_MEMBERS,
        CREATE_SHORT_STAY,
        UPDATE_SHORT_STAY
    }

    public enum NominationStatus {
        SUBMITTED,
        APPROVED,
        WITHDRAWN
    }
}
