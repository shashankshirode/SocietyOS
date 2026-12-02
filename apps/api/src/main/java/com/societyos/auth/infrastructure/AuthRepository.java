package com.societyos.auth.infrastructure;

import com.societyos.auth.domain.AuthEnums;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence and query repository for OTP challenges, user accounts, sessions, and tenant memberships.
 */
@Repository
public class AuthRepository {

    private static final String PARAM_PHONE = "phone";
    private static final String PARAM_MOBILE = "mobile";
    private static final String PARAM_HASH = "hash";
    private static final String PARAM_UID = "uid";
    private static final String COL_PHONE_E164 = "phone_e164";
    private static final String COL_FULL_NAME = "full_name";
    private static final String COL_CODE = "code";
    private static final String COL_EMAIL = "email";
    private static final String COL_UNIT_LABEL = "unit_label";
    private static final String COL_GATE_NAME = "gate_name";
    private static final String COL_SHIFT_LABEL = "shift_label";

    private static final String SQL_FIND_USER_BY_ID = """
        SELECT u.id, u.code, u.phone_e164, u.email, u.is_platform_admin, u.status,
               COALESCE(p.full_name, u.phone_e164) AS full_name
        FROM user_account u
        LEFT JOIN person p ON p.id = u.person_id
        WHERE u.id = :id
        """;

    private static final String SQL_FIND_USER_BY_PHONE = """
        SELECT u.id, u.code, u.phone_e164, u.email, u.is_platform_admin, u.status,
               COALESCE(p.full_name, u.phone_e164) AS full_name
        FROM user_account u
        LEFT JOIN person p ON p.id = u.person_id
        WHERE u.phone_e164 = :phone
        """;

    private static final String SQL_FIND_USER_STATUS_BY_PHONE =
        "SELECT status FROM user_account WHERE phone_e164 = :phone";

    private static final String SQL_INSERT_OTP_CHALLENGE = """
        INSERT INTO otp_challenge (id, mobile_number, otp_hash, purpose, expires_at)
        VALUES (:id, :mobile, :hash, :purpose, :expiresAt)
        """;

    private static final String SQL_FIND_OTP_BY_ID = """
        SELECT id, otp_hash, attempt_count, max_attempts, expires_at, verified_at
        FROM otp_challenge
        WHERE id = :id AND mobile_number = :mobile
        FOR UPDATE
        """;

    private static final String SQL_FIND_LATEST_OTP = """
        SELECT id, otp_hash, attempt_count, max_attempts, expires_at, verified_at
        FROM otp_challenge
        WHERE mobile_number = :mobile
        ORDER BY created_at DESC
        LIMIT 1
        FOR UPDATE
        """;

    private static final String SQL_INCREMENT_OTP_ATTEMPT =
        "UPDATE otp_challenge SET attempt_count = attempt_count + 1 WHERE id = :id";

    private static final String SQL_MARK_OTP_VERIFIED =
        "UPDATE otp_challenge SET verified_at = now() WHERE id = :id";

    private static final String SQL_UPSERT_PERSON = """
        INSERT INTO person (id, phone_e164, country_code, full_name, email)
        VALUES (:id, :phone, '+91', :name, :email)
        ON CONFLICT (phone_e164) DO NOTHING
        """;

    private static final String SQL_FIND_PERSON_ID =
        "SELECT id FROM person WHERE phone_e164 = :phone";

    private static final String SQL_INSERT_USER_ACCOUNT = """
        INSERT INTO user_account (id, code, person_id, phone_e164, email, status)
        VALUES (:id, :code, :personId, :phone, :email, 'ACTIVE')
        """;

    private static final String SQL_INSERT_RESIDENCE_REQUEST = """
        INSERT INTO residence_access_request (id, user_id, society_id, unit_id, requested_role, occupancy_status, unit_label, status, notes)
        VALUES (:id, :userId, :societyId, :unitId, :role, :occ, :unitLabel, 'PENDING', :notes)
        """;

    private static final String SQL_FIND_SESSION_FOR_REFRESH = """
        SELECT id, user_id, society_id, unit_id, active_role, expires_at
        FROM user_session
        WHERE refresh_token_hash = :hash AND revoked_at IS NULL
        FOR UPDATE
        """;

    private static final String SQL_REVOKE_SESSION_BY_ID =
        "UPDATE user_session SET revoked_at = now() WHERE id = :id";

    private static final String SQL_REVOKE_ALL_USER_SESSIONS =
        "UPDATE user_session SET revoked_at = now() WHERE user_id = :uid AND revoked_at IS NULL";

    private static final String SQL_REVOKE_SESSION_BY_HASH =
        "UPDATE user_session SET revoked_at = now() WHERE refresh_token_hash = :hash";

    private static final String SQL_COUNT_ACTIVE_MEMBERSHIP =
        "SELECT COUNT(*) FROM society_membership WHERE user_id = :uid AND society_id = :sid AND status = 'ACTIVE'";

    private static final String SQL_LIST_USER_MEMBERSHIPS = """
        SELECT m.society_id, s.code AS society_code, s.name AS society_name,
               m.unit_id, un.unit_number AS unit_label, m.role, m.is_household_admin,
               m.gate_name, m.shift_label
        FROM society_membership m
        JOIN society s ON s.id = m.society_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE m.user_id = :userId AND m.status = 'ACTIVE'
        ORDER BY m.created_at ASC
        """;

    private static final String SQL_INSERT_SESSION = """
        INSERT INTO user_session (id, user_id, society_id, unit_id, active_role, refresh_token_hash, expires_at)
        VALUES (:id, :uid, :sid, :unid, :role, :hash, :exp)
        """;

    private static final String SQL_LIST_SEED_PERSONAS = """
        SELECT u.id, u.code, u.phone_e164, COALESCE(p.full_name, u.phone_e164) AS name,
               m.role, m.society_id, s.code AS society_code, s.name AS society_name,
               m.unit_id, un.unit_number AS unit_label, m.gate_name, m.shift_label
        FROM user_account u
        LEFT JOIN person p ON p.id = u.person_id
        LEFT JOIN society_membership m ON m.user_id = u.id AND m.status = 'ACTIVE'
        LEFT JOIN society s ON s.id = m.society_id
        LEFT JOIN unit un ON un.id = m.unit_id
        WHERE u.status = 'ACTIVE'
        ORDER BY u.phone_e164, m.created_at
        """;

    private final DbSupport db;

    public AuthRepository(DbSupport db) {
        this.db = db;
    }

    public Optional<String> findUserStatusByPhone(String phone) {
        var rows = db.queryList(SQL_FIND_USER_STATUS_BY_PHONE, Map.of(PARAM_PHONE, phone), String.class);
        return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.getFirst());
    }

    public void insertOtpChallenge(UUID id, String mobile, String otpHash, AuthEnums.OtpPurpose purpose, Instant expiresAt) {
        db.update(
            SQL_INSERT_OTP_CHALLENGE,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, id)
                .addValue(PARAM_MOBILE, mobile)
                .addValue(PARAM_HASH, otpHash)
                .addValue("purpose", purpose.name())
                .addValue("expiresAt", Timestamp.from(expiresAt))
        );
    }

    public Optional<Map<String, Object>> findOtpChallengeForUpdate(UUID challengeId, String mobile) {
        return challengeId != null
            ? db.queryOptional(SQL_FIND_OTP_BY_ID, Map.of(ApiConstants.KEY_ID, challengeId, PARAM_MOBILE, mobile))
            : db.queryOptional(SQL_FIND_LATEST_OTP, Map.of(PARAM_MOBILE, mobile));
    }

    public void incrementOtpAttempt(UUID challengeId) {
        db.update(SQL_INCREMENT_OTP_ATTEMPT, Map.of(ApiConstants.KEY_ID, challengeId));
    }

    public void markOtpVerified(UUID challengeId) {
        db.update(SQL_MARK_OTP_VERIFIED, Map.of(ApiConstants.KEY_ID, challengeId));
    }

    public Optional<Map<String, Object>> findUserByPhone(String phone) {
        return db.queryOptional(SQL_FIND_USER_BY_PHONE, Map.of(PARAM_PHONE, phone));
    }

    public Map<String, Object> requireUserById(UUID userId, String errorCode, String message) {
        return db.queryOneOrThrow(SQL_FIND_USER_BY_ID, Map.of(ApiConstants.KEY_ID, userId), errorCode, message);
    }

    public UUID resolveOrCreateUserAccount(String phone, String fullName, String email) {
        UUID existingUserId = db.resolveUserId(phone);
        if (existingUserId != null) {
            return existingUserId;
        }
        UUID personId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        db.update(
            SQL_UPSERT_PERSON,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, personId)
                .addValue(PARAM_PHONE, phone)
                .addValue(ApiConstants.KEY_NAME, fullName)
                .addValue(COL_EMAIL, email)
        );
        UUID actualPersonId = db.queryObject(SQL_FIND_PERSON_ID, Map.of(PARAM_PHONE, phone), UUID.class);
        db.update(
            SQL_INSERT_USER_ACCOUNT,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, userId)
                .addValue(COL_CODE, "usr-" + userId.toString().substring(0, 8))
                .addValue("personId", actualPersonId)
                .addValue(PARAM_PHONE, phone)
                .addValue(COL_EMAIL, email)
        );
        return userId;
    }

    public void insertResidenceAccessRequest(
            UUID userId,
            UUID societyId,
            UUID unitId,
            String requestedRole,
            AuthEnums.OccupancyIntent occupancyIntent,
            String unitLabel,
            String notes) {
        db.update(
            SQL_INSERT_RESIDENCE_REQUEST,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(ApiConstants.KEY_USER_ID, userId)
                .addValue(ApiConstants.KEY_SOCIETY_ID, societyId)
                .addValue(ApiConstants.KEY_UNIT_ID, unitId)
                .addValue(ApiConstants.KEY_ROLE, requestedRole)
                .addValue("occ", occupancyIntent.name())
                .addValue(ApiConstants.KEY_UNIT_LABEL, unitLabel)
                .addValue(ApiConstants.KEY_NOTES, notes)
        );
    }

    public Optional<Map<String, Object>> findSessionForRefreshUpdate(String refreshHash) {
        return db.queryOptional(SQL_FIND_SESSION_FOR_REFRESH, Map.of(PARAM_HASH, refreshHash));
    }

    public void revokeSessionById(Object sessionId) {
        db.update(SQL_REVOKE_SESSION_BY_ID, Map.of(ApiConstants.KEY_ID, sessionId));
    }

    public void revokeAllUserSessions(UUID userId) {
        db.update(SQL_REVOKE_ALL_USER_SESSIONS, Map.of(PARAM_UID, userId));
    }

    public void revokeSessionByHash(String refreshHash) {
        db.update(SQL_REVOKE_SESSION_BY_HASH, Map.of(PARAM_HASH, refreshHash));
    }

    public boolean hasActiveMembership(UUID userId, UUID societyId) {
        Integer count = db.queryObject(
            SQL_COUNT_ACTIVE_MEMBERSHIP,
            Map.of(PARAM_UID, userId, ApiConstants.PARAM_SID, societyId),
            Integer.class
        );
        return count != null && count > 0;
    }

    public List<Map<String, Object>> listActiveMemberships(UUID userId) {
        return db.queryList(SQL_LIST_USER_MEMBERSHIPS, Map.of(ApiConstants.KEY_USER_ID, userId));
    }

    public void insertUserSession(
            UUID userId, UUID societyId, UUID unitId, String activeRole, String refreshHash, Instant expiresAt) {
        db.update(
            SQL_INSERT_SESSION,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue(PARAM_UID, userId)
                .addValue(ApiConstants.PARAM_SID, societyId)
                .addValue("unid", unitId)
                .addValue(ApiConstants.KEY_ROLE, activeRole)
                .addValue(PARAM_HASH, refreshHash)
                .addValue("exp", Timestamp.from(expiresAt))
        );
    }

    public List<Map<String, Object>> listSeedPersonas() {
        return db.queryList(SQL_LIST_SEED_PERSONAS, Map.of()).stream()
            .map(this::mapPersonaRow)
            .toList();
    }

    public UUID resolveSocietyId(String ref) {
        return db.resolveSocietyId(ref);
    }

    public UUID resolveUnitId(UUID societyId, String unitRef) {
        return db.resolveUnitId(societyId, unitRef);
    }

    private Map<String, Object> mapPersonaRow(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(ApiConstants.KEY_USER_ID, DbSupport.str(r.get(ApiConstants.KEY_ID)));
        m.put(COL_CODE, DbSupport.str(r.get(COL_CODE)));
        m.put("phone", DbSupport.str(r.get(COL_PHONE_E164)));
        m.put(ApiConstants.KEY_NAME, DbSupport.str(r.get(ApiConstants.KEY_NAME)));
        m.put(ApiConstants.KEY_ROLE, DbSupport.strOrDefault(r.get(ApiConstants.KEY_ROLE), ApiConstants.ROLE_RESIDENT_OWNER));
        m.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(r.get(ApiConstants.COL_SOCIETY_ID)));
        m.put("societyCode", DbSupport.str(r.get("society_code")));
        m.put("societyName", DbSupport.str(r.get("society_name")));
        m.put(ApiConstants.KEY_UNIT_ID, DbSupport.str(r.get(ApiConstants.COL_UNIT_ID)));
        m.put(ApiConstants.KEY_UNIT_LABEL, DbSupport.str(r.get(COL_UNIT_LABEL)));
        m.put("gateName", DbSupport.str(r.get(COL_GATE_NAME)));
        m.put("shiftLabel", DbSupport.str(r.get(COL_SHIFT_LABEL)));
        return m;
    }

    public static String fullNameCol() {
        return COL_FULL_NAME;
    }

    public static String phoneCol() {
        return COL_PHONE_E164;
    }

    public static String codeCol() {
        return COL_CODE;
    }

    public static String emailCol() {
        return COL_EMAIL;
    }

    public static String unitLabelCol() {
        return COL_UNIT_LABEL;
    }

    public static String gateNameCol() {
        return COL_GATE_NAME;
    }

    public static String shiftLabelCol() {
        return COL_SHIFT_LABEL;
    }
}
