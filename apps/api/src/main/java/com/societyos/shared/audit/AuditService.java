package com.societyos.shared.audit;

import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tamper-evident hash-chained audit trail service.
 * Writes execute in {@link Propagation#REQUIRES_NEW} so security and compliance events
 * are preserved even if an outer business transaction fails and rolls back.
 */
@Service
public class AuditService {

    private static final String COL_ACTION = "action";
    private static final String COL_SUMMARY = "summary";
    private static final String COL_DETAILS = "details";
    private static final String COL_ACTOR_USER_ID = "actor_user_id";
    private static final String COL_ACTOR_ROLE = "actor_role";
    private static final String COL_ACTOR_NAME = "actor_name";
    private static final String COL_RESOURCE_TYPE = "resource_type";
    private static final String COL_RESOURCE_ID = "resource_id";
    private static final String COL_CORRELATION_ID = "correlation_id";
    private static final String COL_PREV_HASH = "prev_hash";
    private static final String COL_ENTRY_HASH = "entry_hash";

    private static final String SQL_LAST_HASH = "SELECT entry_hash FROM audit_log ORDER BY created_at DESC LIMIT 1";
    private static final String SQL_CHECK_SOCIETY_EXISTS = "SELECT 1 FROM society WHERE id = :id";
    private static final String SQL_CHECK_USER_EXISTS = "SELECT 1 FROM user_account WHERE id = :id";
    private static final String SQL_INSERT_AUDIT = """
        INSERT INTO audit_log (id, society_id, actor_user_id, actor_role, actor_name, action, resource_type, resource_id, summary, details, correlation_id, prev_hash, entry_hash, created_at)
        VALUES (:id, :societyId, :actorUserId, :actorRole, :actorName, :action, :resourceType, :resourceId, :summary, :details, :correlationId, :prevHash, :entryHash, :createdAt)
        """;
    private static final String SQL_LIST_BY_SOCIETY = """
        SELECT id, society_id, actor_user_id, actor_role, actor_name, action, resource_type, resource_id, summary, details, correlation_id, prev_hash, entry_hash, created_at
        FROM audit_log
        WHERE society_id = :societyId
        ORDER BY created_at DESC
        LIMIT :limit
        """;
    private static final String SQL_LIST_GLOBAL = """
        SELECT id, society_id, actor_user_id, actor_role, actor_name, action, resource_type, resource_id, summary, details, correlation_id, prev_hash, entry_hash, created_at
        FROM audit_log
        ORDER BY created_at DESC
        LIMIT :limit
        """;

    private final DbSupport db;

    public AuditService(DbSupport db) {
        this.db = db;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public void record(
            UUID societyId,
            AuditAction action,
            AuditResourceType resourceType,
            String resourceId,
            String summary,
            Map<String, Object> details) {
        record(societyId, action.name(), resourceType.name(), resourceId, summary, details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public void record(
            UUID societyId,
            String action,
            String resourceType,
            String resourceId,
            String summary,
            Map<String, Object> details) {
        ActorPrincipal actor = TenantContext.getCurrentActor();
        UUID rawActorUserId = actor != null ? actor.userId() : null;
        UUID effectiveSocietyId = resolveCommittedFk(SQL_CHECK_SOCIETY_EXISTS, societyId);
        UUID effectiveActorUserId = resolveCommittedFk(SQL_CHECK_USER_EXISTS, rawActorUserId);
        String actorRole = actor != null ? actor.activeRole() : "SYSTEM";
        String actorName = actor != null ? actor.fullName() : "System";

        String prevHash = db.queryList(SQL_LAST_HASH, Map.of(), String.class)
            .stream().findFirst().orElse("GENESIS");

        Instant now = Instant.now();
        String entryHash = DbSupport.sha256Hex(
            prevHash + "|" + societyId + "|" + rawActorUserId + "|" + action + "|" + resourceType + "|" + resourceId + "|" + now
        );

        var params = DbSupport.params()
            .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
            .addValue(ApiConstants.KEY_SOCIETY_ID, effectiveSocietyId)
            .addValue("actorUserId", effectiveActorUserId)
            .addValue("actorRole", actorRole)
            .addValue("actorName", actorName)
            .addValue(COL_ACTION, action)
            .addValue("resourceType", resourceType)
            .addValue("resourceId", resourceId)
            .addValue(COL_SUMMARY, summary)
            .addValue(COL_DETAILS, db.toJsonb(details == null ? Map.of() : details))
            .addValue("correlationId", MDC.get("traceId"))
            .addValue("prevHash", prevHash)
            .addValue("entryHash", entryHash)
            .addValue(ApiConstants.KEY_CREATED_AT, Timestamp.from(now));

        db.update(SQL_INSERT_AUDIT, params);
    }

    private UUID resolveCommittedFk(String sql, UUID candidate) {
        if (candidate == null) {
            return null;
        }
        return db.queryList(sql, Map.of(ApiConstants.KEY_ID, candidate), Integer.class).isEmpty() ? null : candidate;
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public List<Map<String, Object>> listAuditLogs(UUID societyId, int limit) {
        int bounded = Math.clamp(limit, 1, 200);
        String sql = societyId != null ? SQL_LIST_BY_SOCIETY : SQL_LIST_GLOBAL;
        var p = DbSupport.params().addValue("limit", bounded);
        if (societyId != null) {
            p.addValue(ApiConstants.KEY_SOCIETY_ID, societyId);
        }
        return db.queryList(sql, p).stream().map(this::mapAuditRow).toList();
    }

    private Map<String, Object> mapAuditRow(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(row.get(ApiConstants.COL_SOCIETY_ID)));
        out.put(ApiConstants.KEY_USER_ID, DbSupport.str(row.get(COL_ACTOR_USER_ID)));
        out.put("actorUserId", DbSupport.str(row.get(COL_ACTOR_USER_ID)));
        out.put("actorRole", DbSupport.str(row.get(COL_ACTOR_ROLE)));
        out.put("actorName", DbSupport.str(row.get(COL_ACTOR_NAME)));
        out.put(COL_ACTION, DbSupport.str(row.get(COL_ACTION)));
        out.put("resourceType", DbSupport.str(row.get(COL_RESOURCE_TYPE)));
        out.put("resourceId", DbSupport.str(row.get(COL_RESOURCE_ID)));
        out.put(COL_SUMMARY, DbSupport.str(row.get(COL_SUMMARY)));
        out.put(COL_DETAILS, db.parseJsonMap(row.get(COL_DETAILS)));
        out.put("correlationId", DbSupport.str(row.get(COL_CORRELATION_ID)));
        out.put("prevHash", DbSupport.str(row.get(COL_PREV_HASH)));
        out.put("entryHash", DbSupport.str(row.get(COL_ENTRY_HASH)));
        out.put("timestamp", DbSupport.iso(row.get(ApiConstants.COL_CREATED_AT)));
        return out;
    }
}
