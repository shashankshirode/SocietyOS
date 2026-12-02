package com.societyos.hardware.application;

import com.societyos.hardware.domain.HardwareEnums.ConnectionStatus;
import com.societyos.hardware.domain.HardwareEnums.DeviceType;
import com.societyos.hardware.domain.HardwareEnums.HardwareAuthType;
import com.societyos.hardware.domain.HardwareEnums.HardwareProtocol;
import com.societyos.hardware.infrastructure.HardwareDeviceRepository;
import com.societyos.hardware.infrastructure.HardwareTelemetryRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.CodeGenerator;
import com.societyos.shared.domain.FeatureCatalog;
import com.societyos.shared.featureflags.FeatureFlagService;
import com.societyos.shared.security.ActorPrincipal;
import com.societyos.shared.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for physical hardware vendor templates, device registry,
 * outbound command execution, inbound webhook dispatch, DLQ replay, and sync jobs.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class HardwareManagementService {

    private static final String PARAM_DEVICE_ID = "deviceId";
    private static final String KEY_PROTOCOL = "protocol";

    private final HardwareDeviceRepository deviceRepository;
    private final HardwareTelemetryRepository telemetryRepository;
    private final HardwareAdapterEngine adapterEngine;
    private final AuditService auditService;
    private final FeatureFlagService featureFlagService;

    public HardwareManagementService(
            HardwareDeviceRepository deviceRepository,
            HardwareTelemetryRepository telemetryRepository,
            HardwareAdapterEngine adapterEngine,
            AuditService auditService,
            FeatureFlagService featureFlagService) {
        this.deviceRepository = deviceRepository;
        this.telemetryRepository = telemetryRepository;
        this.adapterEngine = adapterEngine;
        this.auditService = auditService;
        this.featureFlagService = featureFlagService;
    }

    public List<Map<String, Object>> listVendorTemplates(String deviceType) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return deviceRepository.findVendorTemplates(deviceType).stream()
            .map(deviceRepository::mapVendorTemplate)
            .toList();
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> createVendorTemplate(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        String code = DbSupport.strOrDefault(safeBody.get("templateCode"), CodeGenerator.nextReference(CodeGenerator.CodePrefix.CUSTOM));
        Map<String, Object> created = deviceRepository.insertVendorTemplate(
            UUID.randomUUID(),
            code,
            DbSupport.strOrDefault(safeBody.get("vendorName"), "Custom Manufacturer"),
            DbSupport.strOrDefault(safeBody.get("modelFamily"), "Custom Model"),
            DbSupport.strOrDefault(safeBody.get("deviceType"), DeviceType.BOOM_BARRIER.name()),
            DbSupport.strOrDefault(safeBody.get(KEY_PROTOCOL), HardwareProtocol.REST_WEBHOOK.name()),
            DbSupport.intVal(safeBody.get("defaultPort"), 443),
            DbSupport.strOrDefault(safeBody.get("authType"), HardwareAuthType.API_KEY.name()),
            safeBody.getOrDefault("defaultConfig", Map.of()),
            safeBody.getOrDefault("payloadMapping", Map.of()),
            safeBody.getOrDefault("commandTemplates", Map.of()),
            safeBody.getOrDefault("sampleWebhookPayload", Map.of()),
            DbSupport.str(safeBody.get("documentationNotes"))
        );
        return deviceRepository.mapVendorTemplate(created);
    }

    public Map<String, Object> getDashboard() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.HARDWARE_ADAPTERS.flagKey());
        List<Map<String, Object>> devices = listDevicesMapped(sid);
        long connected = devices.stream().filter(d -> ConnectionStatus.CONNECTED.name().equals(d.get("connectionStatus"))).count();
        long offline = devices.size() - connected;
        int dlq = telemetryRepository.countDeadLetters(sid);
        int templatesCount = deviceRepository.countVendorTemplates();
        return Map.of(
            "totalDevices", devices.size(),
            "connectedDevices", connected,
            "offlineDevices", offline,
            "deadLetterCount", dlq,
            "supportedVendorTemplates", templatesCount,
            "devices", devices
        );
    }

    public List<Map<String, Object>> listDevices() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.HARDWARE_ADAPTERS.flagKey());
        return listDevicesMapped(sid);
    }

    public Map<String, Object> getDevice(String deviceId) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.HARDWARE_ADAPTERS.flagKey());
        return deviceRepository.mapDevice(deviceRepository.findDeviceOrThrow(DbSupport.requireUuid(deviceId, PARAM_DEVICE_ID), sid));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> registerDevice(Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        featureFlagService.requireEnabled(sid, FeatureCatalog.HARDWARE_ADAPTERS.flagKey());
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        UUID id = UUID.randomUUID();
        String rawSecret = DbSupport.str(safeBody.get("credentialSecret"));
        String code = DbSupport.strOrDefault(safeBody.get("deviceCode"), CodeGenerator.nextReference(CodeGenerator.CodePrefix.DEV));
        String vendorName = DbSupport.strOrDefault(safeBody.get("vendorName"), "Generic Vendor");
        String modelName = DbSupport.strOrDefault(safeBody.get("modelName"), "Universal Controller");
        String protocol = DbSupport.strOrDefault(safeBody.get(KEY_PROTOCOL), HardwareProtocol.REST_WEBHOOK.name());

        Map<String, Object> created = deviceRepository.insertDevice(
            id,
            sid,
            code,
            DbSupport.strOrDefault(safeBody.get(ApiConstants.KEY_NAME), "Physical Device"),
            DbSupport.strOrDefault(safeBody.get("deviceType"), DeviceType.BOOM_BARRIER.name()),
            vendorName,
            modelName,
            DbSupport.str(safeBody.get("firmwareVersion")),
            DbSupport.str(safeBody.get("serialNumber")),
            protocol,
            DbSupport.str(safeBody.get("endpointUrl")),
            DbSupport.strOrDefault(safeBody.get("authType"), HardwareAuthType.API_KEY.name()),
            HardwareAdapterEngine.maskSecret(rawSecret),
            rawSecret,
            DbSupport.str(safeBody.get("templateCode")),
            DbSupport.strOrDefault(safeBody.get("location"), ApiConstants.DEFAULT_GATE_NAME),
            DbSupport.str(safeBody.get("wing")),
            DbSupport.str(safeBody.get("gateName")),
            safeBody.getOrDefault("config", Map.of()),
            safeBody.getOrDefault("payloadMapping", Map.of()),
            safeBody.getOrDefault("commandTemplates", Map.of()),
            DbSupport.intVal(safeBody.get("pollIntervalSeconds"), 30),
            actor.fullName()
        );

        auditService.record(
            sid,
            AuditAction.HARDWARE_DEVICE_CONFIGURED,
            AuditResourceType.HARDWARE_DEVICE,
            id.toString(),
            "Configured " + vendorName + " " + modelName,
            Map.of(KEY_PROTOCOL, protocol)
        );
        return deviceRepository.mapDevice(created);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> updateDevice(String deviceId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(deviceId, PARAM_DEVICE_ID);
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        String rawSecret = DbSupport.str(safeBody.get("credentialSecret"));
        String masked = rawSecret != null ? HardwareAdapterEngine.maskSecret(rawSecret) : null;
        return deviceRepository.mapDevice(deviceRepository.updateDeviceConfig(id, sid, safeBody, rawSecret, masked));
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> executeCommand(String deviceId, Map<String, Object> body) {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        ActorPrincipal actor = TenantContext.requireActor();
        UUID sid = TenantContext.requireSocietyId();
        UUID id = DbSupport.requireUuid(deviceId, PARAM_DEVICE_ID);
        Map<String, Object> safeBody = DbSupport.safeBody(body);
        String cmd = DbSupport.strOrDefault(safeBody.get("command"), "STATUS");
        String reason = DbSupport.strOrDefault(safeBody.get(ApiConstants.KEY_REASON), "Manual diagnostics");
        return adapterEngine.dispatchCommand(sid, id, cmd, reason, actor.fullName(), body);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> receiveWebhook(
            String deviceCode,
            String signature,
            String apiKey,
            Map<String, Object> payload) {
        return adapterEngine.ingestWebhook(deviceCode, signature, apiKey, payload);
    }

    public List<Map<String, Object>> listHardwareEvents(boolean dlqOnly, boolean errorsOnly) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        return telemetryRepository.findHardwareEvents(TenantContext.requireSocietyId(), dlqOnly, errorsOnly, 100);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> replayDeadLetter(String eventId) {
        TenantContext.requireAnyRole(ApiConstants.FACILITY_OPS_ROLES);
        UUID sid = TenantContext.requireSocietyId();
        telemetryRepository.markEventReplayed(DbSupport.requireUuid(eventId, "eventId"), sid);
        return Map.of("replayed", true, ApiConstants.KEY_ID, eventId);
    }

    public List<Map<String, Object>> listSyncJobs() {
        TenantContext.requireAnyRole(ApiConstants.GATE_STAFF_ROLES);
        return telemetryRepository.findSyncJobs(TenantContext.requireSocietyId(), 50);
    }

    private List<Map<String, Object>> listDevicesMapped(UUID societyId) {
        return deviceRepository.findDevices(societyId).stream()
            .map(deviceRepository::mapDevice)
            .toList();
    }
}
