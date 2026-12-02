package com.societyos.shared.security;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.SocietyOsException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

public final class TenantContext {

    private TenantContext() {}

    public static ActorPrincipal getCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof ActorPrincipal actor) {
            return actor;
        }
        return null;
    }

    public static ActorPrincipal requireActor() {
        ActorPrincipal actor = getCurrentActor();
        if (actor == null) {
            throw new SocietyOsException("AUTHENTICATION_REQUIRED", "Authentication required", HttpStatus.UNAUTHORIZED);
        }
        return actor;
    }

    public static UUID requireSocietyId() {
        ActorPrincipal actor = requireActor();
        if (actor.societyId() == null) {
            throw new SocietyOsException("TENANT_CONTEXT_REQUIRED", "Active society context is required", HttpStatus.FORBIDDEN);
        }
        return actor.societyId();
    }

    public static void requireAnyRole(String... roles) {
        ActorPrincipal actor = requireActor();
        if (!actor.hasAnyRole(roles)) {
            throw new SocietyOsException(
                "PERMISSION_DENIED",
                "Role " + actor.activeRole() + " does not have permission for this operation",
                HttpStatus.FORBIDDEN
            );
        }
    }

    public static void requirePlatformAdmin() {
        ActorPrincipal actor = requireActor();
        if (!actor.platformAdmin() && !ApiConstants.ROLE_SUPER_ADMIN.equalsIgnoreCase(actor.activeRole())) {
            throw new SocietyOsException(
                "PLATFORM_ADMIN_REQUIRED",
                "Super Admin privilege required",
                HttpStatus.FORBIDDEN
            );
        }
    }

    public static void assertSocietyAccess(UUID targetSocietyId) {
        ActorPrincipal actor = requireActor();
        if (actor.platformAdmin()) {
            return;
        }
        if (actor.societyId() == null || !actor.societyId().equals(targetSocietyId)) {
            throw new SocietyOsException(
                "CROSS_TENANT_ACCESS_DENIED",
                "Access to another society is strictly prohibited",
                HttpStatus.FORBIDDEN
            );
        }
    }
}
