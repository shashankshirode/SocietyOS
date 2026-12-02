package com.societyos.shared.security;

import java.util.List;
import java.util.UUID;

public record ActorPrincipal(
    UUID userId,
    String userCode,
    String phoneE164,
    String fullName,
    String email,
    UUID societyId,
    String societyCode,
    String societyName,
    UUID unitId,
    String unitLabel,
    String activeRole,
    List<String> availableRoles,
    boolean platformAdmin,
    boolean householdAdmin,
    String gateName,
    String shiftLabel
) {
    public boolean hasAnyRole(String... roles) {
        if (platformAdmin) {
            return true;
        }
        if (activeRole != null) {
            for (String role : roles) {
                if (role.equalsIgnoreCase(activeRole)) {
                    return true;
                }
            }
        }
        if (availableRoles != null) {
            for (String role : roles) {
                if (availableRoles.stream().anyMatch(r -> r.equalsIgnoreCase(role))) {
                    return true;
                }
            }
        }
        return false;
    }
}
