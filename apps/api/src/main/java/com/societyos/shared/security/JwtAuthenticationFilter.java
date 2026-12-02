package com.societyos.shared.security;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String MDC_TRACE_ID = "traceId";
    private static final String COL_SOCIETY_ID = "society_id";
    private static final String COL_UNIT_ID = "unit_id";

    private static final String SQL_FIND_ACTIVE_USER = """
        SELECT u.id, u.code, u.phone_e164, u.email, u.is_platform_admin, u.status,
               COALESCE(p.full_name, u.phone_e164) AS full_name
        FROM user_account u
        LEFT JOIN person p ON p.id = u.person_id
        WHERE u.id = :userId AND u.status = :status
        """;

    private static final String SQL_FIND_ACTIVE_MEMBERSHIPS = """
        SELECT m.society_id, s.code AS society_code, s.name AS society_name,
               m.unit_id, un.unit_number AS unit_label, m.role, m.is_household_admin,
               m.gate_name, m.shift_label
        FROM society_membership m
        JOIN society s ON s.id = m.society_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE m.user_id = :userId AND m.status = :status
        ORDER BY m.created_at ASC
        """;

    private static final String SQL_FIND_SOCIETY_META = "SELECT code, name FROM society WHERE id = :id";

    private final ObjectProvider<JwtTokenService> jwtTokenServiceProvider;
    private final ObjectProvider<DbSupport> dbProvider;

    public JwtAuthenticationFilter(
            ObjectProvider<JwtTokenService> jwtTokenServiceProvider,
            ObjectProvider<DbSupport> dbProvider) {
        this.jwtTokenServiceProvider = jwtTokenServiceProvider;
        this.dbProvider = dbProvider;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String traceId = ApiConstants.resolveOrGenerateTraceId(request);
        MDC.put(MDC_TRACE_ID, traceId);
        response.setHeader(ApiConstants.HEADER_CORRELATION_ID, traceId);

        try {
            JwtTokenService jwtTokenService = jwtTokenServiceProvider.getIfAvailable();
            DbSupport db = dbProvider.getIfAvailable();
            String authHeader = request.getHeader("Authorization");
            if (jwtTokenService != null && db != null && authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7).trim();
                jwtTokenService.verifyAndDecode(token).ifPresent(claims -> {
                    ActorPrincipal principal = buildPrincipal(db, claims, request);
                    if (principal != null) {
                        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + principal.activeRole()));
                        if (principal.platformAdmin()) {
                            authorities.add(new SimpleGrantedAuthority("ROLE_" + ApiConstants.ROLE_SUPER_ADMIN));
                        }
                        var auth = new UsernamePasswordAuthenticationToken(principal, token, authorities);
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                });
            }
            filterChain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
            MDC.remove(MDC_TRACE_ID);
        }
    }

    private ActorPrincipal buildPrincipal(DbSupport db, Map<String, Object> claims, HttpServletRequest request) {
        UUID userId = DbSupport.tryParseUuid(DbSupport.str(claims.get("sub")));
        if (userId == null) {
            return null;
        }
        var users = db.queryList(
            SQL_FIND_ACTIVE_USER,
            Map.of(ApiConstants.KEY_USER_ID, userId, ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE)
        );
        if (users.isEmpty()) {
            return null;
        }
        var user = users.getFirst();
        boolean platformAdmin = DbSupport.boolVal(user.get("is_platform_admin"), false);

        var memberships = db.queryList(
            SQL_FIND_ACTIVE_MEMBERSHIPS,
            Map.of(ApiConstants.KEY_USER_ID, userId, ApiConstants.KEY_STATUS, ApiConstants.STATUS_ACTIVE)
        );

        UUID desiredSocietyId = resolveDesiredSocietyId(
            db,
            request.getHeader(ApiConstants.HEADER_SOCIETY_ID),
            DbSupport.tryParseUuid(DbSupport.str(claims.get(ApiConstants.KEY_SOCIETY_ID)))
        );
        if (desiredSocietyId == null && request.getHeader(ApiConstants.HEADER_SOCIETY_ID) != null
                && !request.getHeader(ApiConstants.HEADER_SOCIETY_ID).isBlank()) {
            return null;
        }

        if (desiredSocietyId != null && !platformAdmin
                && memberships.stream().noneMatch(m -> desiredSocietyId.equals(m.get(COL_SOCIETY_ID)))) {
            return null;
        }

        String requestedUnitHeader = request.getHeader(ApiConstants.HEADER_UNIT_ID);
        String requestedRoleHeader = request.getHeader(ApiConstants.HEADER_ACTOR_ROLE);
        UUID tokenUnitId = DbSupport.tryParseUuid(DbSupport.str(claims.get(ApiConstants.KEY_UNIT_ID)));
        String tokenRole = DbSupport.str(claims.get(ApiConstants.KEY_ROLE));

        Map<String, Object> selectedMembership = selectMembership(
            db, memberships, desiredSocietyId, requestedUnitHeader, requestedRoleHeader, tokenUnitId, tokenRole
        );

        UUID societyId = selectedMembership != null ? (UUID) selectedMembership.get(COL_SOCIETY_ID) : desiredSocietyId;
        String societyCode = selectedMembership != null ? DbSupport.str(selectedMembership.get("society_code")) : null;
        String societyName = selectedMembership != null ? DbSupport.str(selectedMembership.get("society_name")) : null;

        if (societyId != null && societyName == null) {
            var socRows = db.queryList(
                SQL_FIND_SOCIETY_META,
                Map.of(ApiConstants.KEY_ID, societyId)
            );
            if (!socRows.isEmpty()) {
                societyCode = DbSupport.str(socRows.getFirst().get("code"));
                societyName = DbSupport.str(socRows.getFirst().get(ApiConstants.KEY_NAME));
            }
        }

        UUID unitId = selectedMembership != null ? (UUID) selectedMembership.get(COL_UNIT_ID) : tokenUnitId;
        String unitLabel = selectedMembership != null ? DbSupport.str(selectedMembership.get("unit_label")) : null;
        String activeRole = resolveEffectiveRole(selectedMembership, platformAdmin, tokenRole);
        boolean householdAdmin = selectedMembership != null && DbSupport.boolVal(selectedMembership.get("is_household_admin"), false);
        String gateName = selectedMembership != null ? DbSupport.str(selectedMembership.get("gate_name")) : null;
        String shiftLabel = selectedMembership != null ? DbSupport.str(selectedMembership.get("shift_label")) : null;

        List<String> roles = memberships.stream()
            .map(m -> DbSupport.str(m.get(ApiConstants.KEY_ROLE)))
            .filter(Objects::nonNull)
            .distinct()
            .toList();

        return new ActorPrincipal(
            userId,
            DbSupport.str(user.get("code")),
            DbSupport.str(user.get("phone_e164")),
            DbSupport.str(user.get("full_name")),
            DbSupport.str(user.get("email")),
            societyId,
            societyCode,
            societyName,
            unitId,
            unitLabel,
            activeRole,
            roles,
            platformAdmin,
            householdAdmin,
            gateName,
            shiftLabel
        );
    }

    private UUID resolveDesiredSocietyId(DbSupport db, String societyHeader, UUID tokenSocietyId) {
        if (societyHeader != null && !societyHeader.isBlank()) {
            try {
                return db.resolveSocietyId(societyHeader);
            } catch (SocietyOsException ex) {
                LOG.debug("Ignoring invalid X-Society-Id header '{}': {}", societyHeader, ex.getMessage());
                return null;
            }
        }
        return tokenSocietyId;
    }

    private Map<String, Object> selectMembership(
            DbSupport db,
            List<Map<String, Object>> memberships,
            UUID desiredSocietyId,
            String requestedUnitHeader,
            String requestedRoleHeader,
            UUID tokenUnitId,
            String tokenRole) {
        Map<String, Object> fallback = null;
        for (var membership : memberships) {
            if (desiredSocietyId != null && !desiredSocietyId.equals(membership.get(COL_SOCIETY_ID))) {
                continue;
            }
            if (matchesRequestedUnitAndRole(db, membership, requestedUnitHeader, requestedRoleHeader)
                    || (requestedRoleHeader != null && requestedRoleHeader.equalsIgnoreCase(DbSupport.str(membership.get(ApiConstants.KEY_ROLE))))) {
                return membership;
            }
            if (fallback == null && matchesTokenHint(membership, tokenUnitId, tokenRole)) {
                fallback = membership;
            }
        }
        if (fallback != null || memberships.isEmpty()) {
            return fallback;
        }
        return memberships.stream()
            .filter(m -> desiredSocietyId == null || desiredSocietyId.equals(m.get(COL_SOCIETY_ID)))
            .findFirst()
            .orElse(null);
    }

    private boolean matchesRequestedUnitAndRole(
            DbSupport db, Map<String, Object> membership, String requestedUnitHeader, String requestedRoleHeader) {
        if (requestedUnitHeader == null || requestedUnitHeader.isBlank()) {
            return false;
        }
        UUID unitId = db.resolveUnitId((UUID) membership.get(COL_SOCIETY_ID), requestedUnitHeader);
        if (unitId == null || !unitId.equals(membership.get(COL_UNIT_ID))) {
            return false;
        }
        return requestedRoleHeader == null
            || requestedRoleHeader.equalsIgnoreCase(DbSupport.str(membership.get(ApiConstants.KEY_ROLE)));
    }

    private boolean matchesTokenHint(Map<String, Object> membership, UUID tokenUnitId, String tokenRole) {
        return (tokenUnitId != null && tokenUnitId.equals(membership.get(COL_UNIT_ID)))
            || (tokenRole != null && tokenRole.equalsIgnoreCase(DbSupport.str(membership.get(ApiConstants.KEY_ROLE))));
    }

    private String resolveEffectiveRole(
            Map<String, Object> selectedMembership, boolean platformAdmin, String tokenRole) {
        if (selectedMembership != null) {
            return DbSupport.str(selectedMembership.get(ApiConstants.KEY_ROLE));
        }
        if (platformAdmin) {
            return ApiConstants.ROLE_SUPER_ADMIN;
        }
        if (tokenRole != null && ApiConstants.SELF_REGISTRATION_ROLES.contains(tokenRole.toUpperCase())) {
            return tokenRole.toUpperCase();
        }
        return ApiConstants.ROLE_RESIDENT_OWNER;
    }
}
