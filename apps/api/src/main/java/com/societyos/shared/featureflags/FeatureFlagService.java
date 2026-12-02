package com.societyos.shared.featureflags;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tenant-scoped and global feature flag evaluation and management service.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class FeatureFlagService {

    private static final UUID GLOBAL_SCOPE_UUID = new UUID(0L, 0L);
    private static final String COMMERCIAL_HIDDEN_PREFIX = "commercialHidden.";
    private static final String DEFAULT_CATEGORY = "MODULE";
    private static final String COL_FLAG_KEY = "flag_key";
    private static final String COL_AUDIT_NOTE = "audit_note";
    private static final String COL_UPDATED_AT = "updated_at";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_FLAG_KEY = "flagKey";
    private static final String KEY_AUDIT_NOTE = "auditNote";
    private static final String KEY_UPDATED_AT = "updatedAt";
    private static final String KEY_KEY = "key";

    private static final String SQL_FIND_SOCIETY_FLAG =
        "SELECT enabled FROM feature_flag WHERE society_id = :societyId AND flag_key = :key";
    private static final String SQL_FIND_GLOBAL_FLAG =
        "SELECT enabled FROM feature_flag WHERE society_id IS NULL AND flag_key = :key";
    private static final String SQL_LIST_SOCIETY_AND_GLOBAL_FLAGS = """
        SELECT id, society_id, flag_key, enabled, category, description, audit_note, updated_at
        FROM feature_flag
        WHERE society_id = :societyId OR society_id IS NULL
        ORDER BY category, flag_key
        """;
    private static final String SQL_LIST_ALL_FLAGS = """
        SELECT id, society_id, flag_key, enabled, category, description, audit_note, updated_at
        FROM feature_flag
        ORDER BY category, flag_key
        """;
    private static final String SQL_FIND_FLAG_BY_SCOPE =
        "SELECT id FROM feature_flag WHERE COALESCE(society_id, :globalScope) = :scope AND flag_key = :key";
    private static final String SQL_INSERT_FLAG = """
        INSERT INTO feature_flag (id, society_id, flag_key, enabled, category, audit_note, updated_by, updated_at)
        VALUES (:id, :societyId, :key, :enabled, :category, :note, :actorId, now())
        """;
    private static final String SQL_UPDATE_FLAG =
        "UPDATE feature_flag SET enabled = :enabled, audit_note = :note, updated_by = :actorId, updated_at = now() WHERE id = :id";

    private final DbSupport db;
    private final AuditService auditService;

    public FeatureFlagService(DbSupport db, AuditService auditService) {
        this.db = db;
        this.auditService = auditService;
    }

    public boolean isEnabled(UUID societyId, String flagKey) {
        if (societyId != null) {
            var socRows = db.queryList(
                SQL_FIND_SOCIETY_FLAG,
                Map.of(ApiConstants.KEY_SOCIETY_ID, societyId, KEY_KEY, flagKey),
                Boolean.class
            );
            if (!socRows.isEmpty()) {
                return Boolean.TRUE.equals(socRows.getFirst());
            }
        }
        var globalRows = db.queryList(SQL_FIND_GLOBAL_FLAG, Map.of(KEY_KEY, flagKey), Boolean.class);
        if (!globalRows.isEmpty()) {
            return Boolean.TRUE.equals(globalRows.getFirst());
        }
        return !flagKey.startsWith(COMMERCIAL_HIDDEN_PREFIX);
    }

    public void requireEnabled(UUID societyId, String flagKey) {
        if (!isEnabled(societyId, flagKey)) {
            throw SocietyOsException.of(
                ErrorCode.FEATURE_DISABLED,
                "Module or feature is disabled by society configuration: " + flagKey
            );
        }
    }

    public List<Map<String, Object>> listFlags(UUID societyId) {
        String sql = societyId != null ? SQL_LIST_SOCIETY_AND_GLOBAL_FLAGS : SQL_LIST_ALL_FLAGS;
        var p = societyId != null ? Map.of(ApiConstants.KEY_SOCIETY_ID, societyId) : Map.<String, Object>of();
        return db.queryList(sql, p).stream().map(row -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
            m.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(row.get(ApiConstants.COL_SOCIETY_ID)));
            m.put(KEY_FLAG_KEY, DbSupport.str(row.get(COL_FLAG_KEY)));
            m.put(KEY_KEY, DbSupport.str(row.get(COL_FLAG_KEY)));
            m.put(KEY_ENABLED, DbSupport.boolVal(row.get(KEY_ENABLED), true));
            m.put(ApiConstants.KEY_CATEGORY, DbSupport.str(row.get(ApiConstants.KEY_CATEGORY)));
            m.put(ApiConstants.KEY_DESCRIPTION, DbSupport.str(row.get(ApiConstants.KEY_DESCRIPTION)));
            m.put(KEY_AUDIT_NOTE, DbSupport.str(row.get(COL_AUDIT_NOTE)));
            m.put(KEY_UPDATED_AT, DbSupport.iso(row.get(COL_UPDATED_AT)));
            return m;
        }).toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> upsertFlag(UUID societyId, String flagKey, boolean enabled, String category, String auditNote, UUID actorUserId) {
        UUID scopeUuid = societyId != null ? societyId : GLOBAL_SCOPE_UUID;
        var existing = db.queryList(
            SQL_FIND_FLAG_BY_SCOPE,
            Map.of("globalScope", GLOBAL_SCOPE_UUID, "scope", scopeUuid, KEY_KEY, flagKey),
            UUID.class
        );
        UUID id;
        if (existing.isEmpty()) {
            id = UUID.randomUUID();
            db.update(
                SQL_INSERT_FLAG,
                DbSupport.params()
                    .addValue(ApiConstants.KEY_ID, id)
                    .addValue(ApiConstants.KEY_SOCIETY_ID, societyId)
                    .addValue(KEY_KEY, flagKey)
                    .addValue(KEY_ENABLED, enabled)
                    .addValue(ApiConstants.KEY_CATEGORY, category == null ? DEFAULT_CATEGORY : category)
                    .addValue("note", auditNote)
                    .addValue("actorId", actorUserId)
            );
        } else {
            id = existing.getFirst();
            db.update(
                SQL_UPDATE_FLAG,
                DbSupport.params()
                    .addValue(ApiConstants.KEY_ID, id)
                    .addValue(KEY_ENABLED, enabled)
                    .addValue("note", auditNote)
                    .addValue("actorId", actorUserId)
            );
        }
        auditService.record(
            societyId,
            AuditAction.FEATURE_FLAG_UPDATED,
            AuditResourceType.FEATURE_FLAG,
            flagKey,
            "Updated feature flag " + flagKey + " -> " + enabled,
            Map.of(KEY_ENABLED, enabled, KEY_AUDIT_NOTE, auditNote == null ? "" : auditNote)
        );
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, id.toString());
        out.put(ApiConstants.KEY_SOCIETY_ID, societyId != null ? societyId.toString() : null);
        out.put(KEY_FLAG_KEY, flagKey);
        out.put(KEY_ENABLED, enabled);
        out.put(KEY_AUDIT_NOTE, auditNote);
        return out;
    }
}
