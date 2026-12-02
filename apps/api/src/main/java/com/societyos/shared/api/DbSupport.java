package com.societyos.shared.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Shared database access utilities, safe type conversions (using Java 21 pattern matching),
 * JSONB mapping, UUID parsing, and PII masking helpers used by persistence repositories.
 */
@Component
public class DbSupport {

    private static final Logger LOG = LoggerFactory.getLogger(DbSupport.class);
    private static final TypeReference<Map<String, Object>> JSON_MAP_TYPE =
        new TypeReference<>() { /* Jackson map token */ };
    private static final TypeReference<List<Object>> JSON_LIST_TYPE =
        new TypeReference<>() { /* Jackson list token */ };
    private static final String PARAM_SQL = "sql";
    private static final String PARAM_PARAMS = "params";
    private static final String PARAM_REF = "ref";
    private static final String SQL_RESOLVE_SOCIETY_UUID = "SELECT id FROM society WHERE id = :id";
    private static final String SQL_RESOLVE_SOCIETY_REF = "SELECT id FROM society WHERE code = :ref OR slug = :ref";
    private static final String SQL_RESOLVE_UNIT_UUID = "SELECT id FROM unit WHERE society_id = :societyId AND id = :id";
    private static final String SQL_RESOLVE_UNIT_REF =
        "SELECT id FROM unit WHERE society_id = :societyId AND (code = :ref OR upper(unit_number) = upper(:ref))";
    private static final String SQL_RESOLVE_USER_REF =
        "SELECT id FROM user_account WHERE code = :ref OR phone_e164 = :ref OR email = :ref";

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public DbSupport(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @NonNull
    public static <T> T nonNull(T value) {
        return nonNull(value, "value");
    }

    @NonNull
    public static <T> T nonNull(T value, String fieldName) {
        if (value == null) {
            throw new IllegalStateException(fieldName + " must not be null");
        }
        return value;
    }

    public NamedParameterJdbcTemplate jdbc() {
        return jdbc;
    }

    public ObjectMapper mapper() {
        return objectMapper;
    }

    public List<Map<String, Object>> queryList(String sql, Map<String, ?> params) {
        Map<String, ?> safeParams = params != null ? params : new LinkedHashMap<>();
        return jdbc.queryForList(nonNull(sql, PARAM_SQL), nonNull(safeParams, PARAM_PARAMS));
    }

    public List<Map<String, Object>> queryList(String sql, SqlParameterSource params) {
        return jdbc.queryForList(nonNull(sql, PARAM_SQL), nonNull(params, PARAM_PARAMS));
    }

    public <T> List<T> queryList(String sql, Map<String, ?> params, Class<T> elementType) {
        Map<String, ?> safeParams = params != null ? params : new LinkedHashMap<>();
        return jdbc.queryForList(
            nonNull(sql, PARAM_SQL),
            nonNull(safeParams, PARAM_PARAMS),
            nonNull(elementType, "elementType")
        );
    }

    public <T> T queryObject(String sql, Map<String, ?> params, Class<T> requiredType) {
        Map<String, ?> safeParams = params != null ? params : new LinkedHashMap<>();
        return jdbc.queryForObject(
            nonNull(sql, PARAM_SQL),
            nonNull(safeParams, PARAM_PARAMS),
            nonNull(requiredType, "requiredType")
        );
    }

    public int update(String sql, Map<String, ?> params) {
        Map<String, ?> safeParams = params != null ? params : new LinkedHashMap<>();
        return jdbc.update(nonNull(sql, PARAM_SQL), nonNull(safeParams, PARAM_PARAMS));
    }

    public int update(String sql, SqlParameterSource params) {
        return jdbc.update(nonNull(sql, PARAM_SQL), nonNull(params, PARAM_PARAMS));
    }

    public Optional<Map<String, Object>> queryOptional(String sql, Map<String, ?> params) {
        var rows = queryList(sql, params);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    public Optional<Map<String, Object>> queryOptional(String sql, SqlParameterSource params) {
        var rows = queryList(sql, params);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    public Map<String, Object> queryOneOrThrow(String sql, Map<String, ?> params, String errorCode, String message) {
        return queryOptional(sql, params)
            .orElseThrow(() -> new SocietyOsException(errorCode, message, HttpStatus.NOT_FOUND));
    }

    public Map<String, Object> queryOneOrThrow(String sql, SqlParameterSource params, String errorCode, String message) {
        return queryOptional(sql, params)
            .orElseThrow(() -> new SocietyOsException(errorCode, message, HttpStatus.NOT_FOUND));
    }

    public UUID resolveSocietyId(String ref) {
        if (ref == null || ref.isBlank()) {
            throw new SocietyOsException("TENANT_REQUIRED", "Society identifier is required", HttpStatus.BAD_REQUEST);
        }
        String trimmed = ref.trim();
        UUID parsed = tryParseUuid(trimmed);
        if (parsed != null) {
            var rows = queryList(SQL_RESOLVE_SOCIETY_UUID, Map.of(ApiConstants.KEY_ID, parsed), UUID.class);
            if (!rows.isEmpty()) {
                return rows.getFirst();
            }
        }
        var rows = queryList(SQL_RESOLVE_SOCIETY_REF, Map.of(PARAM_REF, trimmed), UUID.class);
        if (rows.isEmpty()) {
            throw new SocietyOsException("SOCIETY_NOT_FOUND", "Society not found: " + trimmed, HttpStatus.NOT_FOUND);
        }
        return rows.getFirst();
    }

    public UUID resolveUnitId(UUID societyId, String unitRef) {
        if (unitRef == null || unitRef.isBlank()) {
            return null;
        }
        String trimmed = unitRef.trim();
        UUID parsed = tryParseUuid(trimmed);
        if (parsed != null) {
            var rows = queryList(
                SQL_RESOLVE_UNIT_UUID,
                Map.of(ApiConstants.KEY_SOCIETY_ID, societyId, ApiConstants.KEY_ID, parsed),
                UUID.class
            );
            if (!rows.isEmpty()) {
                return rows.getFirst();
            }
        }
        var rows = queryList(
            SQL_RESOLVE_UNIT_REF,
            Map.of(ApiConstants.KEY_SOCIETY_ID, societyId, PARAM_REF, trimmed),
            UUID.class
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public UUID resolveUserId(String userRef) {
        if (userRef == null || userRef.isBlank()) {
            return null;
        }
        String trimmed = userRef.trim();
        UUID parsed = tryParseUuid(trimmed);
        if (parsed != null) {
            return parsed;
        }
        var rows = queryList(SQL_RESOLVE_USER_REF, Map.of(PARAM_REF, trimmed), UUID.class);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public static UUID tryParseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException _) {
            return null;
        }
    }

    public static UUID requireUuid(String raw, String fieldName) {
        UUID parsed = tryParseUuid(raw);
        if (parsed == null) {
            throw SocietyOsException.badRequest("INVALID_UUID", fieldName + " must be a valid UUID");
        }
        return parsed;
    }

    public static void requireUpdated(int rowsUpdated, String errorCode, String message) {
        if (rowsUpdated <= 0) {
            throw new SocietyOsException(errorCode, message, HttpStatus.NOT_FOUND);
        }
    }

    public static Map<String, Object> safeBody(Map<String, Object> body) {
        return body != null ? body : Collections.emptyMap();
    }

    public static List<Map<String, Object>> toMapList(Object raw) {
        if (!(raw instanceof List<?> items)) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof Map<?, ?> entry) {
                Map<String, Object> normalized = new LinkedHashMap<>();
                for (Map.Entry<?, ?> kv : entry.entrySet()) {
                    if (kv.getKey() != null) {
                        normalized.put(String.valueOf(kv.getKey()), kv.getValue());
                    }
                }
                result.add(normalized);
            }
        }
        return result;
    }

    public static <E extends Enum<E>> E enumOrDefault(Object raw, Class<E> enumType, E fallback) {
        if (raw == null) {
            return fallback;
        }
        String token = raw.toString().trim().toUpperCase(Locale.ROOT);
        if (token.isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumType, token);
        } catch (IllegalArgumentException _) {
            return fallback;
        }
    }

    public static <E extends Enum<E>> E requireEnum(Object raw, Class<E> enumType, String errorCode, String fieldName) {
        if (raw == null || raw.toString().isBlank()) {
            throw SocietyOsException.badRequest(errorCode, fieldName + " is required");
        }
        String token = raw.toString().trim().toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(enumType, token);
        } catch (IllegalArgumentException _) {
            throw SocietyOsException.badRequest(errorCode, "Unsupported " + fieldName + ": " + raw);
        }
    }

    public static LocalDate parseLocalDateOrDefault(Object raw, LocalDate fallback) {
        if (raw == null) {
            return fallback;
        }
        String trimmed = raw.toString().trim();
        if (trimmed.isEmpty()) {
            return fallback;
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException _) {
            throw SocietyOsException.badRequest("INVALID_DATE", "Date must use ISO format YYYY-MM-DD: " + trimmed);
        }
    }

    public SqlParameterValue toJsonb(Object value) {
        try {
            String json = value == null ? "{}" : objectMapper.writeValueAsString(value);
            return new SqlParameterValue(Types.OTHER, json);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize JSONB payload", ex);
        }
    }

    public Map<String, Object> parseJsonMap(Object dbVal) {
        if (dbVal == null) {
            return new LinkedHashMap<>();
        }
        String raw = dbVal.toString();
        if (raw.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(raw, JSON_MAP_TYPE);
        } catch (JsonProcessingException ex) {
            LOG.warn("Failed to parse stored JSONB object, returning empty map", ex);
            return new LinkedHashMap<>();
        }
    }

    public List<Object> parseJsonList(Object dbVal) {
        if (dbVal == null) {
            return new ArrayList<>();
        }
        String raw = dbVal.toString();
        if (raw.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(raw, JSON_LIST_TYPE);
        } catch (JsonProcessingException ex) {
            LOG.warn("Failed to parse stored JSONB array, returning empty list", ex);
            return new ArrayList<>();
        }
    }

    public static String sha256Hex(String input) {
        return sha256HexBytes((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
    }

    private static final HexFormat HEX_FORMAT = HexFormat.of();

    public static String sha256HexBytes(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HEX_FORMAT.formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    public static String str(Object v) {
        return v == null ? null : v.toString();
    }

    public static String strOrDefault(Object v, String fallback) {
        return v == null ? fallback : v.toString();
    }

    public static BigDecimal dec(Object v) {
        return switch (v) {
            case null -> BigDecimal.ZERO;
            case BigDecimal bd -> bd;
            case Number n -> BigDecimal.valueOf(n.doubleValue());
            default -> {
                String raw = v.toString().trim();
                if (raw.isEmpty()) {
                    yield BigDecimal.ZERO;
                }
                try {
                    yield new BigDecimal(raw);
                } catch (NumberFormatException _) {
                    throw SocietyOsException.badRequest("INVALID_DECIMAL", "Invalid numeric value: " + v);
                }
            }
        };
    }

    public static int intVal(Object v, int fallback) {
        return switch (v) {
            case null -> fallback;
            case Number n -> n.intValue();
            default -> {
                try {
                    yield Integer.parseInt(v.toString().trim());
                } catch (NumberFormatException _) {
                    yield fallback;
                }
            }
        };
    }

    public static long longVal(Object v, long fallback) {
        return switch (v) {
            case null -> fallback;
            case Number n -> n.longValue();
            default -> {
                try {
                    yield Long.parseLong(v.toString().trim());
                } catch (NumberFormatException _) {
                    yield fallback;
                }
            }
        };
    }

    public static boolean boolVal(Object v, boolean fallback) {
        return switch (v) {
            case null -> fallback;
            case Boolean b -> b;
            default -> Boolean.parseBoolean(v.toString());
        };
    }

    public static String iso(Object v) {
        return switch (v) {
            case null -> null;
            case Instant i -> i.toString();
            case Timestamp ts -> ts.toInstant().toString();
            case OffsetDateTime odt -> odt.toInstant().toString();
            default -> v.toString();
        };
    }

    public static MapSqlParameterSource params() {
        return new MapSqlParameterSource();
    }

    public static String normalizePhoneE164(String raw) {
        if (raw == null) {
            return "";
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 10) {
            return "+91" + digits;
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            return "+" + digits;
        }
        String trimmed = raw.trim();
        return trimmed.startsWith("+") ? trimmed : "+" + digits;
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 4) {
            return "****";
        }
        return "******" + phone.substring(phone.length() - 4);
    }

    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "***";
        }
        int at = email.indexOf('@');
        if (at == 0) {
            return "***" + email.substring(at);
        }
        String prefix = at <= 2 ? email.substring(0, 1) : email.substring(0, 2);
        return prefix + "***" + email.substring(at);
    }
}
