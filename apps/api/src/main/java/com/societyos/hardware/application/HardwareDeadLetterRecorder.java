package com.societyos.hardware.application;

import com.societyos.hardware.infrastructure.HardwareDeviceRepository;
import com.societyos.hardware.infrastructure.HardwareTelemetryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Isolated transaction boundary persisting dead-letter hardware events and circuit-breaker failure increments
 * even when the outer hardware ingestion transaction rolls back.
 */
@Service
public class HardwareDeadLetterRecorder {

    private static final String DEAD_LETTER_STATUS = "DEAD_LETTER";

    private final HardwareDeviceRepository deviceRepository;
    private final HardwareTelemetryRepository telemetryRepository;

    public HardwareDeadLetterRecorder(
            HardwareDeviceRepository deviceRepository,
            HardwareTelemetryRepository telemetryRepository) {
        this.deviceRepository = deviceRepository;
        this.telemetryRepository = telemetryRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public void recordDeadLetterEvent(
            UUID societyId,
            UUID deviceId,
            String deviceType,
            String eventType,
            String direction,
            Object rawPayload,
            Object normalizedPayload,
            String errorMsg,
            boolean incrementFailureCount) {
        if (!deviceRepository.existsDeviceById(deviceId)) {
            return;
        }
        telemetryRepository.logHardwareEvent(
            societyId, deviceId, deviceType, eventType, direction, DEAD_LETTER_STATUS,
            rawPayload, normalizedPayload, errorMsg
        );
        if (incrementFailureCount) {
            deviceRepository.incrementDeviceFailure(deviceId, errorMsg);
        }
    }
}
