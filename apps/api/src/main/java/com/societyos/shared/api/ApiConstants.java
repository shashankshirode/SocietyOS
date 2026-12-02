package com.societyos.shared.api;

import com.societyos.shared.domain.UserRole;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Shared HTTP header, role group, payload key, and correlation-ID utilities across SocietyOS modules.
 */
public final class ApiConstants {

    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
    public static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String HEADER_SOCIETY_ID = "X-Society-Id";
    public static final String HEADER_UNIT_ID = "X-Unit-Id";
    public static final String HEADER_ACTOR_ROLE = "X-Actor-Role";

    public static final String ROLE_SUPER_ADMIN = UserRole.SUPER_ADMIN.name();
    public static final String ROLE_SOCIETY_ADMIN = UserRole.SOCIETY_ADMIN.name();
    public static final String ROLE_SECRETARY = UserRole.SECRETARY.name();
    public static final String ROLE_CHAIRPERSON = UserRole.CHAIRPERSON.name();
    public static final String ROLE_TREASURER = UserRole.TREASURER.name();
    public static final String ROLE_COMMITTEE_MEMBER = UserRole.COMMITTEE_MEMBER.name();
    public static final String ROLE_FACILITY_MANAGER = UserRole.FACILITY_MANAGER.name();
    public static final String ROLE_SECURITY_GUARD = UserRole.SECURITY_GUARD.name();
    public static final String ROLE_SECURITY_SUPERVISOR = UserRole.SECURITY_SUPERVISOR.name();
    public static final String ROLE_AUDITOR = UserRole.AUDITOR.name();
    public static final String ROLE_RESIDENT_OWNER = UserRole.RESIDENT_OWNER.name();
    public static final String ROLE_RESIDENT_TENANT = UserRole.RESIDENT_TENANT.name();
    public static final String ROLE_FAMILY_MEMBER = UserRole.FAMILY_MEMBER.name();
    public static final String ROLE_RESIDENT = UserRole.RESIDENT.name();

    public static final Set<String> SELF_REGISTRATION_ROLES = UserRole.namesOf(UserRole.SELF_REGISTRATION_ROLES);
    public static final String[] COMMITTEE_ROLES = UserRole.arrayOf(UserRole.COMMITTEE_ROLES);
    public static final String[] ADMIN_SECRETARIAT_ROLES = UserRole.arrayOf(UserRole.ADMIN_SECRETARIAT_ROLES);
    public static final String[] FINANCE_ROLES = UserRole.arrayOf(UserRole.FINANCE_ROLES);
    public static final String[] GATE_STAFF_ROLES = UserRole.arrayOf(UserRole.GATE_STAFF_ROLES);
    public static final String[] FACILITY_OPS_ROLES = UserRole.arrayOf(UserRole.FACILITY_OPS_ROLES);

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_CLOSED = "CLOSED";
    public static final String STATUS_RESOLVED = "RESOLVED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_PROCESSED = "PROCESSED";
    public static final String STATUS_EXECUTED = "EXECUTED";

    public static final String PARAM_SID = "sid";
    public static final String PARAM_ID = "id";
    public static final String KEY_ID = "id";
    public static final String KEY_STATUS = "status";
    public static final String KEY_SUCCESS = "success";
    public static final String KEY_CREATED_AT = "createdAt";
    public static final String COL_CREATED_AT = "created_at";
    public static final String COL_SOCIETY_ID = "society_id";
    public static final String COL_USER_ID = "user_id";
    public static final String COL_UNIT_ID = "unit_id";
    public static final String COL_UNIT_LABEL = "unit_label";
    public static final String KEY_UNIT_ID = "unitId";
    public static final String KEY_SOCIETY_ID = "societyId";
    public static final String KEY_USER_ID = "userId";
    public static final String KEY_UNIT_LABEL = "unitLabel";
    public static final String KEY_TITLE = "title";
    public static final String KEY_NAME = "name";
    public static final String KEY_ROLE = "role";
    public static final String KEY_NOTES = "notes";
    public static final String KEY_REASON = "reason";
    public static final String KEY_CATEGORY = "category";
    public static final String KEY_DESCRIPTION = "description";
    public static final String KEY_AMOUNT = "amount";
    public static final String KEY_MESSAGE = "message";
    public static final String KEY_COUNT = "count";

    public static final String DEFAULT_UNIT_LABEL = "A-101";
    public static final String DEFAULT_GATE_NAME = "Main Gate";
    public static final String DEFAULT_CURRENCY = "INR";
    public static final String UNKNOWN_UNIT_LABEL = "UNKNOWN";

    private static final Pattern SAFE_TRACE_ID = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    private ApiConstants() {
    }

    /**
     * Extracts and sanitizes a client correlation ID from the request header.
     */
    public static String extractTraceId(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String raw = request.getHeader(HEADER_CORRELATION_ID);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        return SAFE_TRACE_ID.matcher(trimmed).matches() ? trimmed : null;
    }

    /**
     * Returns the sanitized request correlation ID or generates a fresh UUID trace ID.
     */
    public static String resolveOrGenerateTraceId(HttpServletRequest request) {
        String existing = extractTraceId(request);
        return existing != null ? existing : UUID.randomUUID().toString();
    }
}
