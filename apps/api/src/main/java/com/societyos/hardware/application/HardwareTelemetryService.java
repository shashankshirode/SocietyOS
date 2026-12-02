package com.societyos.hardware.application;

import com.societyos.hardware.domain.HardwareEnums.DeviceType;
import com.societyos.hardware.infrastructure.HardwareDeviceRepository;
import com.societyos.hardware.infrastructure.HardwareTelemetryRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Gatherers;

/**
 * Application service for RFID tags, ANPR detections, Boom Barriers, CCTV playback tokens,
 * Smart Utility Meters (with Java 25 {@link Gatherers#windowFixed} batching), and EV Charging sessions.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class HardwareTelemetryService {

    private static final String PARAM_DEVICE_ID = "deviceId";
    private static final int METER_BATCH_SIZE = 50;
    private static final String[] SMART_METER_READ_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_TREASURER,
        ApiConstants.ROLE_AUDITOR,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String[] SMART_METER_IMPORT_ROLES = {
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_TREASURER,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final String[] CCTV_ISSUE_ROLES = {
        ApiConstants.ROLE_SECURITY_SUPERVISOR,
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_SUPER_ADMIN
    };
    private static final Set<String> HARDWARE_OPS_ROLES = Set.of(
        ApiConstants.ROLE_SUPER_ADMIN,
        ApiConstants.ROLE_SOCIETY_ADMIN,
        ApiConstants.ROLE_SECRETARY,
        ApiConstants.ROLE_CHAIRPERSON,
        ApiConstants.ROLE_TREASURER,
        ApiConstants.ROLE_FACILITY_MANAGER,
        ApiConstants.ROLE_SECURITY_SUPERVISOR,
        ApiConstants.ROLE_SECURITY_GUARD,
        ApiConstants.ROLE_AUDITOR
    );

    private final HardwareTelemetryRepository telemetryRepository;
    private final HardwareDeviceRepository deviceRepository;
    private final TenantScopeSupport tenantScope;

    public HardwareTelemetryService(
            HardwareTelemetryRepository telemetryRepository,
            HardwareDeviceRepository deviceRepository,
            TenantScopeSupport tenantScope) {
        this.telemetryRepository = telemetryRepository;
        this.deviceRepository = deviceRepository;
        this.tenantScope = tenantScope;
    }

    public List<Map<String, Object>> listRfidTags() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        if (hasHardwareOpsAccess(actor)) {
            return telemetryRepository.findRfidTagsAll(sid);
        }
        if (actor.unitLabel() != null && !actor.unitLabel().isBlank()) {
            return telemetryRepository.findRfidTagsByUnit(sid, actor.unitLabel());
        }
        return List.of();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createRfidTag(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        String resolvedUnit = resolveUnitLabelForActor(actor, DbSupport.str(safeBody.get(ApiConstants.KEY_UNIT_LABEL)));
        String tagUid = DbSupport.strOrDefault(
            safeBody.get("tagUid"),
            DbSupport.strOrDefault(safeBody.get("tagCode"), CodeGenerator.nextReference(CodeGenerator.CodePrefix.EPC))
        );
        return telemetryRepository.insertRfidTag(
            UUID.randomUUID(),
            sid,
            tagUid,
            DbSupport.strOrDefault(safeBody.get("tagType"), "VEHICLE_UHF"),
            DbSupport.strOrDefault(safeBody.get("assignedLabel"), "Resident Vehicle"),
            resolvedUnit,
            DbSupport.str(safeBody.get("vehicleNumber"))
        );
    }

    public List<Map<String, Object>> listAnprDetections() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return telemetryRepository.findAnprDetections(TenantContext.requireSocietyId(), 100);
    }

    public Map<String, Object> listBoomBarriers() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        List<Map<String, Object>> barriers = deviceRepository.findDevicesByType(sid, DeviceType.BOOM_BARRIER).stream()
            .map(deviceRepository::mapDevice)
            .toList();
        List<Map<String, Object>> cmds = telemetryRepository.findRecentBarrierCommands(sid, 30);
        return Map.of("barriers", barriers, "recentCommands", cmds);
    }

    public List<Map<String, Object>> listCctvAccess() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return telemetryRepository.findCctvAccessLogs(TenantContext.requireSocietyId());
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> requestCctvAccess(Map<String, Object> body) {
        TenantContext.requireAnyRole(CCTV_ISSUE_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        return telemetryRepository.insertCctvAccessLog(
            id,
            sid,
            DbSupport.tryParseUuid(DbSupport.str(safeBody.get(PARAM_DEVICE_ID))),
            DbSupport.strOrDefault(safeBody.get("cameraName"), "Main Gate Camera"),
            actor.fullName(),
            DbSupport.strOrDefault(safeBody.get("purpose"), "Security Incident Review"),
            "rtsp_tok_***" + id.toString().substring(0, 6),
            actor.fullName()
        );
    }

    public List<Map<String, Object>> listSmartMeters() {
        TenantContext.requireAnyRole(SMART_METER_READ_ROLES);
        return telemetryRepository.findSmartMeters(TenantContext.requireSocietyId(), 100);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> importMeterReadings(Map<String, Object> body) {
        TenantContext.requireAnyRole(SMART_METER_IMPORT_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        List<Map<String, Object>> readings = DbSupport.toMapList(safeBody.get("readings"));
        int batchCount = 0;
        for (List<Map<String, Object>> chunk : readings.stream().gather(Gatherers.windowFixed(METER_BATCH_SIZE)).toList()) {
            batchCount++;
            for (Map<String, Object> reading : chunk) {
                String unitLabel = DbSupport.strOrDefault(reading.get(ApiConstants.KEY_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL);
                telemetryRepository.insertSmartMeterImportReading(
                    sid,
                    tenantScope.resolveUnitIdNullable(sid, unitLabel),
                    unitLabel,
                    DbSupport.strOrDefault(reading.get("utilityType"), "ELECTRICITY"),
                    DbSupport.strOrDefault(reading.get("meterSerial"), "MTR-" + unitLabel),
                    DbSupport.dec(reading.get("readingValue")),
                    DbSupport.strOrDefault(reading.get("unitOfMeasure"), "kWh")
                );
            }
        }
        return Map.of("importedCount", readings.size(), "batchCount", batchCount);
    }

    public List<Map<String, Object>> listEvSessions() {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        if (hasHardwareOpsAccess(actor)) {
            return telemetryRepository.findEvSessionsAll(sid, 100);
        }
        return telemetryRepository.findEvSessionsByUser(sid, actor.userId(), 100);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> startEvSession(Map<String, Object> body) {
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        String uLabel = resolveUnitLabelForActor(actor, DbSupport.str(safeBody.get(ApiConstants.KEY_UNIT_LABEL)));
        return telemetryRepository.insertEvChargingSession(
            UUID.randomUUID(),
            sid,
            DbSupport.tryParseUuid(DbSupport.str(safeBody.get(PARAM_DEVICE_ID))),
            DbSupport.strOrDefault(safeBody.get("chargerName"), "Basement EV Charger Bay 1"),
            tenantScope.resolveUnitIdNullable(sid, uLabel),
            uLabel,
            actor.userId(),
            DbSupport.strOrDefault(safeBody.get("connectorId"), "1"),
            CodeGenerator.nextReference(CodeGenerator.CodePrefix.OCPP),
            "CHARGING",
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            null
        );
    }

    private boolean hasHardwareOpsAccess(ActorPrincipal actor) {
        return HARDWARE_OPS_ROLES.contains(actor.activeRole());
    }

    private String resolveUnitLabelForActor(ActorPrincipal actor, String requestedUnit) {
        if (hasHardwareOpsAccess(actor)) {
            return requestedUnit != null && !requestedUnit.isBlank()
                ? requestedUnit
                : DbSupport.strOrDefault(actor.unitLabel(), ApiConstants.DEFAULT_UNIT_LABEL);
        }
        String assignedUnit = actor.unitLabel();
        if (assignedUnit == null || assignedUnit.isBlank()) {
            throw SocietyOsException.of(ErrorCode.UNIT_NUMBER_REQUIRED, "Resident account must have an assigned unit");
        }
        if (requestedUnit != null && !requestedUnit.isBlank() && !assignedUnit.equalsIgnoreCase(requestedUnit.trim())) {
            throw SocietyOsException.of(ErrorCode.FORBIDDEN_UNIT_ACCESS, "Cannot submit hardware request for another unit");
        }
        return assignedUnit;
    }
}
