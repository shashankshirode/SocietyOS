package com.societyos.hardware.application;

import com.societyos.hardware.domain.HardwareEnums.BarrierCommand;
import com.societyos.hardware.domain.HardwareEnums.DeviceType;
import com.societyos.hardware.domain.HardwareEnums.EventDirection;
import com.societyos.hardware.domain.HardwareEnums.UtilityType;
import com.societyos.hardware.infrastructure.HardwareDeviceRepository;
import com.societyos.hardware.infrastructure.HardwareTelemetryRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.api.SocietyOsException;
import com.societyos.shared.domain.ErrorCode;
import com.societyos.shared.infrastructure.TenantScopeSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Protocol-agnostic physical hardware adapter engine handling outbound command dispatch (with SSRF defense)
 * and inbound authenticated webhook normalization/ingestion across any vendor/make/model.
 *
 * <p>Failed webhooks persist dead-letter logs and increment device circuit-breaker failure counts via
 * {@link HardwareDeadLetterRecorder#recordDeadLetterEvent} ({@code REQUIRES_NEW}) before failing the HTTP request.
 */
@Service
public class HardwareAdapterEngine {

    private static final Logger LOG = LoggerFactory.getLogger(HardwareAdapterEngine.class);
    private static final HexFormat HEX_FORMAT = HexFormat.of();
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String KEY_COMMAND = "command";
    private static final String KEY_ERROR = "error";
    private static final String COL_DEVICE_TYPE = "device_type";
    private static final String COL_GATE_NAME = "gate_name";
    private static final String DEAD_LETTER_STATUS = "DEAD_LETTER";
    private static final Set<String> ALLOWED_HTTP_METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> BLOCKED_METADATA_HOSTS = Set.of(
        "169.254.169.254",
        "metadata.google.internal",
        "100.100.100.200",
        "localhost",
        "127.0.0.1",
        "::1",
        "0.0.0.0"
    );
    private static final Set<BarrierCommand> BARRIER_COMMANDS = EnumSet.allOf(BarrierCommand.class);

    private final HardwareDeviceRepository deviceRepository;
    private final HardwareTelemetryRepository telemetryRepository;
    private final HardwareDeadLetterRecorder deadLetterRecorder;
    private final TenantScopeSupport tenantScope;
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();

    public HardwareAdapterEngine(
            HardwareDeviceRepository deviceRepository,
            HardwareTelemetryRepository telemetryRepository,
            HardwareDeadLetterRecorder deadLetterRecorder,
            TenantScopeSupport tenantScope) {
        this.deviceRepository = deviceRepository;
        this.telemetryRepository = telemetryRepository;
        this.deadLetterRecorder = deadLetterRecorder;
        this.tenantScope = tenantScope;
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> dispatchCommand(
            UUID societyId,
            UUID deviceId,
            String command,
            String reason,
            String triggeredBy,
            Map<String, Object> extraParams) {
        Map<String, Object> device = deviceRepository.findDeviceOrThrow(deviceId, societyId);
        if (!DbSupport.boolVal(device.get("enabled"), true)) {
            throw SocietyOsException.of(ErrorCode.DEVICE_DISABLED, "Hardware device is disabled by administrator");
        }

        String normalizedCommand = command.toUpperCase();
        String endpoint = DbSupport.str(device.get("endpoint_url"));
        String protocol = DbSupport.str(device.get("protocol"));
        Map<String, Object> cmdTemplates = deviceRepository.parseJsonMap(device.get("command_templates_json"));
        Object tplObj = cmdTemplates.get(normalizedCommand);

        long started = System.currentTimeMillis();
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("protocol", protocol);
        responsePayload.put("vendor", device.get("vendor_name"));
        responsePayload.put("model", device.get("model_name"));
        responsePayload.put(KEY_COMMAND, normalizedCommand);

        String status = executeOutboundEndpoint(endpoint, normalizedCommand, extraParams, tplObj, responsePayload);
        int latencyMs = (int) Math.max(1, System.currentTimeMillis() - started);

        DeviceType deviceType = DbSupport.enumOrDefault(device.get(COL_DEVICE_TYPE), DeviceType.class, DeviceType.GENERIC);
        BarrierCommand parsedBarrierCmd = DbSupport.enumOrDefault(normalizedCommand, BarrierCommand.class, null);
        if (deviceType == DeviceType.BOOM_BARRIER && parsedBarrierCmd != null && BARRIER_COMMANDS.contains(parsedBarrierCmd)) {
            telemetryRepository.insertBoomBarrierCommand(
                societyId,
                deviceId,
                DbSupport.strOrDefault(device.get(COL_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME),
                normalizedCommand,
                reason,
                triggeredBy,
                status,
                latencyMs,
                responsePayload
            );
        }

        telemetryRepository.logHardwareEvent(
            societyId,
            deviceId,
            DbSupport.str(device.get(COL_DEVICE_TYPE)),
            "COMMAND_" + normalizedCommand,
            EventDirection.OUTBOUND.name(),
            ApiConstants.STATUS_EXECUTED.equals(status) ? ApiConstants.STATUS_PROCESSED : ApiConstants.STATUS_FAILED,
            extraParams != null ? extraParams : Map.of(KEY_COMMAND, command),
            responsePayload,
            ApiConstants.STATUS_FAILED.equals(status) ? DbSupport.str(responsePayload.get(KEY_ERROR)) : null
        );
        deviceRepository.touchDeviceHeartbeat(deviceId);
        return Map.of(
            "deviceId", deviceId.toString(),
            KEY_COMMAND, command,
            ApiConstants.KEY_STATUS, status,
            "latencyMs", latencyMs,
            "details", responsePayload
        );
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED, noRollbackFor = SocietyOsException.class)
    public Map<String, Object> ingestWebhook(
            String deviceCode,
            String signatureHeader,
            String apiKeyHeader,
            Map<String, Object> rawPayload) {
        Map<String, Object> dev = deviceRepository.findDeviceByCode(deviceCode)
            .orElseThrow(() -> SocietyOsException.of(ErrorCode.DEVICE_NOT_FOUND, "Unknown device code: " + deviceCode));
        UUID societyId = (UUID) dev.get(ApiConstants.COL_SOCIETY_ID);
        UUID deviceId = (UUID) dev.get(ApiConstants.KEY_ID);
        String rawDeviceType = DbSupport.str(dev.get(COL_DEVICE_TYPE));
        DeviceType deviceType = DbSupport.enumOrDefault(rawDeviceType, DeviceType.class, DeviceType.GENERIC);
        String secret = DbSupport.str(dev.get("secret_hmac_key"));

        if (secret != null && !secret.isBlank() && !isWebhookAuthorized(rawPayload, secret, signatureHeader, apiKeyHeader)) {
            telemetryRepository.logHardwareEvent(
                societyId, deviceId, rawDeviceType, "WEBHOOK_AUTH_FAILED",
                EventDirection.INBOUND.name(), DEAD_LETTER_STATUS, rawPayload, Map.of(),
                "Invalid or missing webhook credentials"
            );
            throw SocietyOsException.of(ErrorCode.INVALID_HARDWARE_SIGNATURE, "Webhook authentication failed");
        }

        Map<String, Object> mapping = deviceRepository.parseJsonMap(dev.get("payload_mapping_json"));
        Map<String, Object> normalized = normalizeByMapping(rawPayload, mapping);
        normalized.put("deviceCode", deviceCode);
        normalized.put("deviceType", rawDeviceType);
        normalized.put("vendor", dev.get("vendor_name"));

        try {
            switch (deviceType) {
                case ANPR_CAMERA -> handleAnprEvent(societyId, deviceId, dev, normalized, rawPayload);
                case RFID_READER -> handleRfidEvent(societyId, normalized);
                case BIOMETRIC_DEVICE -> handleBiometricPunchEvent(societyId, deviceId, dev, normalized);
                case SMART_ELECTRICITY_METER, SMART_WATER_METER, SMART_GAS_METER ->
                    handleSmartMeterEvent(societyId, deviceId, deviceType, normalized, rawPayload);
                case EV_CHARGER -> handleEvChargerEvent(societyId, deviceId, dev, normalized, rawPayload);
                default -> LOG.debug("Ingesting generic hardware telemetry for type {}", rawDeviceType);
            }
            telemetryRepository.logHardwareEvent(
                societyId, deviceId, rawDeviceType, "WEBHOOK_INGESTED",
                EventDirection.INBOUND.name(), ApiConstants.STATUS_PROCESSED, rawPayload, normalized, null
            );
            deviceRepository.markDeviceHealthy(deviceId);
            return Map.of("accepted", true, "deviceCode", deviceCode, "deviceType", rawDeviceType, "normalized", normalized);
        } catch (RuntimeException ex) {
            deadLetterRecorder.recordDeadLetterEvent(
                societyId, deviceId, rawDeviceType, "WEBHOOK_PROCESSING_FAILED",
                EventDirection.INBOUND.name(), rawPayload, normalized, ex.getMessage(), true
            );
            throw ex;
        }
    }

    public Map<String, Object> normalizeByMapping(Map<String, Object> rawPayload, Map<String, Object> mapping) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (mapping != null) {
            mapping.forEach((logicalKey, pathObj) -> {
                if (pathObj != null) {
                    Object extracted = extractPath(rawPayload, pathObj.toString());
                    if (extracted != null) {
                        out.put(logicalKey, extracted);
                    }
                }
            });
        }
        return out;
    }

    public static String maskSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            return "none";
        }
        if (secret.length() <= 4) {
            return "***" + secret;
        }
        return "key_***" + secret.substring(secret.length() - 4);
    }

    private String executeOutboundEndpoint(
            String endpoint,
            String command,
            Map<String, Object> extraParams,
            Object tplObj,
            Map<String, Object> responsePayload) {
        if (endpoint == null || (!endpoint.startsWith("http://") && !endpoint.startsWith("https://")) || endpoint.contains(".local")) {
            responsePayload.put("gatewayMode", "ADAPTER_BRIDGE_READY");
            responsePayload.put("targetEndpoint", endpoint);
            responsePayload.put("acknowledged", true);
            return ApiConstants.STATUS_EXECUTED;
        }
        try {
            String path = "";
            String method = "POST";
            Map<String, Object> bodyMap = new LinkedHashMap<>();
            bodyMap.put(KEY_COMMAND, command);
            if (extraParams != null) {
                bodyMap.putAll(extraParams);
            }
            if (tplObj instanceof Map<?, ?> tplMap) {
                Object pathVal = tplMap.get("path");
                if (pathVal != null) {
                    path = pathVal.toString();
                }
                Object methodVal = tplMap.get("method");
                if (methodVal != null) {
                    method = methodVal.toString().toUpperCase();
                }
                if (tplMap.get("body") instanceof Map<?, ?> bodyTpl) {
                    bodyTpl.forEach((k, v) -> bodyMap.put(String.valueOf(k), v));
                }
            }
            if (!ALLOWED_HTTP_METHODS.contains(method)) {
                throw new IllegalArgumentException("Unsupported outbound HTTP method: " + method);
            }
            URI targetUri = validateOutboundUri(endpoint.replaceAll("/+$", "") + path);
            String jsonBody = deviceRepository.writeJson(bodyMap);
            var reqBuilder = HttpRequest.newBuilder()
                .uri(targetUri)
                .timeout(Duration.ofSeconds(4))
                .header("Content-Type", "application/json");
            if ("GET".equals(method)) {
                reqBuilder.GET();
            } else {
                reqBuilder.method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
            }
            HttpResponse<String> httpRes = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
            responsePayload.put("httpStatus", httpRes.statusCode());
            responsePayload.put("gatewayResponse", httpRes.body());
            return httpRes.statusCode() < 400 ? ApiConstants.STATUS_EXECUTED : ApiConstants.STATUS_FAILED;
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
            responsePayload.put(KEY_ERROR, "Outbound command interrupted");
            return ApiConstants.STATUS_FAILED;
        } catch (IOException | IllegalArgumentException ex) {
            LOG.warn("Hardware command dispatch to {} failed: {}", endpoint, ex.getMessage());
            responsePayload.put(KEY_ERROR, ex.getMessage());
            return ApiConstants.STATUS_FAILED;
        }
    }

    private URI validateOutboundUri(String rawUrl) {
        URI uri = URI.create(rawUrl);
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IllegalArgumentException("Unsupported device endpoint scheme: " + scheme);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Missing host in device endpoint URI");
        }
        String normalizedHost = host.toLowerCase();
        if (BLOCKED_METADATA_HOSTS.contains(normalizedHost)
                || normalizedHost.startsWith("169.254.")
                || normalizedHost.startsWith("127.")) {
            throw new IllegalArgumentException("Blocked loopback or link-local metadata endpoint host");
        }
        try {
            InetAddress addr = InetAddress.getByName(host);
            if (addr.isLoopbackAddress() || addr.isLinkLocalAddress() || addr.isAnyLocalAddress() || addr.isMulticastAddress()) {
                throw new IllegalArgumentException("Blocked unsafe network address for device endpoint");
            }
        } catch (UnknownHostException _) {
            // Device hostnames on segmented hardware VLANs may only resolve inside the gateway subnet
        }
        return uri;
    }

    private boolean isWebhookAuthorized(
            Map<String, Object> rawPayload, String secret, String signatureHeader, String apiKeyHeader) {
        if (signatureHeader != null && !signatureHeader.isBlank() && verifyHmac(rawPayload, secret, signatureHeader)) {
            return true;
        }
        return apiKeyHeader != null && MessageDigest.isEqual(
            secret.getBytes(StandardCharsets.UTF_8),
            apiKeyHeader.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    private void handleAnprEvent(
            UUID societyId,
            UUID deviceId,
            Map<String, Object> dev,
            Map<String, Object> normalized,
            Map<String, Object> raw) {
        String plate = DbSupport.strOrDefault(
            normalized.get("plateField"),
            DbSupport.strOrDefault(raw.get("plateNumber"), ApiConstants.UNKNOWN_UNIT_LABEL)
        ).toUpperCase();
        BigDecimal confidence = DbSupport.dec(normalized.getOrDefault("confidenceField", raw.getOrDefault("confidence", 95)));
        Optional<Map<String, Object>> vehicleMatch = telemetryRepository.findMatchingVehicleForAnpr(societyId, plate);
        UUID matchedVehicleId = vehicleMatch.map(m -> (UUID) m.get(ApiConstants.KEY_ID)).orElse(null);
        String matchedUnit = vehicleMatch.map(m -> DbSupport.str(m.get("unit_number"))).orElse(null);
        boolean openBarrier = matchedVehicleId != null && confidence.compareTo(BigDecimal.valueOf(85)) >= 0;

        telemetryRepository.insertAnprDetection(
            societyId,
            deviceId,
            DbSupport.strOrDefault(dev.get(ApiConstants.KEY_NAME), "ANPR Camera"),
            DbSupport.strOrDefault(dev.get(COL_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME),
            plate,
            confidence,
            matchedVehicleId,
            matchedUnit,
            openBarrier,
            raw
        );
        normalized.put("matchedUnitLabel", matchedUnit);
        normalized.put("barrierTriggered", openBarrier);
    }

    private void handleRfidEvent(UUID societyId, Map<String, Object> normalized) {
        String tagUid = DbSupport.strOrDefault(normalized.get("tagUidField"), "");
        Optional<Map<String, Object>> tag = telemetryRepository.findRfidTagByUid(societyId, tagUid);
        normalized.put("tagRecognized", tag.isPresent());
        tag.ifPresent(found -> {
            normalized.put(ApiConstants.KEY_UNIT_LABEL, found.get(ApiConstants.COL_UNIT_LABEL));
            normalized.put("vehicleNumber", found.get("vehicle_number"));
        });
    }

    private void handleBiometricPunchEvent(
            UUID societyId,
            UUID deviceId,
            Map<String, Object> dev,
            Map<String, Object> normalized) {
        String empCode = DbSupport.strOrDefault(normalized.get("employeeCodeField"), "");
        String punchType = normalizePunchType(DbSupport.strOrDefault(normalized.get("punchTypeField"), "CHECK_IN"));
        Optional<Map<String, Object>> staffOpt = telemetryRepository.findStaffByEmployeeCode(societyId, empCode);
        if (staffOpt.isEmpty()) {
            return;
        }
        Map<String, Object> staff = staffOpt.get();
        UUID staffId = (UUID) staff.get(ApiConstants.KEY_ID);
        String staffName = DbSupport.str(staff.get("full_name"));
        Instant now = Instant.now();
        String hash = DbSupport.sha256Hex(societyId + "|" + staffId + "|" + punchType + "|" + (now.getEpochSecond() / 60));
        telemetryRepository.insertBiometricAttendancePunch(
            societyId,
            staffId,
            staffName,
            deviceId,
            now,
            punchType,
            hash,
            DbSupport.strOrDefault(dev.get(COL_GATE_NAME), ApiConstants.DEFAULT_GATE_NAME)
        );
    }

    private void handleSmartMeterEvent(
            UUID societyId,
            UUID deviceId,
            DeviceType deviceType,
            Map<String, Object> normalized,
            Map<String, Object> raw) {
        String unitLabel = DbSupport.strOrDefault(normalized.get("unitLabelField"), ApiConstants.DEFAULT_UNIT_LABEL);
        UUID unitId = tenantScope.resolveUnitIdNullable(societyId, unitLabel);
        String serial = DbSupport.strOrDefault(normalized.get("meterSerialField"), "MTR-" + unitLabel);
        BigDecimal val = DbSupport.dec(normalized.getOrDefault("readingField", 0));
        UtilityType utility = switch (deviceType) {
            case SMART_WATER_METER -> UtilityType.WATER;
            case SMART_GAS_METER -> UtilityType.GAS;
            default -> UtilityType.ELECTRICITY;
        };
        telemetryRepository.insertSmartMeterReading(
            societyId,
            deviceId,
            unitId,
            unitLabel,
            utility,
            serial,
            val,
            utility == UtilityType.WATER ? "kL" : "kWh",
            "DEVICE_PUSH",
            raw
        );
    }

    private void handleEvChargerEvent(
            UUID societyId,
            UUID deviceId,
            Map<String, Object> dev,
            Map<String, Object> normalized,
            Map<String, Object> raw) {
        String txId = DbSupport.strOrDefault(normalized.get("transactionField"), "EV-" + System.currentTimeMillis());
        BigDecimal energy = DbSupport.dec(normalized.getOrDefault("energyField", 0));
        String unitLabel = DbSupport.strOrDefault(raw.get(ApiConstants.KEY_UNIT_LABEL), ApiConstants.DEFAULT_UNIT_LABEL);
        telemetryRepository.insertEvChargingSession(
            UUID.randomUUID(),
            societyId,
            deviceId,
            DbSupport.strOrDefault(dev.get(ApiConstants.KEY_NAME), "EV Charger"),
            tenantScope.resolveUnitIdNullable(societyId, unitLabel),
            unitLabel,
            null,
            DbSupport.strOrDefault(normalized.get("connectorField"), "1"),
            txId,
            DbSupport.strOrDefault(normalized.get("statusField"), "CHARGING").toUpperCase(),
            energy,
            energy.multiply(BigDecimal.valueOf(12.50)),
            raw
        );
    }

    private Object extractPath(Map<String, Object> root, String dotPath) {
        Object current = root;
        for (String seg : dotPath.split("\\.")) {
            if (current instanceof Map<?, ?> m) {
                current = m.get(seg);
            } else {
                return null;
            }
        }
        return current;
    }

    private String normalizePunchType(String raw) {
        return raw.toUpperCase().contains("OUT") ? "CHECK_OUT" : "CHECK_IN";
    }

    private boolean verifyHmac(Map<String, Object> payload, String secret, String signatureHeader) {
        try {
            String json = deviceRepository.writeJson(payload);
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            String computedHex = HEX_FORMAT.formatHex(mac.doFinal(json.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                computedHex.getBytes(StandardCharsets.UTF_8),
                signatureHeader.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
            );
        } catch (IOException | GeneralSecurityException ex) {
            LOG.warn("HMAC webhook signature verification error", ex);
            return false;
        }
    }
}
