package com.societyos.shared.domain;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Reusable generator for business reference codes, OTPs, and verification tokens.
 */
public final class CodeGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    private CodeGenerator() {
    }

    public enum CodePrefix {
        APR("APR"),
        CMP("CMP"),
        PAY("PAY"),
        RCP("RCP"),
        RCPT("RCPT"),
        TXN("TXN"),
        VRF("VRF"),
        NOC("NOC"),
        JV("JV"),
        WO("WO"),
        PR("PR"),
        IFI("IFI"),
        RES("RES"),
        SUP("SUP"),
        COR("COR"),
        EMP("EMP"),
        DH("DH"),
        DEV("DEV"),
        CUSTOM("CUSTOM"),
        EPC("EPC"),
        OCPP("OCPP");

        private final String prefix;

        CodePrefix(String prefix) {
            this.prefix = prefix;
        }

        public String prefix() {
            return prefix;
        }
    }

    /**
     * Generates a collision-resistant human-readable reference code (e.g. {@code PAY-8F3A12B9}).
     */
    public static String nextReference(CodePrefix prefix) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return prefix.prefix() + "-" + suffix;
    }

    /**
     * Generates a 6-digit numeric OTP or pass code in range [100000, 999999].
     */
    public static String nextSixDigitCode() {
        return String.format("%06d", RANDOM.nextInt(900_000) + 100_000);
    }

    /**
     * Generates a 4-digit numeric OTP in range [1000, 9999].
     */
    public static String nextFourDigitOtp() {
        return String.format("%04d", RANDOM.nextInt(9_000) + 1_000);
    }

    /**
     * Extracts wing prefix from a unit label such as {@code A-101}, defaulting to {@code A}.
     */
    public static String extractWing(String unitLabel) {
        if (unitLabel == null || unitLabel.isBlank()) {
            return "A";
        }
        int dash = unitLabel.indexOf('-');
        return dash > 0 ? unitLabel.substring(0, dash).trim().toUpperCase() : "A";
    }
}
