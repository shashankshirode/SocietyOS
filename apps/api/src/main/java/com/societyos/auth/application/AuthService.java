package com.societyos.auth.application;

import com.societyos.auth.domain.AuthEnums;
import com.societyos.auth.infrastructure.AuthRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.UserRole;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.JwtTokenService;
import com.societyos.shared.security.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Core authentication, OTP verification, session token rotation, and multi-society context switching service.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder TOKEN_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final String KEY_SESSION = "session";
    private static final String KEY_MOBILE_NUMBER = "mobileNumber";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_CHALLENGE_ID = "challengeId";
    private static final String KEY_REFRESH_TOKEN = "refreshToken";
    private static final String ERR_INVALID_MOBILE = "INVALID_MOBILE_NUMBER";
    private static final String ERR_INVALID_OTP = "INVALID_OTP";
    private static final String ERR_USER_NOT_FOUND = "USER_NOT_FOUND";
    private static final String ERR_INVALID_REFRESH = "INVALID_REFRESH_TOKEN";
    private static final String MSG_INVALID_MOBILE = "Please enter a valid 10-digit mobile number.";

    private final AuthRepository authRepository;
    private final JwtTokenService jwtTokenService;
    private final AuditService auditService;
    private final boolean devAuthEnabled;

    public AuthService(
            AuthRepository authRepository,
            JwtTokenService jwtTokenService,
            AuditService auditService,
            @Value("${societyos.security.dev-auth-enabled:false}") boolean devAuthEnabled) {
        this.authRepository = authRepository;
        this.jwtTokenService = jwtTokenService;
        this.auditService = auditService;
        this.devAuthEnabled = devAuthEnabled;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> requestOtp(Map<String, Object> rawPayload) {
        Map<String, Object> payload = DbSupport.safeBody(rawPayload);
        String rawMobile = DbSupport.strOrDefault(payload.get(KEY_MOBILE_NUMBER), DbSupport.str(payload.get(KEY_PHONE)));
        return requestOtp(rawMobile);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> requestOtp(String rawMobile) {
        String phone = requireValidPhone(rawMobile, MSG_INVALID_MOBILE);

        var statusOpt = authRepository.findUserStatusByPhone(phone);
        if (statusOpt.isPresent() && AuthEnums.AccountStatus.SUSPENDED.name().equalsIgnoreCase(statusOpt.get())) {
            throw new SocietyOsException("ACCOUNT_SUSPENDED", "Your account has been suspended by the society administration.", HttpStatus.FORBIDDEN);
        }

        String otp = devAuthEnabled ? "123456" : String.format("%06d", RANDOM.nextInt(1_000_000));
        UUID challengeId = UUID.randomUUID();
        Instant expiresAt = Instant.now().plusSeconds(300);

        authRepository.insertOtpChallenge(challengeId, phone, DbSupport.sha256Hex(otp), AuthEnums.OtpPurpose.LOGIN, expiresAt);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put(ApiConstants.KEY_SUCCESS, true);
        result.put(KEY_CHALLENGE_ID, challengeId.toString());
        result.put("retryAfterSeconds", 30);
        if (devAuthEnabled) {
            result.put("demoOtp", otp);
        }
        return result;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> verifyOtpFromPayload(Map<String, Object> rawPayload) {
        Map<String, Object> payload = DbSupport.safeBody(rawPayload);
        String challengeId = DbSupport.str(payload.get(KEY_CHALLENGE_ID));
        String mobile = DbSupport.strOrDefault(payload.get(KEY_MOBILE_NUMBER), DbSupport.str(payload.get(KEY_PHONE)));
        String otp = DbSupport.str(payload.get("otp"));
        return verifyOtp(challengeId, mobile, otp);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> verifyOtp(String challengeIdStr, String rawMobile, String otp) {
        String phone = requireValidPhone(rawMobile, MSG_INVALID_MOBILE);
        if (otp == null || otp.isBlank()) {
            throw new SocietyOsException(ERR_INVALID_OTP, "Verification code is required.", HttpStatus.BAD_REQUEST);
        }

        validateOtpChallenge(challengeIdStr, phone, otp.trim());

        var userOpt = authRepository.findUserByPhone(phone);
        if (userOpt.isEmpty()) {
            return Map.of(ApiConstants.KEY_SUCCESS, true, "isNewUser", true);
        }

        var userRow = userOpt.get();
        if (AuthEnums.AccountStatus.SUSPENDED.name().equalsIgnoreCase(DbSupport.str(userRow.get(ApiConstants.KEY_STATUS)))) {
            throw new SocietyOsException("ACCOUNT_SUSPENDED", "Your account is suspended. Contact your society administrator.", HttpStatus.FORBIDDEN);
        }

        Map<String, Object> session = issueSessionForUser(userRow, null, null, null);
        return Map.of(ApiConstants.KEY_SUCCESS, true, "isNewUser", false, KEY_SESSION, session);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> registerUser(Map<String, Object> body) {
        Map<String, Object> payload = DbSupport.safeBody(body);
        String rawMobile = DbSupport.strOrDefault(payload.get(KEY_MOBILE_NUMBER), DbSupport.str(payload.get(KEY_PHONE)));
        String phone = requireValidPhone(rawMobile, "Valid mobile number is required");

        String requestedRole = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_ROLE), ApiConstants.ROLE_RESIDENT_OWNER).toUpperCase();
        var parsedRole = UserRole.tryParse(requestedRole);
        if (parsedRole.isEmpty() || !UserRole.SELF_REGISTRATION_ROLES.contains(parsedRole.get())) {
            throw new SocietyOsException("ROLE_NOT_ALLOWED", "Self-registration supports resident roles only", HttpStatus.FORBIDDEN);
        }

        String fullName = DbSupport.strOrDefault(payload.get("fullName"), DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "Resident User"));
        String email = DbSupport.str(payload.get(AuthRepository.emailCol()));
        String societyRef = DbSupport.str(payload.get(ApiConstants.KEY_SOCIETY_ID));
        String unitRef = DbSupport.str(payload.get("unitNumber"));

        UUID userId = authRepository.resolveOrCreateUserAccount(phone, fullName, email);

        UUID societyId = null;
        if (societyRef != null && !societyRef.isBlank()) {
            societyId = authRepository.resolveSocietyId(societyRef);
            UUID unitId = unitRef != null ? authRepository.resolveUnitId(societyId, unitRef) : null;
            AuthEnums.OccupancyIntent occ = parsedRole.get() == UserRole.RESIDENT_TENANT
                ? AuthEnums.OccupancyIntent.TENANT
                : AuthEnums.OccupancyIntent.OWNER;
            authRepository.insertResidenceAccessRequest(
                userId,
                societyId,
                unitId,
                parsedRole.get().name(),
                occ,
                unitRef == null ? "TBD" : unitRef,
                DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NOTES), "Self-registered onboarding request")
            );
        }

        var userRow = authRepository.requireUserById(userId, ERR_USER_NOT_FOUND, "User account could not be loaded after registration");
        Map<String, Object> session = issueSessionForUser(userRow, societyId, null, parsedRole.get().name());
        auditService.record(societyId, "USER_REGISTERED", "USER_ACCOUNT", userId.toString(), "Registered account " + phone, Map.of(ApiConstants.KEY_ROLE, parsedRole.get().name()));
        return Map.of(ApiConstants.KEY_SUCCESS, true, KEY_SESSION, session);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> refreshFromPayload(Map<String, Object> rawPayload) {
        Map<String, Object> payload = DbSupport.safeBody(rawPayload);
        return refresh(DbSupport.str(payload.get(KEY_REFRESH_TOKEN)));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new SocietyOsException(ERR_INVALID_REFRESH, "Refresh token required", HttpStatus.UNAUTHORIZED);
        }
        String hash = DbSupport.sha256Hex(refreshToken);
        var currentSession = authRepository.findSessionForRefreshUpdate(hash)
            .orElseThrow(() -> new SocietyOsException(ERR_INVALID_REFRESH, "Session expired or revoked", HttpStatus.UNAUTHORIZED));

        Timestamp exp = (Timestamp) currentSession.get("expires_at");
        if (exp != null && exp.toInstant().isBefore(Instant.now())) {
            throw new SocietyOsException("SESSION_EXPIRED", "Refresh token expired", HttpStatus.UNAUTHORIZED);
        }
        authRepository.revokeSessionById(currentSession.get(ApiConstants.KEY_ID));

        var userRow = authRepository.requireUserById(
            (UUID) currentSession.get(ApiConstants.COL_USER_ID),
            ERR_USER_NOT_FOUND,
            "Session user account does not exist"
        );
        Map<String, Object> nextSession = issueSessionForUser(
            userRow,
            (UUID) currentSession.get(ApiConstants.COL_SOCIETY_ID),
            (UUID) currentSession.get(ApiConstants.COL_UNIT_ID),
            DbSupport.str(currentSession.get("active_role"))
        );
        return Map.of(ApiConstants.KEY_SUCCESS, true, KEY_SESSION, nextSession);
    }

    public Map<String, Object> getCurrentIdentity() {
        ActorPrincipal actor = TenantContext.requireActor();
        var memberships = authRepository.listActiveMemberships(actor.userId());
        return Map.of(ApiConstants.KEY_SUCCESS, true, "identity", toSessionMap(actor, memberships, null, null, Instant.now().plusSeconds(jwtTokenService.getAccessTtlSeconds())));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> switchContextFromPayload(Map<String, Object> rawPayload) {
        Map<String, Object> payload = DbSupport.safeBody(rawPayload);
        return switchContext(
            DbSupport.str(payload.get(ApiConstants.KEY_SOCIETY_ID)),
            DbSupport.str(payload.get(ApiConstants.KEY_UNIT_ID)),
            DbSupport.str(payload.get(ApiConstants.KEY_ROLE))
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> switchContext(String societyRef, String unitRef, String targetRole) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID societyId = societyRef != null && !societyRef.isBlank() ? authRepository.resolveSocietyId(societyRef) : actor.societyId();
        UUID unitId = (societyId != null && unitRef != null && !unitRef.isBlank()) ? authRepository.resolveUnitId(societyId, unitRef) : null;

        if (!actor.platformAdmin() && societyId != null && !authRepository.hasActiveMembership(actor.userId(), societyId)) {
            throw new SocietyOsException("CROSS_TENANT_ACCESS_DENIED", "You do not hold active membership in this society", HttpStatus.FORBIDDEN);
        }
        var userRow = authRepository.requireUserById(actor.userId(), ERR_USER_NOT_FOUND, "User account does not exist");
        Map<String, Object> session = issueSessionForUser(userRow, societyId, unitId, targetRole);
        auditService.record(
            societyId,
            "CONTEXT_SWITCHED",
            "USER_SESSION",
            actor.userId().toString(),
            "Switched active role/home context",
            Map.of(ApiConstants.KEY_ROLE, DbSupport.strOrDefault(session.get(ApiConstants.KEY_ROLE), ""))
        );
        return Map.of(ApiConstants.KEY_SUCCESS, true, KEY_SESSION, session);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public void logoutFromPayload(Map<String, Object> rawPayload, boolean allDevices) {
        Map<String, Object> payload = DbSupport.safeBody(rawPayload);
        logout(DbSupport.str(payload.get(KEY_REFRESH_TOKEN)), allDevices);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public void logout(String refreshToken, boolean allDevices) {
        ActorPrincipal actor = TenantContext.getCurrentActor();
        if (allDevices && actor != null) {
            authRepository.revokeAllUserSessions(actor.userId());
        } else if (refreshToken != null && !refreshToken.isBlank()) {
            authRepository.revokeSessionByHash(DbSupport.sha256Hex(refreshToken));
        }
    }

    public List<Map<String, Object>> listSeedPersonas() {
        if (!devAuthEnabled) {
            throw new SocietyOsException("DEMO_PERSONAS_DISABLED", "Demo persona directory is disabled outside local development", HttpStatus.FORBIDDEN);
        }
        return authRepository.listSeedPersonas();
    }

    private String requireValidPhone(String rawMobile, String message) {
        String phone = DbSupport.normalizePhoneE164(rawMobile);
        if (phone.replaceAll("\\D", "").length() < 10) {
            throw new SocietyOsException(ERR_INVALID_MOBILE, message, HttpStatus.BAD_REQUEST);
        }
        return phone;
    }

    private void validateOtpChallenge(String challengeIdStr, String phone, String otp) {
        String expectedHash = DbSupport.sha256Hex(otp);
        UUID challengeId = DbSupport.tryParseUuid(challengeIdStr);

        var challengeOpt = authRepository.findOtpChallengeForUpdate(challengeId, phone);
        boolean devShortcut = devAuthEnabled && "123456".equals(otp);
        if (challengeOpt.isEmpty()) {
            if (!devShortcut) {
                throw new SocietyOsException("OTP_EXPIRED", "No active OTP challenge found. Request a new code.", HttpStatus.UNAUTHORIZED);
            }
            return;
        }
        var challenge = challengeOpt.get();
        Timestamp exp = (Timestamp) challenge.get("expires_at");
        int attempts = DbSupport.intVal(challenge.get("attempt_count"), 0);
        int maxAttempts = DbSupport.intVal(challenge.get("max_attempts"), 5);
        if (attempts >= maxAttempts) {
            throw new SocietyOsException("OTP_ATTEMPTS_EXCEEDED", "Too many failed verification attempts.", HttpStatus.TOO_MANY_REQUESTS);
        }
        if (exp != null && exp.toInstant().isBefore(Instant.now())) {
            throw new SocietyOsException("OTP_EXPIRED", "Verification code expired.", HttpStatus.UNAUTHORIZED);
        }
        String storedHash = DbSupport.str(challenge.get("otp_hash"));
        boolean matches = storedHash != null && MessageDigest.isEqual(
            expectedHash.getBytes(StandardCharsets.UTF_8),
            storedHash.getBytes(StandardCharsets.UTF_8)
        );
        UUID resolvedId = (UUID) challenge.get(ApiConstants.KEY_ID);
        if (!devShortcut && !matches) {
            authRepository.incrementOtpAttempt(resolvedId);
            throw new SocietyOsException(ERR_INVALID_OTP, "Invalid verification code.", HttpStatus.UNAUTHORIZED);
        }
        authRepository.markOtpVerified(resolvedId);
    }

    private Map<String, Object> issueSessionForUser(
            Map<String, Object> userRow, UUID preferredSocietyId, UUID preferredUnitId, String preferredRole) {
        UUID userId = (UUID) userRow.get(ApiConstants.KEY_ID);
        boolean platformAdmin = DbSupport.boolVal(userRow.get("is_platform_admin"), false);

        var memberships = authRepository.listActiveMemberships(userId);
        Map<String, Object> selected = selectPreferredMembership(memberships, preferredSocietyId, preferredUnitId, preferredRole);

        UUID societyId = selected != null ? (UUID) selected.get(ApiConstants.COL_SOCIETY_ID) : preferredSocietyId;
        String societyCode = selected != null ? DbSupport.str(selected.get("society_code")) : null;
        String societyName = selected != null ? DbSupport.str(selected.get("society_name")) : null;
        UUID unitId = selected != null ? (UUID) selected.get(ApiConstants.COL_UNIT_ID) : preferredUnitId;
        String unitLabel = selected != null ? DbSupport.str(selected.get(AuthRepository.unitLabelCol())) : null;
        String role = resolveSessionRole(selected, platformAdmin, preferredRole);
        boolean householdAdmin = selected != null && DbSupport.boolVal(selected.get("is_household_admin"), false);
        String gateName = selected != null ? DbSupport.str(selected.get(AuthRepository.gateNameCol())) : null;
        String shiftLabel = selected != null ? DbSupport.str(selected.get(AuthRepository.shiftLabelCol())) : null;

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", userId.toString());
        claims.put(ApiConstants.KEY_ROLE, role);
        claims.put("platformAdmin", platformAdmin);
        if (societyId != null) {
            claims.put(ApiConstants.KEY_SOCIETY_ID, societyId.toString());
        }
        if (unitId != null) {
            claims.put(ApiConstants.KEY_UNIT_ID, unitId.toString());
        }

        String accessToken = jwtTokenService.createAccessToken(claims);
        String refreshToken = generateRefreshToken();
        Instant refreshExp = Instant.now().plusSeconds(30L * 24 * 3600);
        Instant accessExp = Instant.now().plusSeconds(jwtTokenService.getAccessTtlSeconds());

        authRepository.insertUserSession(userId, societyId, unitId, role, DbSupport.sha256Hex(refreshToken), refreshExp);

        ActorPrincipal actor = new ActorPrincipal(
            userId,
            DbSupport.str(userRow.get(AuthRepository.codeCol())),
            DbSupport.str(userRow.get(AuthRepository.phoneCol())),
            DbSupport.str(userRow.get(AuthRepository.fullNameCol())),
            DbSupport.str(userRow.get(AuthRepository.emailCol())),
            societyId,
            societyCode,
            societyName,
            unitId,
            unitLabel,
            role,
            memberships.stream().map(m -> DbSupport.str(m.get(ApiConstants.KEY_ROLE))).filter(Objects::nonNull).distinct().toList(),
            platformAdmin,
            householdAdmin,
            gateName,
            shiftLabel
        );
        return toSessionMap(actor, memberships, accessToken, refreshToken, accessExp);
    }

    private Map<String, Object> selectPreferredMembership(
            List<Map<String, Object>> memberships, UUID preferredSocietyId, UUID preferredUnitId, String preferredRole) {
        if (memberships.isEmpty()) {
            return null;
        }
        for (var membership : memberships) {
            boolean matchesSociety = preferredSocietyId == null || preferredSocietyId.equals(membership.get(ApiConstants.COL_SOCIETY_ID));
            boolean matchesUnit = preferredUnitId == null || preferredUnitId.equals(membership.get(ApiConstants.COL_UNIT_ID));
            boolean matchesRole = preferredRole == null || preferredRole.equalsIgnoreCase(DbSupport.str(membership.get(ApiConstants.KEY_ROLE)));
            if (matchesSociety && matchesUnit && matchesRole) {
                return membership;
            }
        }
        return memberships.stream()
            .filter(m -> preferredSocietyId == null || preferredSocietyId.equals(m.get(ApiConstants.COL_SOCIETY_ID)))
            .findFirst()
            .orElse(memberships.getFirst());
    }

    private String resolveSessionRole(Map<String, Object> selected, boolean platformAdmin, String preferredRole) {
        if (platformAdmin && ApiConstants.ROLE_SUPER_ADMIN.equalsIgnoreCase(preferredRole)) {
            return ApiConstants.ROLE_SUPER_ADMIN;
        }
        if (selected != null) {
            return DbSupport.str(selected.get(ApiConstants.KEY_ROLE));
        }
        if (platformAdmin) {
            return ApiConstants.ROLE_SUPER_ADMIN;
        }
        if (preferredRole != null && ApiConstants.SELF_REGISTRATION_ROLES.contains(preferredRole.toUpperCase())) {
            return preferredRole.toUpperCase();
        }
        return ApiConstants.ROLE_RESIDENT_OWNER;
    }

    private String generateRefreshToken() {
        byte[] entropy = new byte[32];
        RANDOM.nextBytes(entropy);
        return "rt_" + TOKEN_ENCODER.encodeToString(entropy);
    }

    private Map<String, Object> toSessionMap(
            ActorPrincipal actor,
            List<Map<String, Object>> memberships,
            String accessToken,
            String refreshToken,
            Instant expiresAt) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put(ApiConstants.KEY_USER_ID, actor.userId().toString());
        s.put(ApiConstants.KEY_NAME, actor.fullName());
        s.put(ApiConstants.KEY_ROLE, actor.activeRole());
        s.put("availableRoles", actor.availableRoles());
        s.put("memberships", formatMemberships(memberships));
        s.put("isHouseholdAdmin", actor.householdAdmin());
        s.put("isPlatformAdmin", actor.platformAdmin());
        if (actor.societyId() != null) {
            s.put(ApiConstants.KEY_SOCIETY_ID, actor.societyId().toString());
        }
        if (actor.societyName() != null) {
            s.put("societyName", actor.societyName());
        }
        if (actor.unitId() != null) {
            s.put(ApiConstants.KEY_UNIT_ID, actor.unitId().toString());
        }
        if (actor.unitLabel() != null) {
            s.put(ApiConstants.KEY_UNIT_LABEL, actor.unitLabel());
        }
        if (actor.gateName() != null) {
            s.put("gateName", actor.gateName());
        }
        if (actor.shiftLabel() != null) {
            s.put("shiftLabel", actor.shiftLabel());
        }
        if (accessToken != null) {
            s.put("token", accessToken);
        }
        if (refreshToken != null) {
            s.put(KEY_REFRESH_TOKEN, refreshToken);
        }
        s.put("expiresAt", expiresAt.toString());
        s.put("isMockSession", false);
        return s;
    }

    private List<Map<String, Object>> formatMemberships(List<Map<String, Object>> memberships) {
        if (memberships == null || memberships.isEmpty()) {
            return List.of();
        }
        return memberships.stream().map(m -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(m.get(ApiConstants.COL_SOCIETY_ID)));
            item.put("societyCode", DbSupport.str(m.get("society_code")));
            item.put("societyName", DbSupport.str(m.get("society_name")));
            item.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(m.get(ApiConstants.COL_UNIT_ID)));
            item.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.str(m.get(AuthRepository.unitLabelCol())));
            item.put(ApiConstants.KEY_ROLE, DbSupport.str(m.get(ApiConstants.KEY_ROLE)));
            item.put("isHouseholdAdmin", DbSupport.boolVal(m.get("is_household_admin"), false));
            return item;
        }).toList();
    }
}
