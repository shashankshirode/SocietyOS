package com.societyos.shared.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.domain.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Request-level idempotency store preventing duplicate execution on network retries.
 */
@Service
public class IdempotencyService {

    private static final Logger LOG = LoggerFactory.getLogger(IdempotencyService.class);

    private static final String SQL_FIND_REPLAY = """
        SELECT request_hash, response_body
        FROM idempotency_record
        WHERE idempotency_key = :key AND actor_id = :actorId AND endpoint = :endpoint AND expires_at > now()
        """;

    private static final String SQL_INSERT_RECORD = """
        INSERT INTO idempotency_record (id, idempotency_key, actor_id, endpoint, request_hash, response_status, response_body)
        VALUES (:id, :key, :actorId, :endpoint, :hash, :status, :body)
        ON CONFLICT (idempotency_key, actor_id, endpoint) DO NOTHING
        """;

    private final DbSupport db;

    public IdempotencyService(DbSupport db) {
        this.db = db;
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public Optional<Map<String, Object>> findReplay(
            String idempotencyKey, String actorId, String endpoint, Object requestPayload) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        String reqHash = DbSupport.sha256Hex(serializeSafe(requestPayload));
        var rows = db.queryList(
            SQL_FIND_REPLAY,
            Map.of("key", idempotencyKey, "actorId", actorId, "endpoint", endpoint)
        );
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        var row = rows.getFirst();
        String storedHash = DbSupport.str(row.get("request_hash"));
        if (!reqHash.equals(storedHash)) {
            throw SocietyOsException.of(
                ErrorCode.IDEMPOTENCY_CONFLICT,
                "Idempotency-Key reused with a different request payload"
            );
        }
        return Optional.of(db.parseJsonMap(row.get("response_body")));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public void store(
            String idempotencyKey, String actorId, String endpoint, Object requestPayload, int status, Object responseBody) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        String reqHash = DbSupport.sha256Hex(serializeSafe(requestPayload));
        db.update(
            SQL_INSERT_RECORD,
            DbSupport.params()
                .addValue(ApiConstants.KEY_ID, UUID.randomUUID())
                .addValue("key", idempotencyKey)
                .addValue("actorId", actorId)
                .addValue("endpoint", endpoint)
                .addValue("hash", reqHash)
                .addValue(ApiConstants.KEY_STATUS, status)
                .addValue("body", db.toJsonb(responseBody))
        );
    }

    private String serializeSafe(Object payload) {
        try {
            return payload == null ? "" : db.mapper().writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            LOG.debug("Falling back to string representation for idempotency payload hash", ex);
            return String.valueOf(payload);
        }
    }
}
