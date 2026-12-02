package com.societyos.shared.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

/**
 * 4-Layer authenticated envelope encryption engine for files and sensitive tenant data:
 *
 * <ol>
 *   <li><b>Layer 1 (Key Derivation):</b> Startup PBKDF2-HMAC-SHA512 root hardening + per-record
 *       256-bit random salt &amp; RFC 5869 HKDF-SHA512 subkey expansion bound to tenant/purpose AAD.</li>
 *   <li><b>Layer 2 (Inner AEAD Cipher):</b> ChaCha20-Poly1305 (256-bit key, 96-bit CSPRNG nonce).</li>
 *   <li><b>Layer 3 (Outer AEAD Envelope):</b> AES-256-GCM (independent 256-bit key, 96-bit CSPRNG IV).</li>
 *   <li><b>Layer 4 (Cryptographic Binding Seal):</b> HMAC-SHA512 over canonical header + ciphertexts + AAD,
 *       verified in constant time before outer or inner decryption begins.</li>
 * </ol>
 */
@Service
public class MultiLayerCryptoService {

    private static final Logger LOG = LoggerFactory.getLogger(MultiLayerCryptoService.class);
    private static final byte[] ENVELOPE_MAGIC = { 'S', 'O', 'S', 'E', 'C', '2' };
    private static final byte FORMAT_VERSION = 2;
    private static final String ALGORITHM_DESCRIPTOR = "PBKDF2-SHA512+HKDF-SHA512+CHACHA20-POLY1305+AES256-GCM+HMAC-SHA512";

    private static final String CHACHA_CIPHER = "ChaCha20-Poly1305";
    private static final String AES_GCM_CIPHER = "AES/GCM/NoPadding";
    private static final String HMAC_SHA512 = "HmacSHA512";
    private static final String PBKDF2_SHA512 = "PBKDF2WithHmacSHA512";

    private static final int KEY_BYTES = 32;
    private static final int SALT_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int HMAC_BYTES = 64;
    private static final int ROOT_KDF_ITERATIONS = 10_000;
    private static final String ROOT_SALT = "SocietyOS::MultiLayerMasterRoot::v2";

    private static final Base64.Encoder B64_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();

    private final byte[] hardenedRootKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public MultiLayerCryptoService(
            Environment environment,
            @Value("${societyos.security.master-key:}") String configuredMasterKey) {
        this.hardenedRootKey = deriveRootKey(environment, configuredMasterKey);
    }

    public String algorithmDescriptor() {
        return ALGORITHM_DESCRIPTOR;
    }

    public boolean isEncryptedEnvelope(byte[] data) {
        if (data == null || data.length < ENVELOPE_MAGIC.length + 1 + SALT_BYTES + NONCE_BYTES + NONCE_BYTES + HMAC_BYTES) {
            return false;
        }
        for (int i = 0; i < ENVELOPE_MAGIC.length; i++) {
            if (data[i] != ENVELOPE_MAGIC[i]) {
                return false;
            }
        }
        return data[ENVELOPE_MAGIC.length] == FORMAT_VERSION;
    }

    public byte[] encryptBytes(byte[] plaintext, UUID societyId, String purpose) {
        byte[] safePlaintext = plaintext == null ? new byte[0] : plaintext;
        byte[] aad = buildAad(societyId, purpose);
        byte[] salt = randomBytes(SALT_BYTES);
        byte[] innerNonce = randomBytes(NONCE_BYTES);
        byte[] outerIv = randomBytes(NONCE_BYTES);

        try {
            DerivedKeys keys = expandTenantKeys(salt, aad);

            // Layer 2: Inner ChaCha20-Poly1305
            Cipher innerCipher = Cipher.getInstance(CHACHA_CIPHER);
            innerCipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keys.innerKey(), "ChaCha20"), new IvParameterSpec(innerNonce));
            innerCipher.updateAAD(aad);
            byte[] innerCiphertext = innerCipher.doFinal(safePlaintext);

            // Layer 3: Outer AES-256-GCM
            byte[] outerAad = concat(aad, salt, innerNonce);
            Cipher outerCipher = Cipher.getInstance(AES_GCM_CIPHER);
            outerCipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keys.outerKey(), "AES"), new GCMParameterSpec(GCM_TAG_BITS, outerIv));
            outerCipher.updateAAD(outerAad);
            byte[] outerCiphertext = outerCipher.doFinal(innerCiphertext);

            // Layer 4: HMAC-SHA512 binding header + ciphertexts + AAD
            int bodySize = ENVELOPE_MAGIC.length + 1 + SALT_BYTES + NONCE_BYTES + NONCE_BYTES + 4 + outerCiphertext.length;
            ByteBuffer payloadBuf = ByteBuffer.allocate(bodySize);
            payloadBuf.put(ENVELOPE_MAGIC);
            payloadBuf.put(FORMAT_VERSION);
            payloadBuf.put(salt);
            payloadBuf.put(innerNonce);
            payloadBuf.put(outerIv);
            payloadBuf.putInt(outerCiphertext.length);
            payloadBuf.put(outerCiphertext);
            byte[] headerAndCipher = payloadBuf.array();

            byte[] macTag = computeHmacSha512(keys.macKey(), concat(headerAndCipher, aad));

            ByteBuffer finalEnvelope = ByteBuffer.allocate(headerAndCipher.length + HMAC_BYTES);
            finalEnvelope.put(headerAndCipher);
            finalEnvelope.put(macTag);
            return finalEnvelope.array();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Multi-layer encryption failure", ex);
        }
    }

    public byte[] decryptBytes(byte[] envelope, UUID societyId, String purpose) {
        if (!isEncryptedEnvelope(envelope)) {
            throw new IllegalArgumentException("Payload is not a valid SocietyOS v2 encrypted envelope");
        }
        try {
            ByteBuffer buf = ByteBuffer.wrap(envelope);
            byte[] magic = new byte[ENVELOPE_MAGIC.length];
            buf.get(magic);
            byte version = buf.get();
            if (version != FORMAT_VERSION) {
                throw new IllegalArgumentException("Unsupported encryption envelope version: " + version);
            }
            byte[] salt = new byte[SALT_BYTES];
            byte[] innerNonce = new byte[NONCE_BYTES];
            byte[] outerIv = new byte[NONCE_BYTES];
            buf.get(salt);
            buf.get(innerNonce);
            buf.get(outerIv);
            int cipherLen = buf.getInt();
            if (cipherLen <= 0 || cipherLen > buf.remaining() - HMAC_BYTES) {
                throw new SecurityException("Malformed ciphertext framing in encrypted envelope");
            }
            byte[] outerCiphertext = new byte[cipherLen];
            buf.get(outerCiphertext);
            byte[] receivedMac = new byte[HMAC_BYTES];
            buf.get(receivedMac);
            if (buf.hasRemaining()) {
                throw new SecurityException("Trailing unauthenticated bytes in encrypted envelope");
            }

            byte[] aad = buildAad(societyId, purpose);
            DerivedKeys keys = expandTenantKeys(salt, aad);

            byte[] headerAndCipher = Arrays.copyOfRange(envelope, 0, envelope.length - HMAC_BYTES);
            byte[] expectedMac = computeHmacSha512(keys.macKey(), concat(headerAndCipher, aad));
            if (!MessageDigest.isEqual(expectedMac, receivedMac)) {
                throw new SecurityException("Multi-layer envelope integrity HMAC verification failed");
            }

            byte[] outerAad = concat(aad, salt, innerNonce);
            Cipher outerCipher = Cipher.getInstance(AES_GCM_CIPHER);
            outerCipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keys.outerKey(), "AES"), new GCMParameterSpec(GCM_TAG_BITS, outerIv));
            outerCipher.updateAAD(outerAad);
            byte[] innerCiphertext = outerCipher.doFinal(outerCiphertext);

            Cipher innerCipher = Cipher.getInstance(CHACHA_CIPHER);
            innerCipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keys.innerKey(), "ChaCha20"), new IvParameterSpec(innerNonce));
            innerCipher.updateAAD(aad);
            return innerCipher.doFinal(innerCiphertext);
        } catch (GeneralSecurityException ex) {
            throw new SecurityException("Multi-layer decryption failed integrity or key validation", ex);
        }
    }

    public String encryptText(String plaintext, UUID societyId, String purpose) {
        if (plaintext == null) {
            return null;
        }
        byte[] sealed = encryptBytes(plaintext.getBytes(StandardCharsets.UTF_8), societyId, purpose);
        return "v2:" + B64_ENC.encodeToString(sealed);
    }

    public String decryptText(String encodedEnvelope, UUID societyId, String purpose) {
        if (encodedEnvelope == null || !encodedEnvelope.startsWith("v2:")) {
            return encodedEnvelope;
        }
        byte[] envelope = B64_DEC.decode(encodedEnvelope.substring(3));
        byte[] plain = decryptBytes(envelope, societyId, purpose);
        return new String(plain, StandardCharsets.UTF_8);
    }

    private DerivedKeys expandTenantKeys(byte[] salt, byte[] aad) throws GeneralSecurityException {
        // HKDF-SHA512 Extract
        byte[] prk = computeHmacSha512(salt, hardenedRootKey);
        // HKDF-SHA512 Expand into 3 independent 256-bit keys (96 bytes = 2x HMAC-SHA512 blocks)
        byte[] t1 = computeHmacSha512(prk, concat(aad, new byte[] { 0x01 }));
        byte[] t2 = computeHmacSha512(prk, concat(t1, aad, new byte[] { 0x02 }));
        byte[] innerKey = Arrays.copyOfRange(t1, 0, KEY_BYTES);
        byte[] outerKey = Arrays.copyOfRange(t1, KEY_BYTES, KEY_BYTES * 2);
        byte[] macKey = Arrays.copyOfRange(t2, 0, KEY_BYTES);
        return new DerivedKeys(innerKey, outerKey, macKey);
    }

    private byte[] deriveRootKey(Environment environment, String configuredMasterKey) {
        char[] rawChars;
        if (configuredMasterKey != null && configuredMasterKey.trim().length() >= 32) {
            rawChars = configuredMasterKey.trim().toCharArray();
        } else {
            boolean isProduction = environment != null && environment.acceptsProfiles(Profiles.of("prod", "production"));
            if (isProduction) {
                throw new IllegalStateException(
                    "societyos.security.master-key must be configured (>= 32 chars) in production environments"
                );
            }
            byte[] randomSeed = randomBytes(KEY_BYTES);
            rawChars = B64_ENC.encodeToString(randomSeed).toCharArray();
            LOG.warn("societyos.security.master-key not configured; generated ephemeral 256-bit CSPRNG master key for non-production runtime");
        }
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(PBKDF2_SHA512);
            PBEKeySpec spec = new PBEKeySpec(rawChars, ROOT_SALT.getBytes(StandardCharsets.UTF_8), ROOT_KDF_ITERATIONS, 256);
            SecretKey key = factory.generateSecret(spec);
            Arrays.fill(rawChars, '\0');
            return key.getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to initialize PBKDF2-HMAC-SHA512 root key", ex);
        }
    }

    private byte[] randomBytes(int len) {
        byte[] out = new byte[len];
        secureRandom.nextBytes(out);
        return out;
    }

    private static byte[] buildAad(UUID societyId, String purpose) {
        String tenantScope = societyId != null ? societyId.toString() : "GLOBAL";
        String safePurpose = purpose != null && !purpose.isBlank() ? purpose.trim() : "DEFAULT";
        return ("SocietyOS|v" + FORMAT_VERSION + "|" + tenantScope + "|" + safePurpose).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] computeHmacSha512(byte[] key, byte[] input) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_SHA512);
        mac.init(new SecretKeySpec(key, HMAC_SHA512));
        return mac.doFinal(input);
    }

    private static byte[] concat(byte[]... parts) {
        int len = 0;
        for (byte[] p : parts) {
            len += p.length;
        }
        byte[] out = new byte[len];
        int offset = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, offset, p.length);
            offset += p.length;
        }
        return out;
    }

    private record DerivedKeys(byte[] innerKey, byte[] outerKey, byte[] macKey) {}
}
