package com.societyos.gate.application;

import com.societyos.gate.domain.GateEnums.OfflineSyncStatus;
import com.societyos.gate.domain.GateEnums.PassStatus;
import com.societyos.gate.domain.GateEnums.WatchlistSeverity;
import com.societyos.gate.infrastructure.GateOperationsRepository;
import com.societyos.gate.infrastructure.VisitorPassRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.domain.NotificationEnums.NotificationCategory;
import com.societyos.shared.domain.NotificationEnums.NotificationPriority;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.idempotency.IdempotencyService;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.notifications.NotificationService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Core service managing visitor passes, watchlist checks, gate entries/exits,
 * offline guard synchronization with conflict detection, parcel OTP handovers, and shift handovers.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class GateVisitorService {

    private static final String[] GATE_STAFF_GUARD_ROLES = {
        ApiConstants.ROLE_SECURITY_GUARD,
        ApiConstants.ROLE_SECURITY_SUPERVISOR,
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String KEY_GATE_NAME = "gateName";
    private static final String KEY_CLIENT_EVENT_ID = "clientEventId";
    private static final String KEY_PASS_ID = "passId";
    private static final String KEY_PERSON_NAME = "personName";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_VEHICLE_NUMBER = "vehicleNumber";
    private static final String KEY_PURPOSE = "purpose";
    private static final String KEY_PASS_CODE = "passCode";

    private final VisitorPassRepository passRepository;
    private final GateOperationsRepository operationsRepository;
    private final TenantScopeSupport tenantScope;
    private final AuditService auditService;
    private final IdempotencyService idempotencyService;
    private final NotificationService notificationService;
    private final FeatureFlagService featureFlagService;

    public GateVisitorService(
            VisitorPassRepository passRepository,
            GateOperationsRepository operationsRepository,
            TenantScopeSupport tenantScope,
            AuditService auditService,
            IdempotencyService idempotencyService,
            NotificationService notificationService,
            FeatureFlagService featureFlagService) {
        this.passRepository = passRepository;
        this.operationsRepository = operationsRepository;
        this.tenantScope = tenantScope;
        this.auditService = auditService;
        this.idempotencyService = idempotencyService;
        this.notificationService = notificationService;
        this.featureFlagService = featureFlagService;
    }

    public List<Map<String, Object>> listVisitorPasses(String status, String unitId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.VISITOR_PASSES.flagKey());
        boolean isGuardOrAdmin = actor.hasAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID filterUnit = isGuardOrAdmin
            ? (unitId != null ? tenantScope.resolveUnitIdNullable(sid, unitId) : null)
            : actor.unitId();
        return passRepository.listPassesScoped(sid, filterUnit, status, actor.societyName());
    }

    public Map<String, Object> getPass(String passId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(passId, KEY_PASS_ID);
        boolean isGuardOrAdmin = actor.hasAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return passRepository.getPassScoped(sid, id, isGuardOrAdmin ? null : actor.unitId(), actor.societyName());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public PassCreationOutcome createVisitorPass(String idempotencyKey, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.VISITOR_PASSES.flagKey());
        Map<String, Object> payload = DbSupport.safeBody(body);
        var replay = idempotencyService.findReplay(idempotencyKey, actor.userId().toString(), "/api/v1/visitors", payload);
        if (replay.isPresent()) {
            return new PassCreationOutcome(replay.get(), true);
        }

        UUID unitId = actor.unitId();
        if (payload.get(ApiConstants.KEY_UNIT_ID) != null && actor.hasAnyRole(ApiConstants.GATE_STAFF_ROLES)) {
            UUID resolved = tenantScope.resolveUnitIdNullable(sid, DbSupport.str(payload.get(ApiConstants.KEY_UNIT_ID)));
            if (resolved != null) {
                unitId = resolved;
            }
        }
        if (unitId == null) {
            throw SocietyOsException.of(ErrorCode.UNIT_NUMBER_REQUIRED, "Resident unit is required to issue a visitor pass");
        }
        String unitLabel = passRepository.requireUnitNumber(sid, unitId);
        UUID id = UUID.randomUUID();
        String passCode = CodeGenerator.nextSixDigitCode();
        String qrToken = "qr-" + sid.toString().substring(0, 6) + "-" + passCode;

        Map<String, Object> created = passRepository.insertVisitorPass(
            id, sid, unitId, unitLabel, actor.userId(),
            DbSupport.strOrDefault(payload.get("visitorName"), DbSupport.strOrDefault(payload.get(ApiConstants.KEY_NAME), "Guest Visitor")),
            DbSupport.str(payload.get("visitorPhone")),
            DbSupport.strOrDefault(payload.get("visitorType"), "GUEST"),
            DbSupport.str(payload.get("companyName")),
            DbSupport.strOrDefault(payload.get(KEY_PURPOSE), "Personal Visit"),
            DbSupport.str(payload.get(KEY_VEHICLE_NUMBER)),
            passCode, qrToken,
            DbSupport.boolVal(payload.get("isFrequent"), false),
            actor.societyName()
        );
        idempotencyService.store(idempotencyKey, actor.userId().toString(), "/api/v1/visitors", payload, 201, created);
        auditService.record(
            sid, AuditAction.VISITOR_PASS_CREATED, AuditResourceType.VISITOR_PASS, id.toString(),
            "Created visitor pass for unit " + unitLabel, Map.of(KEY_PASS_CODE, passCode)
        );
        return new PassCreationOutcome(created, false);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> cancelPass(String passId) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(passId, KEY_PASS_ID);
        boolean isGuardOrAdmin = actor.hasAnyRole(ApiConstants.GATE_STAFF_ROLES);
        var passRow = passRepository.lockPassForCancel(sid, id, isGuardOrAdmin ? null : actor.unitId());
        if (PassStatus.CHECKED_IN.name().equals(passRow.get(ApiConstants.KEY_STATUS))) {
            throw SocietyOsException.conflict("Cannot cancel a pass that has already checked in");
        }
        passRepository.cancelPass(sid, id);
        return Map.of(ApiConstants.KEY_ID, id.toString(), ApiConstants.KEY_STATUS, PassStatus.CANCELLED.name());
    }

    public Map<String, Object> gateDashboard() {
        TenantContext.requireAnyRole(GATE_STAFF_GUARD_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();

        var logs = operationsRepository.listRecentEntries(sid);
        var offlineQueue = operationsRepository.listRecentOfflineQueue(sid);

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put(ApiConstants.KEY_ID, actor.userId().toString());
        profile.put(ApiConstants.KEY_NAME, actor.fullName());
        profile.put(KEY_GATE_NAME, actor.gateName() != null ? actor.gateName() : ApiConstants.DEFAULT_GATE_NAME);
        profile.put("shiftLabel", actor.shiftLabel() != null ? actor.shiftLabel() : "Active Shift");
        profile.put("societyName", actor.societyName());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("profile", profile);
        out.put("activityLogs", logs);
        out.put("offlineQueue", offlineQueue);
        out.put("offlinePendingCount", offlineQueue.stream().filter(i -> !OfflineSyncStatus.SYNCED.name().equals(i.get("syncStatus"))).count());
        return out;
    }

    public Map<String, Object> verifyPass(Map<String, Object> body) {
        TenantContext.requireAnyRole(GATE_STAFF_GUARD_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String code = DbSupport.strOrDefault(payload.get(KEY_PASS_CODE), DbSupport.strOrDefault(payload.get("code"), DbSupport.str(payload.get("qrToken"))));
        var pass = passRepository.verifyPassByCode(sid, code);
        String status = DbSupport.str(pass.get(ApiConstants.KEY_STATUS));
        var watchlistHits = operationsRepository.checkWatchlist(
            sid,
            DbSupport.str(pass.get("visitor_name")),
            DbSupport.str(pass.get("visitor_phone")),
            DbSupport.str(pass.get("vehicle_number"))
        );
        Map<String, Object> out = passRepository.mapVisitorPass(pass, DbSupport.strOrDefault(actor.societyName(), "Society"));
        out.put("valid", PassStatus.EXPECTED.name().equals(status) && watchlistHits.isEmpty());
        out.put("watchlistAlert", !watchlistHits.isEmpty());
        out.put("watchlistMatches", watchlistHits);
        return out;
    }

    /**
     * Checks in visitor or walk-in using {@link Isolation#REPEATABLE_READ} with pessimistic locking
     * on the pass row so concurrent guard devices cannot check in the same one-time pass twice.
     */
    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> recordGateEntry(Map<String, Object> body) {
        TenantContext.requireAnyRole(GATE_STAFF_GUARD_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);

        UUID passId = DbSupport.tryParseUuid(DbSupport.str(payload.get(KEY_PASS_ID)));
        String personName = DbSupport.strOrDefault(payload.get(KEY_PERSON_NAME), DbSupport.strOrDefault(payload.get("visitorName"), "Walk-in Visitor"));
        String phone = DbSupport.str(payload.get(KEY_PHONE));
        String vehicle = DbSupport.str(payload.get(KEY_VEHICLE_NUMBER));
        String flatLabel = DbSupport.strOrDefault(payload.get("flatNumber"), DbSupport.strOrDefault(payload.get(ApiConstants.KEY_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL));
        UUID unitId = tenantScope.resolveUnitIdNullable(sid, flatLabel);

        var watchlistHits = operationsRepository.checkWatchlist(sid, personName, phone, vehicle);
        if (!watchlistHits.isEmpty()) {
            notificationService.broadcastSocietyRole(
                sid, List.of(ApiConstants.ROLE_SECURITY_SUPERVISOR, ApiConstants.ROLE_SOCIETY_ADMIN),
                "Watchlist Security Alert at Gate", personName + " matched active watchlist entry",
                NotificationCategory.EMERGENCY, NotificationPriority.CRITICAL
            );
            throw SocietyOsException.forbidden("Entry blocked by Security Watchlist: " + watchlistHits.getFirst().get(ApiConstants.KEY_REASON));
        }

        if (passId != null) {
            var pass = passRepository.lockPassById(sid, passId);
            String st = DbSupport.str(pass.get(ApiConstants.KEY_STATUS));
            if (PassStatus.CANCELLED.name().equals(st) || PassStatus.DENIED.name().equals(st) || PassStatus.EXPIRED.name().equals(st)) {
                throw SocietyOsException.of(ErrorCode.INVALID_STATUS, "Visitor pass is " + st + " and cannot be checked in", HttpStatus.UNPROCESSABLE_ENTITY);
            }
            if (PassStatus.CHECKED_IN.name().equals(st) && !DbSupport.boolVal(pass.get("is_frequent"), false)) {
                throw SocietyOsException.conflict("Visitor pass already checked in");
            }
            passRepository.markPassCheckedIn(sid, passId, DbSupport.strOrDefault(payload.get(KEY_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME), actor.userId());
            personName = DbSupport.strOrDefault(pass.get("visitor_name"), personName);
            flatLabel = DbSupport.strOrDefault(pass.get(ApiConstants.COL_UNIT_LABEL), flatLabel);
            unitId = (UUID) pass.get(ApiConstants.COL_UNIT_ID);
        }

        String gateName = DbSupport.strOrDefault(payload.get(KEY_GATE_NAME), actor.gateName() != null ? actor.gateName() : ApiConstants.DEFAULT_GATE_NAME);
        var entry = operationsRepository.insertGateEntry(
            sid, passId, unitId, flatLabel, personName, phone,
            DbSupport.strOrDefault(payload.get("entryType"), "VISITOR"),
            gateName, vehicle, actor.userId(), actor.fullName(),
            passId == null,
            passId != null ? "PRE_APPROVED" : DbSupport.strOrDefault(payload.get("approvalStatus"), "RESIDENT_VERIFIED")
        );
        auditService.record(
            sid, AuditAction.GATE_ENTRY_RECORDED, AuditResourceType.GATE_ENTRY, DbSupport.str(entry.get(ApiConstants.KEY_ID)),
            personName + " entered unit " + flatLabel, Map.of()
        );
        return entry;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> recordExit(String entryId, String passId) {
        TenantContext.requireAnyRole(
            ApiConstants.ROLE_SECURITY_GUARD,
            ApiConstants.ROLE_SECURITY_SUPERVISOR,
            ApiConstants.ROLE_SOCIETY_ADMIN,
            ApiConstants.ROLE_RESIDENT_OWNER,
            ApiConstants.ROLE_SUPER_ADMIN
        );
        UUID sid = TenantContext.requireSocietyId();
        UUID targetId = DbSupport.requireUuid(entryId != null ? entryId : passId, "targetId");

        var passOpt = passRepository.lockPassStatusOptional(sid, targetId);
        if (passOpt.isPresent()) {
            if (PassStatus.CHECKED_OUT.name().equals(passOpt.get().get(ApiConstants.KEY_STATUS))) {
                throw SocietyOsException.conflict("Visitor already checked out");
            }
            passRepository.markPassCheckedOut(sid, targetId);
            operationsRepository.completeGateEntriesByPass(sid, targetId);
            return Map.of(ApiConstants.KEY_ID, targetId.toString(), ApiConstants.KEY_STATUS, PassStatus.CHECKED_OUT.name());
        }

        int updated = operationsRepository.completeGateEntryById(sid, targetId);
        if (updated == 0) {
            throw SocietyOsException.conflict("Gate entry not found or already exited");
        }
        return Map.of(ApiConstants.KEY_ID, targetId.toString(), ApiConstants.KEY_STATUS, ApiConstants.STATUS_COMPLETED);
    }

    /**
     * Synchronizes offline buffered guard events within {@link Isolation#REPEATABLE_READ}
     * guaranteeing idempotent {@code clientEventId} replay and deterministic pass-cancellation conflicts.
     */
    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> syncOfflineBatch(Map<String, Object> body) {
        TenantContext.requireAnyRole(GATE_STAFF_GUARD_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);

        List<Map<String, Object>> events = DbSupport.toMapList(payload.getOrDefault("items", payload.get("events")));
        List<Map<String, Object>> synced = new ArrayList<>();
        List<Map<String, Object>> conflicts = new ArrayList<>();

        for (Map<String, Object> ev : events) {
            String clientEventId = DbSupport.strOrDefault(ev.get(KEY_CLIENT_EVENT_ID), DbSupport.strOrDefault(ev.get(ApiConstants.KEY_ID), UUID.randomUUID().toString()));
            String actionType = DbSupport.strOrDefault(ev.get("actionType"), "CHECK_IN");
            String gateName = DbSupport.strOrDefault(ev.get(KEY_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME);
            Instant clientTs = parseInstantOrNow(DbSupport.str(ev.get("createdAtClient")));

            var dupOpt = operationsRepository.findOfflineDuplicate(sid, clientEventId);
            if (dupOpt.isPresent()) {
                synced.add(Map.of(KEY_CLIENT_EVENT_ID, clientEventId, ApiConstants.KEY_STATUS, OfflineSyncStatus.DUPLICATE_IGNORED.name(), ApiConstants.KEY_ID, DbSupport.str(dupOpt.get().get(ApiConstants.KEY_ID))));
                continue;
            }

            UUID passId = DbSupport.tryParseUuid(DbSupport.str(ev.get(KEY_PASS_ID)));
            String conflictReason = detectOfflineConflict(sid, passId);
            UUID itemId = UUID.randomUUID();
            OfflineSyncStatus syncStatus = conflictReason == null ? OfflineSyncStatus.SYNCED : OfflineSyncStatus.CONFLICT;
            UUID serverEntryId = null;

            if (conflictReason == null) {
                String unitLabel = DbSupport.strOrDefault(ev.get(ApiConstants.KEY_UNIT_LABEL), DbSupport.strOrDefault(ev.get("flatNumber"), ApiConstants.DEFAULT_UNIT_LABEL));
                UUID resolvedUnitId = tenantScope.resolveUnitIdNullable(sid, unitLabel);
                serverEntryId = operationsRepository.insertOfflineGateEntry(
                    sid, passId, resolvedUnitId, unitLabel,
                    DbSupport.strOrDefault(ev.get(KEY_PERSON_NAME), "Offline Visitor"),
                    actionType, gateName, actor.userId(), actor.fullName(), clientEventId, clientTs
                );
                synced.add(Map.of(
                    ApiConstants.KEY_ID, itemId.toString(),
                    KEY_CLIENT_EVENT_ID, clientEventId,
                    "serverEntryId", String.valueOf(serverEntryId),
                    ApiConstants.KEY_STATUS, OfflineSyncStatus.SYNCED.name()
                ));
            } else {
                conflicts.add(Map.of(ApiConstants.KEY_ID, itemId.toString(), KEY_CLIENT_EVENT_ID, clientEventId, "conflictReason", conflictReason));
            }

            operationsRepository.insertOfflineSyncItem(
                itemId, sid, clientEventId, DbSupport.strOrDefault(ev.get("deviceId"), "guard-handheld"),
                gateName, actionType, ev, syncStatus, conflictReason, serverEntryId, actor.userId(), clientTs
            );
        }

        auditService.record(
            sid, AuditAction.GATE_OFFLINE_SYNC, AuditResourceType.GATE_SYNC, sid.toString(),
            "Synced " + synced.size() + " items, " + conflicts.size() + " conflicts", Map.of()
        );
        return Map.of("syncedCount", synced.size(), "conflictCount", conflicts.size(), "synced", synced, "conflicts", conflicts);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> resolveOfflineConflict(String itemId, Map<String, Object> body) {
        TenantContext.requireAnyRole(GATE_STAFF_GUARD_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(itemId, "itemId");
        String resolution = DbSupport.strOrDefault(DbSupport.safeBody(body).get("resolution"), "OVERRIDDEN_BY_SUPERVISOR");
        operationsRepository.resolveOfflineConflict(sid, id, resolution);
        return Map.of("resolved", true, ApiConstants.KEY_ID, itemId);
    }

    public List<Map<String, Object>> listWatchlist() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return operationsRepository.listWatchlist(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> addWatchlist(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.ROLE_SECURITY_SUPERVISOR, ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY, ApiConstants.ROLE_SUPER_ADMIN);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        WatchlistSeverity severity = DbSupport.enumOrDefault(payload.get("severity"), WatchlistSeverity.class, WatchlistSeverity.HIGH);
        operationsRepository.insertWatchlistEntry(
            id, sid,
            DbSupport.strOrDefault(payload.get(KEY_PERSON_NAME), "Flagged Person"),
            DbSupport.str(payload.get(KEY_PHONE)),
            DbSupport.str(payload.get(KEY_VEHICLE_NUMBER)),
            DbSupport.strOrDefault(payload.get(ApiConstants.KEY_REASON), "Security restriction"),
            severity,
            TenantContext.requireActor().userId()
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), "active", true);
    }

    public List<Map<String, Object>> listParcels() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        boolean fullAccess = actor.hasAnyRole(GATE_STAFF_GUARD_ROLES);
        return operationsRepository.listParcelsScoped(sid, fullAccess ? null : actor.unitId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createParcel(Map<String, Object> body) {
        TenantContext.requireAnyRole(GATE_STAFF_GUARD_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        String unitLabel = DbSupport.strOrDefault(payload.get(ApiConstants.KEY_UNIT_LABEL), actor.unitLabel() != null ? actor.unitLabel() : ApiConstants.DEFAULT_UNIT_LABEL);
        UUID unitId = tenantScope.resolveUnitIdNullable(sid, unitLabel);
        if (unitId == null) {
            throw SocietyOsException.notFound("Target unit not found");
        }
        String otp = CodeGenerator.nextFourDigitOtp();
        return operationsRepository.insertParcel(
            UUID.randomUUID(), sid, unitId, unitLabel,
            DbSupport.strOrDefault(payload.get("carrierName"), "Courier"),
            DbSupport.str(payload.get("trackingNumber")),
            DbSupport.strOrDefault(payload.get("parcelType"), "PACKAGE"),
            DbSupport.str(payload.get(ApiConstants.KEY_DESCRIPTION)),
            otp, actor.userId(),
            DbSupport.strOrDefault(payload.get(KEY_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME)
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> handoverParcel(String parcelId, Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(parcelId, "parcelId");
        boolean fullAccess = actor.hasAnyRole(GATE_STAFF_GUARD_ROLES);
        var parcel = operationsRepository.lockParcelForHandover(sid, id, fullAccess ? null : actor.unitId());

        Map<String, Object> payload = DbSupport.safeBody(body);
        String providedOtp = DbSupport.str(payload.get("otpCode"));
        String expectedOtp = DbSupport.str(parcel.get("otp_code"));
        if (providedOtp != null && !providedOtp.isBlank() && (expectedOtp == null
                || !MessageDigest.isEqual(expectedOtp.getBytes(StandardCharsets.UTF_8), providedOtp.trim().getBytes(StandardCharsets.UTF_8)))) {
            throw SocietyOsException.of(ErrorCode.INVALID_OTP, "Collection OTP does not match", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return operationsRepository.completeParcelHandover(sid, id, DbSupport.strOrDefault(payload.get("collectedByName"), "Resident"));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> shiftHandover(Map<String, Object> body) {
        TenantContext.requireAnyRole(GATE_STAFF_GUARD_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> payload = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        operationsRepository.insertShiftHandover(
            id, sid,
            DbSupport.strOrDefault(payload.get(KEY_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME),
            actor.userId(), actor.fullName(),
            DbSupport.strOrDefault(payload.get("incomingGuardName"), "Relieving Guard"),
            DbSupport.intVal(payload.get("pendingParcelsCount"), 0),
            DbSupport.intVal(payload.get("activeVisitorsCount"), 0),
            DbSupport.intVal(payload.get("openIncidentsCount"), 0),
            DbSupport.str(payload.get(ApiConstants.KEY_NOTES))
        );
        return Map.of(ApiConstants.KEY_ID, id.toString(), "acknowledged", true);
    }

    private String detectOfflineConflict(UUID sid, UUID passId) {
        if (passId == null) {
            return null;
        }
        var statusOpt = passRepository.findPassStatusForConflict(sid, passId);
        if (statusOpt.isEmpty()) {
            return "PASS_NOT_FOUND";
        }
        String st = statusOpt.get();
        if (PassStatus.CANCELLED.name().equals(st) || PassStatus.DENIED.name().equals(st) || PassStatus.EXPIRED.name().equals(st)) {
            return "PASS_" + st;
        }
        return null;
    }

    private static Instant parseInstantOrNow(String raw) {
        if (raw == null || raw.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException _) {
            return Instant.now();
        }
    }

    public record PassCreationOutcome(Map<String, Object> payload, boolean replayed) {
    }
}
