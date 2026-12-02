package com.societyos.communications.api;

import com.societyos.communications.application.ComplaintService;
import com.societyos.communications.application.DocumentVaultService;
import com.societyos.communications.application.NocAndMoveService;
import com.societyos.communications.application.NoticeAndNotificationService;
import com.societyos.communications.domain.CommunicationEnums.MoveRequestType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for Helpdesk Complaints, Notices, Notifications/SSE, Document Vault, NOCs, and Move Lifecycle.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Complaints, Notices, Notifications, Documents, NOC & Lifecycle", description = "Helpdesk SLA tickets, notices, SSE notifications, SHA-256 document vault, dues-gated NOC issuance, move-in/out & public certificate verifier")
public class ComplaintsNoticesDocsController {

    private final ComplaintService complaintService;
    private final NoticeAndNotificationService noticeService;
    private final DocumentVaultService documentService;
    private final NocAndMoveService nocAndMoveService;

    public ComplaintsNoticesDocsController(
            ComplaintService complaintService,
            NoticeAndNotificationService noticeService,
            DocumentVaultService documentService,
            NocAndMoveService nocAndMoveService) {
        this.complaintService = complaintService;
        this.noticeService = noticeService;
        this.documentService = documentService;
        this.nocAndMoveService = nocAndMoveService;
    }

    @GetMapping({"/complaints", "/admin/complaints", "/helpdesk/tickets"})
    @Operation(summary = "List complaints/helpdesk tickets (residents see own unit tickets; staff/admin see society queue)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listComplaints(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.listComplaints(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/complaints/{complaintId}")
    @Operation(summary = "Get complaint detail with comment timeline")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getComplaint(
            @PathVariable String complaintId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.getComplaint(complaintId), ApiConstants.extractTraceId(request)));
    }

    @RequestMapping(value = "/complaints/{complaintId}", method = {RequestMethod.POST, RequestMethod.PATCH})
    @Operation(summary = "Update complaint status, assignee, or feedback")
    public ResponseEntity<ApiResponse<Map<String, Object>>> patchComplaint(
            @PathVariable String complaintId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.patchComplaint(complaintId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/complaints/{complaintId}/feedback")
    @Operation(summary = "Submit resident rating/feedback on resolved complaint")
    public ResponseEntity<ApiResponse<Map<String, Object>>> feedbackComplaint(
            @PathVariable String complaintId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.feedbackComplaint(complaintId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/complaints", "/helpdesk/tickets"})
    @Operation(summary = "File a new maintenance or service complaint with automatic SLA routing")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createComplaint(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(complaintService.createComplaint(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/complaints/{complaintId}/comments")
    @Operation(summary = "Add comment or resolution note to complaint")
    public ResponseEntity<ApiResponse<Map<String, Object>>> commentComplaint(
            @PathVariable String complaintId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(complaintService.commentComplaint(complaintId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/complaints/{complaintId}/assign")
    @Operation(summary = "Assign complaint to staff or manager")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignComplaint(
            @PathVariable String complaintId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.assignComplaint(complaintId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/complaints/{complaintId}/reopen")
    @Operation(summary = "Reopen resolved complaint")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reopenComplaint(
            @PathVariable String complaintId,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.reopenComplaint(complaintId, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/complaints/{complaintId}/resolve")
    @Operation(summary = "Mark complaint as resolved")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolveComplaint(
            @PathVariable String complaintId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.updateComplaintState(complaintId, false), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/complaints/{complaintId}/escalate")
    @Operation(summary = "Escalate complaint to management queue")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalateComplaint(
            @PathVariable String complaintId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.updateComplaintState(complaintId, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/helpdesk/faqs")
    @Operation(summary = "List society helpdesk FAQs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFaqs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(complaintService.listFaqs(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/notices", "/admin/notices"})
    @Operation(summary = "List society notices")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listNotices(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.listNotices(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/notices", "/admin/notices"})
    @Operation(summary = "Create or publish society notice")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createNotice(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(noticeService.createNotice(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/notices/{noticeId}/acknowledge")
    @Operation(summary = "Acknowledge reading an important notice")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acknowledgeNotice(
            @PathVariable String noticeId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.acknowledgeNotice(noticeId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/admin/notices/{noticeId}/publish")
    @Operation(summary = "Publish a draft notice")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publishNotice(
            @PathVariable String noticeId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.publishNotice(noticeId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/notifications")
    @Operation(summary = "List user notifications")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listNotifications(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.listNotifications(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/notifications/{id}/read")
    @Operation(summary = "Mark notification read")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markNotificationRead(
            @PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.markNotificationRead(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/notifications/preferences", "/resident/notifications/preferences"})
    @Operation(summary = "Get user notification preferences")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNotificationPreferences(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.getNotificationPreferences(), ApiConstants.extractTraceId(request)));
    }

    @PutMapping({"/notifications/preferences", "/resident/notifications/preferences"})
    @Operation(summary = "Update user notification preferences")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateNotificationPreferences(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.updateNotificationPreferences(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping(value = "/notifications/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to real-time SSE notifications")
    public SseEmitter streamNotifications() {
        return noticeService.streamNotifications();
    }

    @GetMapping("/documents")
    @Operation(summary = "List document vault entries accessible to actor (with verification status flags)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDocuments(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.listDocuments(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/admin/documents/verification")
    @Operation(summary = "List society document background verification queue for Society Admin")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVerificationQueue(
            @RequestParam(required = false) String status, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.listVerificationQueue(status), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/documents")
    @Operation(summary = "Encrypt (multi-layer), SHA-256 hash, upload & trigger background verification checks")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadDocument(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(documentService.uploadDocument(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/documents/{documentId}/verify")
    @Operation(summary = "Run background-style structural & security verification checks synchronously on demand")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyDocumentNow(
            @PathVariable String documentId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.verifyDocumentNow(documentId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/documents/{documentId}/download")
    @Operation(summary = "Decrypt multi-layer envelope & download authorized document bytes")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable String documentId) {
        var file = documentService.downloadDecryptedDocument(documentId);
        return ResponseEntity.ok()
            .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName() + "\"")
            .contentType(file.mediaType())
            .body(file.bytes());
    }

    @GetMapping("/documents/{documentId}/versions")
    @Operation(summary = "Get version history for document")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDocumentVersions(
            @PathVariable String documentId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.getDocumentVersions(documentId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/documents/{documentId}/access-logs")
    @Operation(summary = "Get document access audit trail")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDocumentAccessLogs(
            @PathVariable String documentId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.getDocumentAccessLogs(documentId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/noc-requests", "/noc/requests"})
    @Operation(summary = "List NOC certificate requests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listNocs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.listNocs(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/noc-requests", "/noc/requests"})
    @Operation(summary = "Submit an NOC request (evaluates current unit dues clearance automatically)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createNoc(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(nocAndMoveService.createNoc(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/noc-requests/{requestId}/approve", "/noc/requests/{requestId}/approve"})
    @Operation(summary = "Approve and issue NOC with verifiable public QR token (strictly blocked with HTTP 422 if dues are unpaid)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveNoc(
            @PathVariable String requestId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.approveNoc(requestId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/noc-requests/{requestId}/reject", "/noc/requests/{requestId}/reject"})
    @Operation(summary = "Reject NOC request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectNoc(
            @PathVariable String requestId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.rejectNoc(requestId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/public/verify/{token}")
    @Operation(summary = "Publicly verify authenticity of an issued Society OS certificate, NOC, or receipt")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publicVerifyDocument(
            @PathVariable String token, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.publicVerifyDocument(token), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/move-in-requests")
    @Operation(summary = "List move-in lifecycle requests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMoveInRequests(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.listMoveRequests(MoveRequestType.MOVE_IN), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/move-out-requests")
    @Operation(summary = "List move-out lifecycle requests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMoveOutRequests(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.listMoveRequests(MoveRequestType.MOVE_OUT), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/move-in-requests")
    @Operation(summary = "Create move-in clearance request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMoveInRequest(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(nocAndMoveService.createMoveRequest(MoveRequestType.MOVE_IN, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/move-out-requests")
    @Operation(summary = "Create move-out clearance request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMoveOutRequest(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(nocAndMoveService.createMoveRequest(MoveRequestType.MOVE_OUT, body), ApiConstants.extractTraceId(request)));
    }
}
