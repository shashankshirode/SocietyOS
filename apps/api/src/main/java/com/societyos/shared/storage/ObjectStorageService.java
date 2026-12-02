package com.societyos.shared.storage;

import com.societyos.shared.api.DbSupport;
import com.societyos.shared.security.MultiLayerCryptoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.UUID;

@Service
public class ObjectStorageService {

    private static final Logger LOG = LoggerFactory.getLogger(ObjectStorageService.class);
    private static final String ARTIFACT_PREFIX = "Society OS Document Artifact: ";
    private static final String PURPOSE_DOCUMENT_VAULT = "DOCUMENT_VAULT";

    private final Path rootDir;
    private final MultiLayerCryptoService cryptoService;

    @Autowired
    public ObjectStorageService(
            @Value("${societyos.storage.dir:./data/societyos-objects}") String storageDir,
            MultiLayerCryptoService cryptoService) {
        this.rootDir = Paths.get(storageDir).toAbsolutePath().normalize();
        this.cryptoService = cryptoService;
    }

    public ObjectStorageService(String storageDir) {
        this(storageDir, null);
    }

    public DecodedUpload inspectAndStoreEncrypted(UUID societyId, String fileName, String base64OrText) {
        String cleanName = sanitizeFileName(fileName);
        byte[] plaintextBytes = decodeFlexible(base64OrText, cleanName);
        String sha256 = DbSupport.sha256HexBytes(plaintextBytes);
        byte[] persistedBytes = cryptoService != null
            ? cryptoService.encryptBytes(plaintextBytes, societyId, PURPOSE_DOCUMENT_VAULT)
            : plaintextBytes;
        boolean encrypted = cryptoService != null;
        String algorithm = cryptoService != null ? cryptoService.algorithmDescriptor() : "PLAINTEXT";

        try {
            Path dir = rootDir.resolve(societyId.toString()).normalize();
            if (!dir.startsWith(rootDir)) {
                throw new IllegalArgumentException("Invalid storage directory path");
            }
            Files.createDirectories(dir);
            String key = societyId + "/" + UUID.randomUUID() + "_" + cleanName + (encrypted ? ".sosec2" : "");
            Path target = rootDir.resolve(key).normalize();
            if (!target.startsWith(rootDir)) {
                throw new IllegalArgumentException("Invalid object storage target path");
            }
            Files.write(target, persistedBytes);
            return new DecodedUpload(key, sha256, plaintextBytes.length, plaintextBytes, encrypted, algorithm);
        } catch (IOException | IllegalArgumentException ex) {
            LOG.warn("Falling back to inline digest storage for society {} file {}", societyId, cleanName, ex);
            String inlineKey = societyId + "/inline/" + UUID.randomUUID() + "_" + cleanName;
            return new DecodedUpload(inlineKey, sha256, plaintextBytes.length, plaintextBytes, encrypted, algorithm);
        }
    }

    public StoredObject storeBase64OrText(UUID societyId, String fileName, String base64OrText) {
        DecodedUpload upload = inspectAndStoreEncrypted(societyId, fileName, base64OrText);
        return new StoredObject(upload.storageKey(), upload.sha256Hash(), upload.sizeBytes());
    }

    public byte[] loadDecryptedBytes(UUID societyId, String storageKey) {
        byte[] stored = loadBytes(storageKey);
        if (cryptoService != null && cryptoService.isEncryptedEnvelope(stored)) {
            return cryptoService.decryptBytes(stored, societyId, PURPOSE_DOCUMENT_VAULT);
        }
        return stored;
    }

    public byte[] loadBytes(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return (ARTIFACT_PREFIX + "unknown").getBytes(StandardCharsets.UTF_8);
        }
        try {
            Path target = rootDir.resolve(storageKey).normalize();
            if (!target.startsWith(rootDir) || !Files.exists(target)) {
                return (ARTIFACT_PREFIX + storageKey).getBytes(StandardCharsets.UTF_8);
            }
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            LOG.warn("Unable to read object {} from disk; returning fallback artifact descriptor", storageKey, ex);
            return (ARTIFACT_PREFIX + storageKey).getBytes(StandardCharsets.UTF_8);
        }
    }

    private String sanitizeFileName(String rawFileName) {
        if (rawFileName == null || rawFileName.isBlank()) {
            return "document.bin";
        }
        String sanitized = rawFileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        return sanitized.isBlank() ? "document.bin" : sanitized;
    }

    private byte[] decodeFlexible(String raw, String fileName) {
        if (raw == null || raw.isBlank()) {
            return ("Society OS Document: " + fileName).getBytes(StandardCharsets.UTF_8);
        }
        if (raw.startsWith("data:") && raw.contains(",")) {
            return Base64.getDecoder().decode(raw.substring(raw.indexOf(',') + 1));
        }
        try {
            if (raw.length() % 4 == 0 && raw.matches("^[A-Za-z0-9+/=]+$")) {
                return Base64.getDecoder().decode(raw);
            }
        } catch (IllegalArgumentException _) {
            return raw.getBytes(StandardCharsets.UTF_8);
        }
        return raw.getBytes(StandardCharsets.UTF_8);
    }

    public record StoredObject(String storageKey, String sha256Hash, long sizeBytes) {}

    public record DecodedUpload(
        String storageKey,
        String sha256Hash,
        long sizeBytes,
        byte[] plaintextBytes,
        boolean encrypted,
        String encryptionAlgorithm
    ) {}
}
