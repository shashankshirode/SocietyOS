package com.societyos.shared.featureflags;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.domain.FeatureCatalog.PlanTier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tenant-scoped, catalog-driven, and global feature flag evaluation and management service.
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

    private static final Map<String, String> FRIENDLY_KEY_TITLES = Map.of(
        "commercialHidden.pricingPage", "Conceal Subscription Pricing Page",
        "commercialHidden.subscriptionBillingUI", "Hide SaaS Subscription & Billing Menus",
        "commercialHidden.upgradePrompts", "Suppress In-App Upgrade Banners"
    );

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
    private static final String SQL_LIST_CATALOG = """
        SELECT flag_key, title, description, category, minimum_tier, client_aliases_json, is_system, sort_order, updated_at
        FROM platform_feature_catalog
        ORDER BY sort_order ASC, title ASC
        """;
    private static final String SQL_FIND_SOCIETY_META =
        "SELECT name, COALESCE(plan_code, 'FREE_LAUNCH') AS plan_code FROM society WHERE id = :societyId";
    private static final String SQL_LIST_ACTIVE_SOCIETY_PLANS =
        "SELECT id, COALESCE(plan_code, 'FREE_LAUNCH') AS plan_code FROM society WHERE status <> 'ARCHIVED'";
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

    public List<Map<String, Object>> listCatalogFeatures() {
        List<Map<String, Object>> rows = db.queryList(SQL_LIST_CATALOG, Map.of());
        if (rows.isEmpty()) {
            List<Map<String, Object>> fallback = new ArrayList<>();
            int sort = 10;
            for (FeatureCatalog item : FeatureCatalog.values()) {
                fallback.add(toCatalogDto(
                    item.flagKey(),
                    item.title(),
                    item.description(),
                    item.category().name(),
                    item.minimumTier().name(),
                    item.clientAliases(),
                    true,
                    sort,
                    null
                ));
                sort += 10;
            }
            return fallback;
        }
        return rows.stream().map(row -> {
            List<String> aliases = db.parseJsonList(row.get("client_aliases_json")).stream()
                .map(Object::toString)
                .filter(s -> !s.isBlank())
                .toList();
            return toCatalogDto(
                DbSupport.str(row.get(COL_FLAG_KEY)),
                DbSupport.str(row.get("title")),
                DbSupport.strOrDefault(row.get("description"), ""),
                DbSupport.strOrDefault(row.get("category"), DEFAULT_CATEGORY),
                PlanTier.fromRaw(DbSupport.str(row.get("minimum_tier"))).name(),
                aliases,
                Boolean.TRUE.equals(row.get("is_system")),
                DbSupport.intVal(row.get("sort_order"), 100),
                DbSupport.iso(row.get(COL_UPDATED_AT))
            );
        }).toList();
    }

    public Map<String, Boolean> resolveFlagsForTier(PlanTier tier) {
        Map<String, Boolean> flags = new LinkedHashMap<>();
        for (Map<String, Object> item : listCatalogFeatures()) {
            String key = DbSupport.str(item.get(KEY_FLAG_KEY));
            if (key == null || key.isBlank()) {
                continue;
            }
            PlanTier minTier = PlanTier.fromRaw(DbSupport.str(item.get("minimumTier")));
            flags.put(key, tier.includes(minTier));
        }
        return flags;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> upsertCatalogFeature(
        String rawFlagKey,
        String title,
        String description,
        String category,
        String minimumTierRaw,
        List<String> clientAliases,
        boolean syncExistingSocieties,
        UUID actorUserId
    ) {
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.length() < 3) {
            throw SocietyOsException.badRequest("FEATURE_TITLE_INVALID", "Feature title must be at least 3 characters");
        }
        String resolvedKey = sanitizeFlagKey(rawFlagKey, cleanTitle);
        String cleanCategory = (category == null || category.isBlank())
            ? DEFAULT_CATEGORY
            : category.trim().toUpperCase(Locale.ROOT);
        PlanTier resolvedTier = PlanTier.fromRaw(minimumTierRaw);
        List<String> sanitizedAliases = clientAliases == null
            ? List.of()
            : clientAliases.stream().map(String::trim).filter(s -> !s.isBlank()).distinct().toList();

        var existing = db.queryList(
            "SELECT sort_order, is_system, client_aliases_json FROM platform_feature_catalog WHERE flag_key = :k",
            Map.of("k", resolvedKey)
        );
        if (existing.isEmpty()) {
            int nextSort = DbSupport.intVal(
                db.queryList("SELECT COALESCE(MAX(sort_order), 130) + 10 AS next_sort FROM platform_feature_catalog", Map.of())
                    .getFirst()
                    .get("next_sort"),
                200
            );
            db.update(
                """
                INSERT INTO platform_feature_catalog
                    (flag_key, title, description, category, minimum_tier, client_aliases_json, is_system, sort_order, updated_at)
                VALUES
                    (:key, :title, :desc, :cat, :tier, :aliases, FALSE, :sortOrder, now())
                """,
                DbSupport.params()
                    .addValue("key", resolvedKey)
                    .addValue("title", cleanTitle)
                    .addValue("desc", description == null ? "" : description.trim())
                    .addValue("cat", cleanCategory)
                    .addValue("tier", resolvedTier.name())
                    .addValue("aliases", db.toJsonb(sanitizedAliases))
                    .addValue("sortOrder", nextSort)
            );
        } else {
            List<String> finalAliases = sanitizedAliases.isEmpty()
                ? db.parseJsonList(existing.getFirst().get("client_aliases_json")).stream().map(Object::toString).toList()
                : sanitizedAliases;
            db.update(
                """
                UPDATE platform_feature_catalog
                SET title = :title,
                    description = :desc,
                    category = :cat,
                    minimum_tier = :tier,
                    client_aliases_json = :aliases,
                    updated_at = now()
                WHERE flag_key = :key
                """,
                DbSupport.params()
                    .addValue("key", resolvedKey)
                    .addValue("title", cleanTitle)
                    .addValue("desc", description == null ? "" : description.trim())
                    .addValue("cat", cleanCategory)
                    .addValue("tier", resolvedTier.name())
                    .addValue("aliases", db.toJsonb(finalAliases))
            );
        }

        int syncedCount = 0;
        if (syncExistingSocieties) {
            for (Map<String, Object> soc : db.queryList(SQL_LIST_ACTIVE_SOCIETY_PLANS, Map.of())) {
                UUID sid = UUID.fromString(soc.get(ApiConstants.KEY_ID).toString());
                PlanTier socTier = PlanTier.fromRaw(DbSupport.str(soc.get("plan_code")));
                boolean shouldEnable = socTier.includes(resolvedTier);
                upsertFlag(
                    sid,
                    resolvedKey,
                    shouldEnable,
                    cleanCategory,
                    "Synced catalog package assignment (" + resolvedTier.name() + ")",
                    actorUserId
                );
                syncedCount++;
            }
        }

        auditService.record(
            null,
            AuditAction.FEATURE_FLAG_UPDATED,
            AuditResourceType.FEATURE_FLAG,
            resolvedKey,
            "Saved catalog feature " + cleanTitle + " (min tier: " + resolvedTier.name() + ")",
            Map.of("minimumTier", resolvedTier.name(), "syncedSocieties", syncedCount)
        );

        Map<String, Object> saved = listCatalogFeatures().stream()
            .filter(item -> resolvedKey.equals(item.get(KEY_FLAG_KEY)))
            .findFirst()
            .orElseGet(() -> toCatalogDto(resolvedKey, cleanTitle, description, cleanCategory, resolvedTier.name(), sanitizedAliases, false, 200, null));
        Map<String, Object> response = new LinkedHashMap<>(saved);
        response.put("syncedSocieties", syncedCount);
        return response;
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
     * Resolves canonical + custom DB catalog entitlements, mobile client aliases, and plan metadata for a society.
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
        PlanTier societyTier = PlanTier.fromRaw(planCode);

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
        Set<String> seenKeys = new LinkedHashSet<>();

        for (Map<String, Object> catItem : listCatalogFeatures()) {
            String key = DbSupport.str(catItem.get(KEY_FLAG_KEY));
            if (key == null || key.isBlank()) {
                continue;
            }
            seenKeys.add(key);
            PlanTier minTier = PlanTier.fromRaw(DbSupport.str(catItem.get("minimumTier")));
            Map<String, Object> effectiveRow = societyRowsByKey.getOrDefault(key, globalRowsByKey.get(key));
            boolean defaultEnabled = !key.startsWith(COMMERCIAL_HIDDEN_PREFIX) && societyTier.includes(minTier);
            boolean enabled = effectiveRow != null
                ? Boolean.TRUE.equals(effectiveRow.get(KEY_ENABLED))
                : defaultEnabled;
            String auditNote = effectiveRow != null ? DbSupport.strOrDefault(effectiveRow.get(COL_AUDIT_NOTE), "") : "";

            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(KEY_FLAG_KEY, key);
            entry.put("title", catItem.get("title"));
            entry.put("description", catItem.get("description"));
            entry.put(ApiConstants.KEY_CATEGORY, catItem.get(ApiConstants.KEY_CATEGORY));
            entry.put("minimumTier", minTier.name());
            entry.put(KEY_ENABLED, enabled);
            @SuppressWarnings("unchecked")
            List<String> aliases = (List<String>) catItem.getOrDefault("clientAliases", List.of());
            entry.put("clientAliases", aliases);
            entry.put(KEY_AUDIT_NOTE, auditNote);

            allFeatures.add(entry);
            if (enabled) {
                enabledFeatures.add(entry);
            } else {
                missingFeatures.add(entry);
            }
            flagsMap.put(key, enabled);
            for (String alias : aliases) {
                flagsMap.put(alias, enabled);
            }
        }

        // Preserve any extra non-catalog flags (e.g. commercialHidden.* / AUTOMATION) with friendly titles
        Map<String, Map<String, Object>> mergedExtra = new LinkedHashMap<>(globalRowsByKey);
        mergedExtra.putAll(societyRowsByKey);
        for (var e : mergedExtra.entrySet()) {
            String key = e.getKey();
            if (seenKeys.contains(key)) {
                continue;
            }
            Map<String, Object> row = e.getValue();
            boolean enabled = Boolean.TRUE.equals(row.get(KEY_ENABLED));
            flagsMap.put(key, enabled);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(KEY_FLAG_KEY, key);
            entry.put("title", formatHumanFeatureTitle(key));
            entry.put("description", DbSupport.strOrDefault(row.get("description"), ""));
            entry.put(ApiConstants.KEY_CATEGORY, DbSupport.strOrDefault(row.get(ApiConstants.KEY_CATEGORY), DEFAULT_CATEGORY));
            entry.put("minimumTier", "FREE_LAUNCH");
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

    private static Map<String, Object> toCatalogDto(
        String flagKey,
        String title,
        String description,
        String category,
        String minimumTier,
        List<String> aliases,
        boolean isSystem,
        int sortOrder,
        String updatedAt
    ) {
        PlanTier minTier = PlanTier.fromRaw(minimumTier);
        List<String> includedPackages = new ArrayList<>();
        for (PlanTier tier : PlanTier.values()) {
            if (tier.includes(minTier)) {
                includedPackages.add(tier.name());
            }
        }
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put(KEY_FLAG_KEY, flagKey);
        dto.put("title", title);
        dto.put("description", description == null ? "" : description);
        dto.put(ApiConstants.KEY_CATEGORY, category);
        dto.put("minimumTier", minTier.name());
        dto.put("clientAliases", aliases);
        dto.put("isSystem", isSystem);
        dto.put("sortOrder", sortOrder);
        dto.put("includedPackages", includedPackages);
        if (updatedAt != null) {
            dto.put(KEY_UPDATED_AT, updatedAt);
        }
        return dto;
    }

    private static String sanitizeFlagKey(String rawFlagKey, String title) {
        String source = (rawFlagKey != null && !rawFlagKey.isBlank()) ? rawFlagKey.trim() : title.trim();
        if (rawFlagKey != null && rawFlagKey.contains(".")) {
            return rawFlagKey.trim().replaceAll("[^a-zA-Z0-9._-]", "");
        }
        String camel = toLowerCamel(source);
        return "module." + (camel.isEmpty() ? "customFeature" : camel);
    }

    private static String toLowerCamel(String input) {
        String[] parts = input.split("[^a-zA-Z0-9]+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (sb.isEmpty()) {
                sb.append(part.substring(0, 1).toLowerCase(Locale.ROOT)).append(part.substring(1));
            } else {
                sb.append(part.substring(0, 1).toUpperCase(Locale.ROOT)).append(part.substring(1));
            }
        }
        return sb.toString();
    }

    private static String formatHumanFeatureTitle(String key) {
        if (FRIENDLY_KEY_TITLES.containsKey(key)) {
            return FRIENDLY_KEY_TITLES.get(key);
        }
        String tail = key.contains(".") ? key.substring(key.lastIndexOf('.') + 1) : key;
        String spaced = tail.replaceAll("([A-Z])", " $1").replace('_', ' ').replace('-', ' ').trim();
        if (spaced.isEmpty()) return "Platform Setting";
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }
}
