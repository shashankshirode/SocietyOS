package com.societyos.hardware.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.societyos.hardware.domain.HardwareEnums.CircuitState;
import com.societyos.hardware.domain.HardwareEnums.ConnectionStatus;
import com.societyos.hardware.domain.HardwareEnums.DeviceType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.domain.ErrorCode;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for hardware vendor templates, physical devices, and circuit-breaker state.
 */
@Repository
public class HardwareDeviceRepository {

    private static final String PARAM_SID = ApiConstants.PARAM_SID;
    private static final String PARAM_ID = ApiConstants.KEY_ID;
    private static final String PARAM_DTYPE = "dtype";
    private static final String PARAM_VNAME = "vname";
    private static final String PARAM_PROTO = "proto";
    private static final String MSG_DEVICE_NOT_FOUND = "Hardware device not found";

    private static final String KEY_DEVICE_TYPE = "deviceType";
    private static final String KEY_VENDOR_NAME = "vendorName";
    private static final String KEY_PROTOCOL = "protocol";
    private static final String KEY_AUTH_TYPE = "authType";
    private static final String KEY_PAYLOAD_MAPPING = "payloadMapping";
    private static final String KEY_COMMAND_TEMPLATES = "commandTemplates";
    private static final String KEY_LOCATION = "location";
    private static final String KEY_GATE_NAME = "gateName";
    private static final String KEY_MODEL_NAME = "modelName";
    private static final String KEY_FIRMWARE_VERSION = "firmwareVersion";
    private static final String KEY_ENDPOINT_URL = "endpointUrl";
    private static final String KEY_CONFIG = "config";
    private static final String KEY_TEMPLATE_CODE = "templateCode";
    private static final String KEY_ENABLED = "enabled";

    private static final String COL_DEVICE_TYPE = "device_type";
    private static final String COL_VENDOR_NAME = "vendor_name";
    private static final String COL_MODEL_NAME = "model_name";
    private static final String COL_GATE_NAME = "gate_name";

    private static final String SQL_FIND_VENDOR_TEMPLATES =
        "SELECT * FROM hardware_vendor_template WHERE (CAST(:dtype AS varchar) IS NULL OR device_type = :dtype) ORDER BY is_built_in DESC, vendor_name";

    private static final String SQL_INSERT_VENDOR_TEMPLATE = """
        INSERT INTO hardware_vendor_template (
            id, template_code, vendor_name, model_family, device_type, protocol, default_port, auth_type,
            default_config_json, payload_mapping_json, command_templates_json, sample_webhook_payload, documentation_notes, is_built_in
        )
        VALUES (:id, :code, :vname, :model, :dtype, :proto, :port, :auth, :cfg, :map, :cmd, :sample, :notes, FALSE)
        """;

    private static final String SQL_FIND_VENDOR_TEMPLATE_BY_ID =
        "SELECT * FROM hardware_vendor_template WHERE id = :id";

    private static final String SQL_COUNT_VENDOR_TEMPLATES =
        "SELECT COUNT(*) FROM hardware_vendor_template";

    private static final String SQL_FIND_DEVICES =
        "SELECT * FROM hardware_device WHERE society_id = :sid ORDER BY created_at DESC";

    private static final String SQL_FIND_DEVICES_BY_TYPE =
        "SELECT * FROM hardware_device WHERE society_id = :sid AND device_type = :dtype";

    private static final String SQL_FIND_DEVICE_BY_ID =
        "SELECT * FROM hardware_device WHERE id = :id AND society_id = :sid";

    private static final String SQL_FIND_DEVICE_BY_CODE =
        "SELECT * FROM hardware_device WHERE device_code = :code";

    private static final String SQL_EXISTS_DEVICE =
        "SELECT 1 FROM hardware_device WHERE id = :id";

    private static final String SQL_INSERT_DEVICE = """
        INSERT INTO hardware_device (
            id, society_id, device_code, name, device_type, vendor_name, model_name, firmware_version, serial_number,
            protocol, endpoint_url, auth_type, credential_ref_masked, secret_hmac_key, template_code, location, wing,
            gate_name, config_json, payload_mapping_json, command_templates_json, poll_interval_seconds, created_by
        )
        VALUES (
            :id, :sid, :dcode, :name, :dtype, :vname, :mname, :fw, :serial,
            :proto, :url, :auth, :masked, :secret, :tcode, :loc, :wing,
            :gate, :cfg, :map, :cmd, :poll, :by
        )
        """;

    private static final String SQL_UPDATE_DEVICE_CONFIG = """
        UPDATE hardware_device SET
            name = COALESCE(:name, name),
            vendor_name = COALESCE(:vname, vendor_name),
            model_name = COALESCE(:mname, model_name),
            firmware_version = COALESCE(:fw, firmware_version),
            protocol = COALESCE(:proto, protocol),
            endpoint_url = COALESCE(:url, endpoint_url),
            auth_type = COALESCE(:auth, auth_type),
            credential_ref_masked = COALESCE(:masked, credential_ref_masked),
            secret_hmac_key = COALESCE(:secret, secret_hmac_key),
            location = COALESCE(:loc, location),
            gate_name = COALESCE(:gate, gate_name),
            config_json = COALESCE(:cfg, config_json),
            payload_mapping_json = COALESCE(:map, payload_mapping_json),
            command_templates_json = COALESCE(:cmd, command_templates_json),
            enabled = COALESCE(:enabled, enabled),
            updated_at = now()
        WHERE id = :id AND society_id = :sid
        """;

    private static final String SQL_TOUCH_HEARTBEAT =
        "UPDATE hardware_device SET last_heartbeat_at = now(), updated_at = now() WHERE id = :id";

    private static final String SQL_MARK_HEALTHY =
        "UPDATE hardware_device SET connection_status = :st, failure_count = 0, circuit_state = :cs, last_heartbeat_at = now() WHERE id = :id";

    private static final String SQL_INCREMENT_FAILURE =
        "UPDATE hardware_device SET failure_count = failure_count + 1, last_error_message = :err WHERE id = :id";

    private final DbSupport db;

    public HardwareDeviceRepository(DbSupport db) {
        this.db = db;
    }

    public Map<String, Object> parseJsonMap(Object dbVal) {
        return db.parseJsonMap(dbVal);
    }

    public String writeJson(Object value) throws JsonProcessingException {
        return db.mapper().writeValueAsString(value);
    }

    public List<Map<String, Object>> findVendorTemplates(String deviceType) {
        return db.queryList(SQL_FIND_VENDOR_TEMPLATES, DbSupport.params().addValue(PARAM_DTYPE, deviceType));
    }

    public Map<String, Object> insertVendorTemplate(
            UUID id, String code, String vendorName, String modelFamily, String deviceType, String protocol,
            int defaultPort, String authType, Object defaultConfig, Object payloadMapping,
            Object commandTemplates, Object sampleWebhookPayload, String documentationNotes) {
        db.update(
            SQL_INSERT_VENDOR_TEMPLATE,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue("code", code)
                .addValue(PARAM_VNAME, vendorName)
                .addValue("model", modelFamily)
                .addValue(PARAM_DTYPE, deviceType)
                .addValue(PARAM_PROTO, protocol)
                .addValue("port", defaultPort)
                .addValue("auth", authType)
                .addValue("cfg", db.toJsonb(defaultConfig))
                .addValue("map", db.toJsonb(payloadMapping))
                .addValue("cmd", db.toJsonb(commandTemplates))
                .addValue("sample", db.toJsonb(sampleWebhookPayload))
                .addValue(ApiConstants.KEY_NOTES, documentationNotes)
        );
        return db.queryOneOrThrow(SQL_FIND_VENDOR_TEMPLATE_BY_ID, Map.of(PARAM_ID, id), ErrorCode.TEMPLATE_NOT_FOUND.name(), "Vendor template not found");
    }

    public int countVendorTemplates() {
        return DbSupport.intVal(db.queryObject(SQL_COUNT_VENDOR_TEMPLATES, Map.of(), Integer.class), 0);
    }

    public List<Map<String, Object>> findDevices(UUID societyId) {
        return db.queryList(SQL_FIND_DEVICES, Map.of(PARAM_SID, societyId));
    }

    public List<Map<String, Object>> findDevicesByType(UUID societyId, DeviceType type) {
        return db.queryList(SQL_FIND_DEVICES_BY_TYPE, Map.of(PARAM_SID, societyId, PARAM_DTYPE, type.name()));
    }

    public Map<String, Object> findDeviceOrThrow(UUID deviceId, UUID societyId) {
        return db.queryOneOrThrow(SQL_FIND_DEVICE_BY_ID, Map.of(PARAM_ID, deviceId, PARAM_SID, societyId), ErrorCode.DEVICE_NOT_FOUND.name(), MSG_DEVICE_NOT_FOUND);
    }

    public Optional<Map<String, Object>> findDeviceByCode(String deviceCode) {
        return db.queryOptional(SQL_FIND_DEVICE_BY_CODE, Map.of("code", deviceCode));
    }

    public boolean existsDeviceById(UUID deviceId) {
        return db.queryOptional(SQL_EXISTS_DEVICE, Map.of(PARAM_ID, deviceId)).isPresent();
    }

    public Map<String, Object> insertDevice(
            UUID id, UUID societyId, String code, String name, String deviceType, String vendorName,
            String modelName, String firmwareVersion, String serialNumber, String protocol, String endpointUrl,
            String authType, String maskedSecret, String rawSecret, String templateCode, String location,
            String wing, String gateName, Object config, Object payloadMapping, Object commandTemplates,
            int pollIntervalSeconds, String createdBy) {
        db.update(
            SQL_INSERT_DEVICE,
            DbSupport.params()
                .addValue(PARAM_ID, id)
                .addValue(PARAM_SID, societyId)
                .addValue("dcode", code)
                .addValue(ApiConstants.KEY_NAME, name)
                .addValue(PARAM_DTYPE, deviceType)
                .addValue(PARAM_VNAME, vendorName)
                .addValue("mname", modelName)
                .addValue("fw", firmwareVersion)
                .addValue("serial", serialNumber)
                .addValue(PARAM_PROTO, protocol)
                .addValue("url", endpointUrl)
                .addValue("auth", authType)
                .addValue("masked", maskedSecret)
                .addValue("secret", rawSecret)
                .addValue("tcode", templateCode)
                .addValue("loc", location)
                .addValue("wing", wing)
                .addValue("gate", gateName)
                .addValue("cfg", db.toJsonb(config))
                .addValue("map", db.toJsonb(payloadMapping))
                .addValue("cmd", db.toJsonb(commandTemplates))
                .addValue("poll", pollIntervalSeconds)
                .addValue("by", createdBy)
        );
        return findDeviceOrThrow(id, societyId);
    }

    public Map<String, Object> updateDeviceConfig(
            UUID deviceId, UUID societyId, Map<String, Object> safeBody, String rawSecret, String maskedSecret) {
        int updated = db.update(
            SQL_UPDATE_DEVICE_CONFIG,
            DbSupport.params()
                .addValue(ApiConstants.KEY_NAME, DbSupport.str(safeBody.get(ApiConstants.KEY_NAME)))
                .addValue(PARAM_VNAME, DbSupport.str(safeBody.get(KEY_VENDOR_NAME)))
                .addValue("mname", DbSupport.str(safeBody.get(KEY_MODEL_NAME)))
                .addValue("fw", DbSupport.str(safeBody.get(KEY_FIRMWARE_VERSION)))
                .addValue(PARAM_PROTO, DbSupport.str(safeBody.get(KEY_PROTOCOL)))
                .addValue("url", DbSupport.str(safeBody.get(KEY_ENDPOINT_URL)))
                .addValue("auth", DbSupport.str(safeBody.get(KEY_AUTH_TYPE)))
                .addValue("masked", maskedSecret)
                .addValue("secret", rawSecret)
                .addValue("loc", DbSupport.str(safeBody.get(KEY_LOCATION)))
                .addValue("gate", DbSupport.str(safeBody.get(KEY_GATE_NAME)))
                .addValue("cfg", safeBody.containsKey(KEY_CONFIG) ? db.toJsonb(safeBody.get(KEY_CONFIG)) : null)
                .addValue("map", safeBody.containsKey(KEY_PAYLOAD_MAPPING) ? db.toJsonb(safeBody.get(KEY_PAYLOAD_MAPPING)) : null)
                .addValue("cmd", safeBody.containsKey(KEY_COMMAND_TEMPLATES) ? db.toJsonb(safeBody.get(KEY_COMMAND_TEMPLATES)) : null)
                .addValue(KEY_ENABLED, safeBody.get(KEY_ENABLED))
                .addValue(PARAM_ID, deviceId)
                .addValue(PARAM_SID, societyId)
        );
        DbSupport.requireUpdated(updated, ErrorCode.DEVICE_NOT_FOUND.name(), MSG_DEVICE_NOT_FOUND);
        return findDeviceOrThrow(deviceId, societyId);
    }

    public void touchDeviceHeartbeat(UUID deviceId) {
        db.update(SQL_TOUCH_HEARTBEAT, Map.of(PARAM_ID, deviceId));
    }

    public void markDeviceHealthy(UUID deviceId) {
        db.update(SQL_MARK_HEALTHY, Map.of("st", ConnectionStatus.CONNECTED.name(), "cs", CircuitState.CLOSED.name(), PARAM_ID, deviceId));
    }

    public void incrementDeviceFailure(UUID deviceId, String errorMsg) {
        db.update(SQL_INCREMENT_FAILURE, DbSupport.params().addValue("err", errorMsg).addValue(PARAM_ID, deviceId));
    }

    public Map<String, Object> mapDevice(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(ApiConstants.KEY_SOCIETY_ID, DbSupport.str(row.get(ApiConstants.COL_SOCIETY_ID)));
        out.put("deviceCode", DbSupport.str(row.get("device_code")));
        out.put(ApiConstants.KEY_NAME, DbSupport.str(row.get(ApiConstants.KEY_NAME)));
        out.put(KEY_DEVICE_TYPE, DbSupport.str(row.get(COL_DEVICE_TYPE)));
        out.put(KEY_VENDOR_NAME, DbSupport.str(row.get(COL_VENDOR_NAME)));
        out.put(KEY_MODEL_NAME, DbSupport.str(row.get(COL_MODEL_NAME)));
        out.put(KEY_FIRMWARE_VERSION, DbSupport.str(row.get("firmware_version")));
        out.put("serialNumber", DbSupport.str(row.get("serial_number")));
        out.put(KEY_PROTOCOL, DbSupport.str(row.get(KEY_PROTOCOL)));
        out.put(KEY_ENDPOINT_URL, DbSupport.str(row.get("endpoint_url")));
        out.put(KEY_AUTH_TYPE, DbSupport.str(row.get("auth_type")));
        out.put("credentialRefMasked", DbSupport.str(row.get("credential_ref_masked")));
        out.put(KEY_TEMPLATE_CODE, DbSupport.str(row.get("template_code")));
        out.put(KEY_LOCATION, DbSupport.str(row.get(KEY_LOCATION)));
        out.put("wing", DbSupport.str(row.get("wing")));
        out.put(KEY_GATE_NAME, DbSupport.str(row.get(COL_GATE_NAME)));
        out.put(KEY_CONFIG, db.parseJsonMap(row.get("config_json")));
        out.put(KEY_PAYLOAD_MAPPING, db.parseJsonMap(row.get("payload_mapping_json")));
        out.put(KEY_COMMAND_TEMPLATES, db.parseJsonMap(row.get("command_templates_json")));
        out.put("pollIntervalSeconds", DbSupport.intVal(row.get("poll_interval_seconds"), 30));
        out.put("connectionStatus", DbSupport.str(row.get("connection_status")));
        out.put(KEY_ENABLED, DbSupport.boolVal(row.get(KEY_ENABLED), true));
        out.put("circuitState", DbSupport.str(row.get("circuit_state")));
        out.put("failureCount", DbSupport.intVal(row.get("failure_count"), 0));
        out.put("lastHeartbeatAt", DbSupport.iso(row.get("last_heartbeat_at")));
        out.put("lastErrorMessage", DbSupport.str(row.get("last_error_message")));
        return out;
    }

    public Map<String, Object> mapVendorTemplate(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(ApiConstants.KEY_ID, DbSupport.str(row.get(ApiConstants.KEY_ID)));
        out.put(KEY_TEMPLATE_CODE, DbSupport.str(row.get("template_code")));
        out.put(KEY_VENDOR_NAME, DbSupport.str(row.get(COL_VENDOR_NAME)));
        out.put("modelFamily", DbSupport.str(row.get("model_family")));
        out.put(KEY_DEVICE_TYPE, DbSupport.str(row.get(COL_DEVICE_TYPE)));
        out.put(KEY_PROTOCOL, DbSupport.str(row.get(KEY_PROTOCOL)));
        out.put("defaultPort", row.get("default_port"));
        out.put(KEY_AUTH_TYPE, DbSupport.str(row.get("auth_type")));
        out.put("defaultConfig", db.parseJsonMap(row.get("default_config_json")));
        out.put(KEY_PAYLOAD_MAPPING, db.parseJsonMap(row.get("payload_mapping_json")));
        out.put(KEY_COMMAND_TEMPLATES, db.parseJsonMap(row.get("command_templates_json")));
        out.put("sampleWebhookPayload", db.parseJsonMap(row.get("sample_webhook_payload")));
        out.put("documentationNotes", DbSupport.str(row.get("documentation_notes")));
        out.put("isBuiltIn", DbSupport.boolVal(row.get("is_built_in"), true));
        return out;
    }
}
