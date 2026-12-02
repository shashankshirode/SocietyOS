package com.societyos.shared.featureflags;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.FeatureCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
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
    private static final String SQL_FIND_SOCIETY_META =
        "SELECT name, COALESCE(plan_code, 'FREE_LAUNCH') AS plan_code FROM society WHERE id = :societyId";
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

    /**
     * Resolves canonical catalog entitlements, mobile client aliases, and plan metadata for a society.
     */
    public Map<String, Object> getSocietyEntitlements(UUID societyId) {
        if (societyId == null) {
            throw SocietyOsException.badRequest("SOCIETY_ID_REQUIRED", "societyId is required to resolve feature entitlements");
        }
        var societyRows = db.queryList(SQL_FIND_SOCIETY_META, Map.of(ApiConstants.KEY_SOCIETY_ID, societyId));
        String societyName = societyRows.isEmpty() ? "" : DbSupport.strOrDefault(societyRows.getFirst().get("name"), "");
        String planCode = societyRows.isEmpty()
            ? "FREE_LAUNCH"
            : DbSupport.strOrDefault(societyRows.getFirst().get("plan_code"), "FREE_LAUNCH");

        var rawRows = db.queryList(SQL_LIST_SOCIETY_AND_GLOBAL_FLAGS, Map.of(ApiConstants.KEY_SOCIETY_ID, societyId));
        Map<String, Map<String, Object>> societyRowsByKey = new HashMap<>();
        Map<String, Map<String, Object>> globalRowsByKey = new HashMap<>();
        for (Map<String, Object> row : rawRows) {
            String key = DbSupport.str(row.get(COL_FLAG_KEY));
            if (key == null) {
                continue;
            }
            if (row.get("society_id") != null) {
                societyRowsByKey.put(key, row);
            } else {
                globalRowsByKey.putIfAbsent(key, row);
            }
        }

        List<Map<String, Object>> enabledFeatures = new ArrayList<>();
        List<Map<String, Object>> missingFeatures = new ArrayList<>();
        List<Map<String, Object>> allFeatures = new ArrayList<>();
        Map<String, Boolean> flagsMap = new LinkedHashMap<>();

        for (FeatureCatalog item : FeatureCatalog.values()) {
            Map<String, Object> effectiveRow = societyRowsByKey.getOrDefault(
                item.flagKey(),
                globalRowsByKey.get(item.flagKey())
            );
            boolean enabled = effectiveRow != null
                ? Boolean.TRUE.equals(effectiveRow.get(KEY_ENABLED))
                : !item.flagKey().startsWith(COMMERCIAL_HIDDEN_PREFIX);
            String auditNote = effectiveRow != null ? DbSupport.strOrDefault(effectiveRow.get(COL_AUDIT_NOTE), "") : "";

            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(KEY_FLAG_KEY, item.flagKey());
            entry.put("title", item.title());
            entry.put("description", item.description());
            entry.put(ApiConstants.KEY_CATEGORY, item.category().name());
            entry.put("minimumTier", item.minimumTier().name());
            entry.put(KEY_ENABLED, enabled);
            entry.put("clientAliases", item.clientAliases());
            entry.put(KEY_AUDIT_NOTE, auditNote);

            allFeatures.add(entry);
            if (enabled) {
                enabledFeatures.add(entry);
            } else {
                missingFeatures.add(entry);
            }
            flagsMap.put(item.flagKey(), enabled);
            for (String alias : item.clientAliases()) {
                flagsMap.put(alias, enabled);
            }
        }

        // Preserve any extra non-catalog flags stored in DB (e.g. AUTOMATION flags)
        Map<String, Map<String, Object>> mergedExtra = new LinkedHashMap<>(globalRowsByKey);
        mergedExtra.putAll(societyRowsByKey);
        for (var e : mergedExtra.entrySet()) {
            String key = e.getKey();
            if (FeatureCatalog.fromFlagKey(key).isPresent()) {
                continue;
            }
            Map<String, Object> row = e.getValue();
            boolean enabled = Boolean.TRUE.equals(row.get(KEY_ENABLED));
            flagsMap.put(key, enabled);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(KEY_FLAG_KEY, key);
            entry.put("title", key);
            entry.put("description", DbSupport.strOrDefault(row.get("description"), ""));
            entry.put(ApiConstants.KEY_CATEGORY, DbSupport.strOrDefault(row.get(ApiConstants.KEY_CATEGORY), DEFAULT_CATEGORY));
            entry.put("minimumTier", "CUSTOM");
            entry.put(KEY_ENABLED, enabled);
            entry.put("clientAliases", List.of());
            entry.put(KEY_AUDIT_NOTE, DbSupport.strOrDefault(row.get(COL_AUDIT_NOTE), ""));
            allFeatures.add(entry);
            if (enabled) {
                enabledFeatures.add(entry);
            } else {
                missingFeatures.add(entry);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put(ApiConstants.KEY_SOCIETY_ID, societyId.toString());
        result.put("societyName", societyName);
        result.put("planCode", planCode);
        result.put("enabledCount", enabledFeatures.size());
        result.put("missingCount", missingFeatures.size());
        result.put("totalCount", allFeatures.size());
        result.put("enabledFeatures", enabledFeatures);
        result.put("missingFeatures", missingFeatures);
        result.put("allFeatures", allFeatures);
        result.put("flagsMap", flagsMap);
        return result;
    }
}
