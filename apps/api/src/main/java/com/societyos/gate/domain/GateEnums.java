package com.societyos.gate.domain;

import java.util.Locale;
import java.util.Optional;

/**
 * Domain enums for visitor passes, gate movement direction, offline guard sync, and parcel handovers.
 */
public final class GateEnums {

    private GateEnums() {
    }

    public enum PassStatus {
        EXPECTED,
        CHECKED_IN,
        CHECKED_OUT,
        EXPIRED,
        CANCELLED,
        DENIED;

        public static Optional<PassStatus> parseRequestStatus(String raw) {
            String upper = raw == null ? EXPECTED.name() : raw.trim().toUpperCase(Locale.ROOT);
            return switch (upper) {
                case "APPROVED", "EXPECTED" -> Optional.of(EXPECTED);
                case "REJECTED", "DENIED" -> Optional.of(DENIED);
                case "COMPLETED", "CHECKED_OUT" -> Optional.of(CHECKED_OUT);
                case "CHECKED_IN" -> Optional.of(CHECKED_IN);
                case "EXPIRED" -> Optional.of(EXPIRED);
                case "CANCELLED" -> Optional.of(CANCELLED);
                default -> Optional.empty();
            };
        }
    }

    public enum GateDirection {
        ENTRY,
        EXIT
    }

    public enum GateEntryStatus {
        INSIDE,
        COMPLETED
    }

    public enum OfflineSyncStatus {
        SYNCED,
        CONFLICT,
        DUPLICATE_IGNORED
    }

    public enum ParcelStatus {
        AT_GATE,
        HANDED_OVER
    }

    public enum WatchlistSeverity {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL
    }

    public enum ExitAlertAction {
        CONFIRM_LEFT,
        CONFIRM_STILL_INSIDE,
        EXTEND,
        CONTACT_SECURITY
    }
}
