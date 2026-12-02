package com.societyos.shared.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Canonical authorization roles across SocietyOS modules.
 */
public enum UserRole {
    SUPER_ADMIN,
    SOCIETY_ADMIN,
    SECRETARY,
    CHAIRPERSON,
    TREASURER,
    COMMITTEE_MEMBER,
    FACILITY_MANAGER,
    SECURITY_GUARD,
    SECURITY_SUPERVISOR,
    AUDITOR,
    RESIDENT_OWNER,
    RESIDENT_TENANT,
    FAMILY_MEMBER,
    RESIDENT;

    public static final Set<UserRole> SELF_REGISTRATION_ROLES = EnumSet.of(
        RESIDENT_OWNER, RESIDENT_TENANT, FAMILY_MEMBER, RESIDENT
    );

    public static final Set<UserRole> COMMITTEE_ROLES = EnumSet.of(
        SOCIETY_ADMIN, SECRETARY, CHAIRPERSON, TREASURER, COMMITTEE_MEMBER, SUPER_ADMIN
    );

    public static final Set<UserRole> ADMIN_SECRETARIAT_ROLES = EnumSet.of(
        SOCIETY_ADMIN, SECRETARY, CHAIRPERSON, SUPER_ADMIN
    );

    public static final Set<UserRole> FINANCE_ROLES = EnumSet.of(
        SOCIETY_ADMIN, SECRETARY, CHAIRPERSON, TREASURER, AUDITOR, SUPER_ADMIN
    );

    public static final Set<UserRole> GATE_STAFF_ROLES = EnumSet.of(
        SECURITY_GUARD, SECURITY_SUPERVISOR, SOCIETY_ADMIN, SECRETARY, FACILITY_MANAGER, SUPER_ADMIN
    );

    public static final Set<UserRole> FACILITY_OPS_ROLES = EnumSet.of(
        SOCIETY_ADMIN, SECRETARY, CHAIRPERSON, COMMITTEE_MEMBER, FACILITY_MANAGER, SUPER_ADMIN
    );

    public static final Set<UserRole> HARDWARE_OPS_ROLES = EnumSet.of(
        SUPER_ADMIN, SOCIETY_ADMIN, SECRETARY, CHAIRPERSON, TREASURER,
        FACILITY_MANAGER, SECURITY_SUPERVISOR, SECURITY_GUARD, AUDITOR
    );

    public boolean isResident() {
        return SELF_REGISTRATION_ROLES.contains(this);
    }

    public boolean isCommitteeOrAdmin() {
        return COMMITTEE_ROLES.contains(this);
    }

    public static Optional<UserRole> tryParse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UserRole.valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    public static Set<String> namesOf(Set<UserRole> roles) {
        return roles.stream().map(role -> role.name()).collect(Collectors.toUnmodifiableSet());
    }

    public static String[] arrayOf(Set<UserRole> roles) {
        return roles.stream().map(role -> role.name()).toArray(String[]::new);
    }
}
