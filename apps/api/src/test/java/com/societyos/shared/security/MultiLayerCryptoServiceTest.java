package com.societyos.shared.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiLayerCryptoServiceTest {

    @Test
    void encryptAndDecryptBytes_enforcesTenantBindingAndTamperDetection() {
        MultiLayerCryptoService crypto = new MultiLayerCryptoService(
            new MockEnvironment().withProperty("spring.profiles.active", "test"),
            "SuperStrong-SocietyOS-TestMasterKey-32BytesMin!"
        );
        UUID gokhaleSociety = UUID.randomUUID();
        UUID rohanAnantaSociety = UUID.randomUUID();
        byte[] plaintext = "Confidential Lease & Aadhaar KYC Bytes v2".getBytes(StandardCharsets.UTF_8);

        byte[] env1 = crypto.encryptBytes(plaintext, gokhaleSociety, "DOCUMENT_VAULT");
        byte[] env2 = crypto.encryptBytes(plaintext, gokhaleSociety, "DOCUMENT_VAULT");

        assertTrue(crypto.isEncryptedEnvelope(env1));
        assertFalse(java.util.Arrays.equals(env1, env2)); // Random per-record salt + nonce + IV
        assertArrayEquals(plaintext, crypto.decryptBytes(env1, gokhaleSociety, "DOCUMENT_VAULT"));

        // Cross-tenant decryption attempt must fail
        assertThrows(SecurityException.class, () -> crypto.decryptBytes(env1, rohanAnantaSociety, "DOCUMENT_VAULT"));

        // Wrong purpose AAD must fail
        assertThrows(SecurityException.class, () -> crypto.decryptBytes(env1, gokhaleSociety, "OTHER_PURPOSE"));

        // Single-bit ciphertext tampering must fail constant-time HMAC verification before decryption
        byte[] tampered = env1.clone();
        tampered[tampered.length - 70] ^= 0x01;
        assertThrows(SecurityException.class, () -> crypto.decryptBytes(tampered, gokhaleSociety, "DOCUMENT_VAULT"));
    }

    @Test
    void encryptText_andFailClosedInProdWithoutMasterKey() {
        MultiLayerCryptoService crypto = new MultiLayerCryptoService(
            new MockEnvironment(),
            "AnotherStrongMasterKeyForTextEncryptionCheck!!"
        );
        UUID sid = UUID.randomUUID();
        String sealed = crypto.encryptText("+919822001122", sid, "PII_MOBILE");
        assertTrue(sealed.startsWith("v2:"));
        assertNotEquals("+919822001122", sealed);
        assertEquals("+919822001122", crypto.decryptText(sealed, sid, "PII_MOBILE"));

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        assertThrows(IllegalStateException.class, () -> new MultiLayerCryptoService(prodEnv, ""));
    }
}
