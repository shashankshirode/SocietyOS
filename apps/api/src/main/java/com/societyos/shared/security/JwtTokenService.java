package com.societyos.shared.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class JwtTokenService {

    private static final Logger LOG = LoggerFactory.getLogger(JwtTokenService.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;
    private static final TypeReference<Map<String, Object>> CLAIMS_MAP_TYPE =
        new TypeReference<>() { /* Jackson claims map token */ };
    private static final Base64.Encoder B64_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final byte[] signingKey;
    private final long accessTtlSeconds;

    public JwtTokenService(
            ObjectMapper objectMapper,
            Environment environment,
            @Value("${societyos.security.jwt-secret:}") String secret,
            @Value("${societyos.security.access-ttl-seconds:43200}") long accessTtlSeconds) {
        this.objectMapper = objectMapper;
        this.signingKey = resolveSigningKey(environment, secret);
        this.accessTtlSeconds = accessTtlSeconds;
    }

    public String createAccessToken(Map<String, Object> claims) {
        try {
            long now = Instant.now().getEpochSecond();
            Map<String, Object> payload = new LinkedHashMap<>(claims);
            payload.put("iss", "society-os-api");
            payload.put("iat", now);
            payload.put("exp", now + accessTtlSeconds);
            String headerJson = objectMapper.writeValueAsString(Map.of("alg", "HS256", "typ", "JWT"));
            String payloadJson = objectMapper.writeValueAsString(payload);
            String signingInput = B64_ENC.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8))
                + "."
                + B64_ENC.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
            String signature = sign(signingInput);
            return signingInput + "." + signature;
        } catch (JsonProcessingException | NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Unable to create JWT access token", ex);
        }
    }

    public Optional<Map<String, Object>> verifyAndDecode(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            String expectedSig = sign(signingInput);
            if (!MessageDigest.isEqual(
                    expectedSig.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8))) {
                return Optional.empty();
            }
            byte[] decoded = B64_DEC.decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(decoded, CLAIMS_MAP_TYPE);
            Object expObj = claims.get("exp");
            if (expObj instanceof Number exp && Instant.now().getEpochSecond() > exp.longValue()) {
                return Optional.empty();
            }
            return Optional.of(claims);
        } catch (IOException | IllegalArgumentException | NoSuchAlgorithmException | InvalidKeyException ex) {
            LOG.debug("Rejected malformed or unverifiable JWT token", ex);
            return Optional.empty();
        }
    }

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    private String sign(String data) throws NoSuchAlgorithmException, InvalidKeyException {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(signingKey, HMAC_ALGORITHM));
        return B64_ENC.encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] resolveSigningKey(Environment environment, String configuredSecret) {
        boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));
        if (configuredSecret == null || configuredSecret.isBlank()) {
            if (isProd) {
                throw new IllegalStateException("JWT_SECRET must be configured with at least 32 bytes in production");
            }
            LOG.warn("societyos.security.jwt-secret not configured; generating ephemeral signing key for non-production runtime");
            byte[] generated = new byte[MIN_SECRET_BYTES];
            new SecureRandom().nextBytes(generated);
            return generated;
        }
        byte[] keyBytes = configuredSecret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("societyos.security.jwt-secret must be at least 32 bytes");
        }
        if (isProd && configuredSecret.contains("dev-local")) {
            throw new IllegalStateException("Production deployment cannot use a local development placeholder JWT secret");
        }
        return keyBytes;
    }
}
