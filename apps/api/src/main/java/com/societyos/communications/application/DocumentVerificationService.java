package com.societyos.communications.application;

import com.societyos.communications.domain.CommunicationEnums.DocumentVerificationFlag;
import com.societyos.communications.domain.CommunicationEnums.DocumentVerificationStatus;
import com.societyos.communications.infrastructure.DocumentVaultRepository;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.DbSupport;
import com.societyos.shared.audit.AuditService;
import com.societyos.shared.domain.AuditEnums.AuditAction;
import com.societyos.shared.domain.AuditEnums.AuditResourceType;
import com.societyos.shared.domain.NotificationEnums.NotificationCategory;
import com.societyos.shared.domain.NotificationEnums.NotificationPriority;
import com.societyos.shared.notifications.NotificationService;
import com.societyos.shared.storage.ObjectStorageService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Background multi-stage document verification engine powered by Apache Tika, Apache PDFBox,
 * JDK ImageIO, structural integrity scanning, and MIME-spoofing detection.
 */
@Service
public class DocumentVerificationService {

    private static final Logger LOG = LoggerFactory.getLogger(DocumentVerificationService.class);

    private static final Set<String> DANGEROUS_EXTENSIONS = Set.of(
        ".exe", ".bat", ".cmd", ".sh", ".ps1", ".msi", ".dll", ".vbs", ".js", ".html", ".htm"
    );
    private static final Set<String> DANGEROUS_MIME_PREFIXES = Set.of(
        "application/x-msdownload",
        "application/x-dosexec",
        "application/x-sh",
        "application/x-executable",
        "application/javascript",
        "text/javascript",
        "text/html"
    );
    private static final int MIN_VALID_IMAGE_DIMENSION = 16;

    private final DocumentVaultRepository repository;
    private final ObjectStorageService storageService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final Tika tika = new Tika();

    public DocumentVerificationService(
            DocumentVaultRepository repository,
            ObjectStorageService storageService,
            NotificationService notificationService,
            AuditService auditService) {
        this.repository = repository;
        this.storageService = storageService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    /**
     * Dispatches verification on a background virtual thread so uploads return immediately while
     * structural &amp; security checks complete and update Resident, Flat Owner &amp; Society Admin status flags.
     */
    @Async("documentVerificationExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public CompletableFuture<Map<String, Object>> verifyDocumentAsync(
            UUID societyId,
            UUID documentId,
            UUID unitId,
            UUID ownerUserId,
            String documentTitle,
            String fileName,
            String declaredMimeType,
            String storageKey,
            byte[] plaintextSnapshot) {
        Map<String, Object> outcome = runVerificationInternal(
            societyId, documentId, unitId, ownerUserId, documentTitle, fileName, declaredMimeType, storageKey, plaintextSnapshot
        );
        return CompletableFuture.completedFuture(outcome);
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> verifyDocumentSynchronously(
            UUID societyId,
            UUID documentId,
            UUID unitId,
            UUID ownerUserId,
            String documentTitle,
            String fileName,
            String declaredMimeType,
            String storageKey,
            byte[] plaintextSnapshot) {
        return runVerificationInternal(
            societyId, documentId, unitId, ownerUserId, documentTitle, fileName, declaredMimeType, storageKey, plaintextSnapshot
        );
    }

    private Map<String, Object> runVerificationInternal(
            UUID societyId,
            UUID documentId,
            UUID unitId,
            UUID ownerUserId,
            String documentTitle,
            String fileName,
            String declaredMimeType,
            String storageKey,
            byte[] plaintextSnapshot) {
        byte[] content = plaintextSnapshot != null && plaintextSnapshot.length > 0
            ? plaintextSnapshot
            : storageService.loadDecryptedBytes(societyId, storageKey);

        Map<String, Object> checks = new LinkedHashMap<>();
        String lowerName = fileName != null ? fileName.toLowerCase(Locale.ROOT) : "document.bin";
        boolean dangerousExtension = DANGEROUS_EXTENSIONS.stream().anyMatch(lowerName::endsWith);
        String detectedMime = detectMimeSafely(content, lowerName);
        boolean dangerousMime = DANGEROUS_MIME_PREFIXES.stream().anyMatch(detectedMime::startsWith);
        String textSample = content.length <= 65536
            ? new String(content, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT)
            : new String(content, 0, 65536, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        boolean scriptMarker = containsDangerousScript(textSample);

        checks.put("detectedMimeType", detectedMime);
        checks.put("declaredMimeType", declaredMimeType == null ? "" : declaredMimeType);
        checks.put("fileSizeBytes", content.length);
        checks.put("dangerousExtension", dangerousExtension);
        checks.put("dangerousMime", dangerousMime);
        checks.put("scriptScanClean", !scriptMarker);

        DocumentVerificationStatus status;
        DocumentVerificationFlag flag;
        int score;
        String summary;

        if (dangerousExtension || dangerousMime || scriptMarker) {
            status = DocumentVerificationStatus.REJECTED;
            flag = DocumentVerificationFlag.SECURITY_RISK_BLOCKED;
            score = 10;
            summary = "Blocked by background security scanner: unsafe file type or embedded script detected (" + detectedMime + ").";
            checks.put("structureValid", false);
        } else if (lowerName.endsWith(".pdf") || "application/pdf".equals(detectedMime)) {
            PdfInspection pdf = inspectPdf(content);
            checks.put("structureValid", pdf.valid());
            checks.put("pageCount", pdf.pageCount());
            checks.put("pdfEncrypted", pdf.encrypted());
            checks.put("pdfEmbeddedScript", pdf.embeddedScript());

            if (pdf.embeddedScript()) {
                status = DocumentVerificationStatus.REJECTED;
                flag = DocumentVerificationFlag.SECURITY_RISK_BLOCKED;
                score = 15;
                summary = "PDF contains prohibited active script/launch actions.";
            } else if (!pdf.valid()) {
                // Allow text/inline fallback artifacts cleanly only with manual review flag if text fallback
                boolean isInlineDescriptor = textSample.startsWith("society os document");
                if (isInlineDescriptor) {
                    status = DocumentVerificationStatus.FLAGGED;
                    flag = DocumentVerificationFlag.NEEDS_MANUAL_REVIEW;
                    score = 65;
                    summary = "Metadata descriptor uploaded without binary PDF payload; marked for admin/owner review.";
                } else if (dangerousExtension) {
                    status = DocumentVerificationStatus.REJECTED;
                    flag = DocumentVerificationFlag.SECURITY_RISK_BLOCKED;
                    score = 20;
                    summary = "Malformed PDF binary failed Apache PDFBox structural check.";
                } else {
                    status = DocumentVerificationStatus.FLAGGED;
                    flag = DocumentVerificationFlag.NEEDS_MANUAL_REVIEW;
                    score = 55;
                    summary = "File extension is .pdf but content failed PDFBox header verification (" + detectedMime + ").";
                }
            } else if (pdf.encrypted()) {
                status = DocumentVerificationStatus.FLAGGED;
                flag = DocumentVerificationFlag.NEEDS_MANUAL_REVIEW;
                score = 70;
                summary = "Valid PDF (" + pdf.pageCount() + " pages) is password-protected; manual verification advised.";
            } else {
                status = DocumentVerificationStatus.VERIFIED;
                flag = DocumentVerificationFlag.VERIFIED_AUTHENTIC;
                score = 96;
                summary = "Verified authentic PDF (" + pdf.pageCount() + " page" + (pdf.pageCount() == 1 ? "" : "s")
                    + ") via Apache Tika & PDFBox.";
            }
        } else if (isImageExtensionOrMime(lowerName, detectedMime)) {
            ImageInspection img = inspectImage(content);
            checks.put("structureValid", img.valid());
            checks.put("imageWidth", img.width());
            checks.put("imageHeight", img.height());

            if (!img.valid()) {
                status = DocumentVerificationStatus.FLAGGED;
                flag = DocumentVerificationFlag.NEEDS_MANUAL_REVIEW;
                score = 50;
                summary = "Image payload could not be decoded cleanly (" + detectedMime + "); flagged for review.";
            } else if (img.width() < MIN_VALID_IMAGE_DIMENSION || img.height() < MIN_VALID_IMAGE_DIMENSION) {
                status = DocumentVerificationStatus.FLAGGED;
                flag = DocumentVerificationFlag.NEEDS_MANUAL_REVIEW;
                score = 60;
                summary = "Image resolution (" + img.width() + "x" + img.height() + ") is too low for reliable KYC readability.";
            } else {
                status = DocumentVerificationStatus.VERIFIED;
                flag = DocumentVerificationFlag.VERIFIED_AUTHENTIC;
                score = 94;
                summary = "Verified authentic image (" + img.width() + "x" + img.height() + ", " + detectedMime + ").";
            }
        } else if (detectedMime.startsWith("text/")) {
            checks.put("structureValid", content.length >= 12);
            if (content.length >= 12) {
                status = DocumentVerificationStatus.VERIFIED;
                flag = DocumentVerificationFlag.VERIFIED_AUTHENTIC;
                score = 88;
                summary = "Verified text/document payload via Apache Tika (" + detectedMime + ").";
            } else {
                status = DocumentVerificationStatus.FLAGGED;
                flag = DocumentVerificationFlag.NEEDS_MANUAL_REVIEW;
                score = 55;
                summary = "Uploaded document content is unusually short; flagged for manual check.";
            }
        } else {
            checks.put("structureValid", false);
            status = DocumentVerificationStatus.FLAGGED;
            flag = DocumentVerificationFlag.NEEDS_MANUAL_REVIEW;
            score = 60;
            summary = "Unrecognized document format (" + detectedMime + "); requires manual society admin verification.";
        }

        String recordStatus = switch (status) {
            case VERIFIED -> "VERIFIED";
            case REJECTED -> "REJECTED";
            case FLAGGED -> "PENDING_VERIFICATION";
            case PENDING_VERIFICATION, SCANNING -> "PENDING_VERIFICATION";
        };

        repository.updateVerificationResult(
            documentId,
            societyId,
            status.name(),
            flag.name(),
            score,
            summary,
            checks,
            recordStatus
        );

        if (unitId != null) {
            repository.syncUnitDocumentStatus(unitId, societyId, status.name());
        }

        notifyStakeholders(societyId, unitId, ownerUserId, documentId, documentTitle, status, flag, summary);
        auditService.record(
            societyId,
            AuditAction.DOCUMENT_VERIFICATION.name(),
            AuditResourceType.DOCUMENT.name(),
            documentId.toString(),
            "Background verification completed: " + status.name() + " (" + flag.name() + ", score=" + score + ")",
            checks
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put(ApiConstants.KEY_ID, documentId.toString());
        result.put("verificationStatus", status.name());
        result.put("verificationFlag", flag.name());
        result.put("verificationScore", score);
        result.put("verificationSummary", summary);
        result.put("checks", checks);
        return result;
    }

    private void notifyStakeholders(
            UUID societyId,
            UUID unitId,
            UUID ownerUserId,
            UUID documentId,
            String documentTitle,
            DocumentVerificationStatus status,
            DocumentVerificationFlag flag,
            String summary) {
        String title = "Document Verification: " + status.name().replace('_', ' ');
        String body = documentTitle + " -> " + flag.name() + ". " + summary;
        NotificationPriority priority = status == DocumentVerificationStatus.REJECTED
            ? NotificationPriority.HIGH
            : NotificationPriority.NORMAL;
        String deepLink = "/documents/" + documentId;

        if (ownerUserId != null) {
            notificationService.dispatchToUser(
                societyId, ownerUserId, title, body, NotificationCategory.DOCUMENT, priority, deepLink
            );
        }
        if (unitId != null) {
            List<UUID> flatOwners = repository.findFlatOwnerUserIds(societyId, unitId);
            for (UUID flatOwnerId : flatOwners) {
                if (ownerUserId == null || !flatOwnerId.equals(ownerUserId)) {
                    notificationService.dispatchToUser(
                        societyId, flatOwnerId, "Flat Document " + status.name(), body,
                        NotificationCategory.DOCUMENT, priority, deepLink
                    );
                }
            }
        }
        notificationService.broadcastSocietyRole(
            societyId,
            List.of(ApiConstants.ROLE_SOCIETY_ADMIN, ApiConstants.ROLE_SECRETARY),
            "Admin Document Check: " + status.name(),
            body,
            NotificationCategory.DOCUMENT,
            priority
        );
    }

    private String detectMimeSafely(byte[] content, String fileName) {
        try {
            String detected = tika.detect(content, fileName);
            return detected != null ? detected.toLowerCase(Locale.ROOT) : "application/octet-stream";
        } catch (RuntimeException ex) {
            LOG.debug("Apache Tika MIME detection fallback for {}", fileName, ex);
            return "application/octet-stream";
        }
    }

    private static boolean containsDangerousScript(String sample) {
        return sample.contains("<script")
            || sample.contains("javascript:")
            || sample.contains("powershell")
            || sample.contains("cmd.exe");
    }

    private static boolean isImageExtensionOrMime(String lowerName, String detectedMime) {
        return detectedMime.startsWith("image/")
            || lowerName.endsWith(".png")
            || lowerName.endsWith(".jpg")
            || lowerName.endsWith(".jpeg")
            || lowerName.endsWith(".gif")
            || lowerName.endsWith(".bmp")
            || lowerName.endsWith(".webp");
    }

    private static PdfInspection inspectPdf(byte[] content) {
        String raw = new String(content, StandardCharsets.ISO_8859_1);
        boolean embeddedJs = raw.contains("/JavaScript") || raw.contains("/JS") || raw.contains("/Launch");
        try (PDDocument doc = Loader.loadPDF(content)) {
            return new PdfInspection(true, doc.getNumberOfPages(), doc.isEncrypted(), embeddedJs);
        } catch (IOException ex) {
            LOG.debug("PDFBox inspection failed: {}", ex.getMessage());
            return new PdfInspection(false, 0, false, embeddedJs);
        }
    }

    private static ImageInspection inspectImage(byte[] content) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(content));
            if (img == null) {
                return new ImageInspection(false, 0, 0);
            }
            return new ImageInspection(true, img.getWidth(), img.getHeight());
        } catch (IOException ex) {
            LOG.debug("ImageIO inspection failed: {}", ex.getMessage());
            return new ImageInspection(false, 0, 0);
        }
    }

    private record PdfInspection(boolean valid, int pageCount, boolean encrypted, boolean embeddedScript) {}

    private record ImageInspection(boolean valid, int width, int height) {}
}
