package com.societyos.shared.infrastructure;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Reusable tenant and unit resolution helper shared across module repositories and services.
 */
@Component
public class TenantScopeSupport {

    private static final String SQL_FIRST_SOCIETY_UNIT = "SELECT id FROM unit WHERE society_id = :sid LIMIT 1";
    private static final String DEFAULT_ALIAS_SOCIETY = "society-001";

    private final DbSupport db;

    public TenantScopeSupport(DbSupport db) {
        this.db = db;
    }

    /**
     * Resolves a society reference (UUID, code, slug, or null/default alias) and enforces caller tenant access.
     */
    public UUID resolveAndAuthorizeSociety(String societyRef) {
        UUID sid = (societyRef == null || societyRef.isBlank() || DEFAULT_ALIAS_SOCIETY.equalsIgnoreCase(societyRef.trim()))
            ? TenantContext.requireSocietyId()
            : db.resolveSocietyId(societyRef);
        TenantContext.assertSocietyAccess(sid);
        return sid;
    }

    /**
     * Resolves an optional unit reference within a society, returning {@code null} when absent.
     */
    public UUID resolveUnitIdNullable(UUID societyId, String unitRef) {
        return unitRef != null && !unitRef.isBlank() ? db.resolveUnitId(societyId, unitRef) : null;
    }

    /**
     * Returns the actor's active unit ID or falls back to the first registered unit in the society.
     */
    public UUID resolveActorOrDefaultUnitId(ActorPrincipal actor, UUID societyId) {
        if (actor.unitId() != null) {
            return actor.unitId();
        }
        return db.queryOptional(SQL_FIRST_SOCIETY_UNIT, Map.of(ApiConstants.PARAM_SID, societyId))
            .map(row -> (UUID) row.get(ApiConstants.KEY_ID))
            .orElseThrow(() -> SocietyOsException.of(ErrorCode.UNIT_REQUIRED, "No unit available in society"));
    }

    /**
     * Requires that the authenticated actor has an assigned unit in the current session.
     */
    public UUID requireActorUnitId(ActorPrincipal actor) {
        if (actor.unitId() == null) {
            throw SocietyOsException.of(ErrorCode.UNIT_REQUIRED, "No unit assigned to active session");
        }
        return actor.unitId();
    }
}
