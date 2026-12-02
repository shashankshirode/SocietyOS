package com.societyos.hardware.domain;

/**
 * Domain enumerations for vendor-agnostic Physical Hardware &amp; IoT Adapters.
 */
public final class HardwareEnums {

    private HardwareEnums() {
    }

    public enum DeviceType {
        BOOM_BARRIER,
        ANPR_CAMERA,
        RFID_READER,
        BIOMETRIC_DEVICE,
        SMART_ELECTRICITY_METER,
        SMART_WATER_METER,
        SMART_GAS_METER,
        EV_CHARGER,
        CCTV_NVR,
        GENERIC
    }

    public enum BarrierCommand {
        OPEN,
        CLOSE,
        HOLD_OPEN,
        EMERGENCY_OPEN
    }

    public enum HardwareProtocol {
        REST_WEBHOOK,
        OCPP_JSON,
        MQTT,
        MODBUS_TCP,
        ONVIF_RTSP,
        TCP_SOCKET
    }

    public enum HardwareAuthType {
        API_KEY,
        HMAC_SHA256,
        BEARER_TOKEN,
        BASIC_AUTH,
        NONE
    }

    public enum ConnectionStatus {
        CONNECTED,
        OFFLINE,
        DEGRADED
    }

    public enum CircuitState {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    public enum EventDirection {
        INBOUND,
        OUTBOUND
    }

    public enum UtilityType {
        ELECTRICITY,
        WATER,
        GAS
    }
}
