package com.societyos.governance.api;

import com.societyos.communications.application.DocumentVaultService;
import com.societyos.communications.application.NocAndMoveService;
import com.societyos.communications.application.NoticeAndNotificationService;
import com.societyos.communications.domain.CommunicationEnums.MoveRequestStatus;
import com.societyos.governance.application.CommunityConnectService;
import com.societyos.governance.application.GovernanceService;
import com.societyos.governance.domain.GovernanceEnums.ConnectPostAction;
import com.societyos.governance.domain.GovernanceEnums.ConnectRequestStatus;
import com.societyos.governance.domain.GovernanceEnums.InterFlatAction;
import com.societyos.governance.domain.GovernanceEnums.InterFlatRulesMetaKind;
import com.societyos.governance.domain.GovernanceEnums.MediationAction;
import com.societyos.governance.domain.GovernanceEnums.OccupancyMutationAction;
import com.societyos.governance.domain.GovernanceEnums.OccupancyView;
import com.societyos.governance.domain.GovernanceEnums.ProposalAction;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Thin REST controller for extended Inter-Flat Mediation, Resident Connect, Community Services,
 * Document/NOC/Move Lifecycle Details, Occupancy History, and Election Nominations.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Inter-Flat, Governance, Connect, Documents & Occupancy Extensions", description = "Complete Inter-Flat mediation/rules, resident connect, documents, move/NOC lifecycle & unit occupancy")
public class CommunityConnectOccupancyController {

    private final CommunityConnectService connectService;
    private final GovernanceService governanceService;
    private final DocumentVaultService documentService;
    private final NoticeAndNotificationService noticeService;
    private final NocAndMoveService nocAndMoveService;

    public CommunityConnectOccupancyController(
            CommunityConnectService connectService,
            GovernanceService governanceService,
            DocumentVaultService documentService,
            NoticeAndNotificationService noticeService,
            NocAndMoveService nocAndMoveService) {
        this.connectService = connectService;
        this.governanceService = governanceService;
        this.documentService = documentService;
        this.noticeService = noticeService;
        this.nocAndMoveService = nocAndMoveService;
    }

    @GetMapping("/inter-flat/dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> interFlatDashboard(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.interFlatDashboard(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/inter-flat/my-issues", "/inter-flat/dispute-history"})
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMyInterFlat(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listMyInterFlatIssues(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/issues/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getInterFlatDetail(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatDetail(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/issues/{id}/submit-response")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitInterFlatResponse(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.transitionInterFlat(id, InterFlatAction.SUBMIT_RESPONSE, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/inter-flat/issues/{id}/add-evidence", "/inter-flat/issues/{id}/add-evidence-placeholder"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> addInterFlatEvidence(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.transitionInterFlat(id, InterFlatAction.ADD_EVIDENCE, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/issues/{id}/notify-involved-flat")
    public ResponseEntity<ApiResponse<Map<String, Object>>> notifyInvolvedFlat(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.transitionInterFlat(id, InterFlatAction.NOTIFY_INVOLVED_FLAT, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/issues/{id}/escalate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalateInterFlatIssue(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.transitionInterFlat(id, InterFlatAction.ESCALATE, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/issues/{id}/close")
    public ResponseEntity<ApiResponse<Map<String, Object>>> closeInterFlatIssue(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.transitionInterFlat(id, InterFlatAction.CLOSE, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/issues/{id}/timeline")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getInterFlatTimeline(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatTimeline(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/issues/{id}/timeline")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addInterFlatTimeline(
            @PathVariable String id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(connectService.addInterFlatTimeline(id, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/issues/{id}/request-inspection")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestInspection(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(connectService.requestInspection(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/inspections/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getInspection(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInspection(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/inspections/{id}/complete")
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeInspection(
            @PathVariable String id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.completeInspection(id, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/mediations/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMediation(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getMediation(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/mediations/{id}/assign-mediator")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignMediator(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.updateMediation(id, MediationAction.ASSIGN_MEDIATOR, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/mediations/{id}/notes")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addMediationNote(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.updateMediation(id, MediationAction.ADD_NOTE, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/mediations/{id}/resolution-proposals")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMediationProposal(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(connectService.updateMediation(id, MediationAction.CREATE_PROPOSAL, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/resolution-proposals/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getProposal(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getProposal(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/resolution-proposals/{id}/accept")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acceptProposal(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.decideProposal(id, ProposalAction.ACCEPT, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/resolution-proposals/{id}/reject")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectProposal(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.decideProposal(id, ProposalAction.REJECT, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/resolution-proposals/{id}/closure-proof")
    public ResponseEntity<ApiResponse<Map<String, Object>>> attachProposalClosureProof(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.decideProposal(id, ProposalAction.CLOSURE_PROOF, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/settings")
    public ResponseEntity<ApiResponse<Object>> interFlatSettings(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatAndRulesMeta(InterFlatRulesMetaKind.SETTINGS), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/audit-logs")
    public ResponseEntity<ApiResponse<Object>> interFlatAuditLogs(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatAndRulesMeta(InterFlatRulesMetaKind.AUDIT_LOGS), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/rules/categories")
    public ResponseEntity<ApiResponse<Object>> ruleCategories(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatAndRulesMeta(InterFlatRulesMetaKind.RULE_CATEGORIES), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/rules/acknowledgements/my")
    public ResponseEntity<ApiResponse<Object>> myRuleAcknowledgements(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatAndRulesMeta(InterFlatRulesMetaKind.MY_ACKNOWLEDGEMENTS), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/rules/violations")
    public ResponseEntity<ApiResponse<Object>> ruleViolations(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatAndRulesMeta(InterFlatRulesMetaKind.RULE_VIOLATIONS), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/rules/penalty-readiness")
    public ResponseEntity<ApiResponse<Object>> penaltyReadiness(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getInterFlatAndRulesMeta(InterFlatRulesMetaKind.PENALTY_READINESS), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/rules/{id}", "/rules/{id}/acknowledgement-report"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRuleDetail(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getRuleDetail(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/resident-directory/search", "/resident-connect/directory", "/resident-connect/contacts"})
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> residentDirectoryList(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listResidentDirectory(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/resident-directory/residents/{id}/preview", "/resident-connect/directory/{id}"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> residentPreview(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.residentPreview(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident-directory/privacy-settings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getConnectPrivacy(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getConnectPrivacy(), ApiConstants.extractTraceId(request)));
    }

    @PatchMapping("/resident-directory/privacy-settings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> patchConnectPrivacy(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.patchConnectPrivacy(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/resident-connect/requests/incoming", "/resident-connect/requests/outgoing", "/resident-connect/requests"})
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listConnectRequests(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listConnectRequests(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/requests")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createConnectRequest(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(connectService.createConnectRequest(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident-connect/requests/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getConnectRequest(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getConnectRequest(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/requests/{id}/accept")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acceptConnectRequest(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.decideConnectRequest(id, ConnectRequestStatus.ACCEPTED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/requests/{id}/reject")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectConnectRequest(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.decideConnectRequest(id, ConnectRequestStatus.REJECTED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/resident-connect/requests/{id}/block", "/resident-connect/requests/{id}/report"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> blockConnectRequest(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.decideConnectRequest(id, ConnectRequestStatus.BLOCKED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/requests/{id}/cancel")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelConnectRequest(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.decideConnectRequest(id, ConnectRequestStatus.CANCELLED), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident-connect/blocked-residents")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBlockedResidents(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listBlockedResidents(), ApiConstants.extractTraceId(request)));
    }

    @DeleteMapping("/resident-connect/blocked-residents/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> unblockResident(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.unblockResident(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident-connect/conversations")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listConnectConversations(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listConnectChannels(false), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident-connect/reports")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listConnectReports(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listConnectChannels(true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/resident-connect/conversations/{id}/messages", "/resident-connect/threads/{id}/messages"})
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listConnectMessages(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listConnectMessages(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/conversations/{id}/messages")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendConversationMessage(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(connectService.postConnectAction(id, ConnectPostAction.SEND_MESSAGE, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/threads/{id}/mark-read")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markThreadRead(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.postConnectAction(id, ConnectPostAction.MARK_READ, null), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/messages/{id}/report")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reportMessage(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.postConnectAction(id, ConnectPostAction.REPORT_MESSAGE, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/community/services/categories", "/community/services/categories/featured"})
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> communityServiceCategories(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listCommunityServices(false), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/community/services/providers")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> communityServiceProviders(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.listCommunityServices(true), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/community/skills/service-requests", "/community/services/providers/{id}/ratings"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> communityServicesMutation(
            @PathVariable(required = false) String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(connectService.submitCommunityServiceAction(id, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/documents/{id}", "/documents/{id}/download-url"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> documentDetailOrDownload(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.getDocumentDetailOrDownload(id), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/notices/{noticeId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> noticeDetail(@PathVariable String noticeId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.getRawNoticeDetail(noticeId), ApiConstants.extractTraceId(request)));
    }

    @DeleteMapping("/documents/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteDocument(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.deleteDocument(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/documents/{id}/access-logs", "/documents/{id}/access-events"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> logDocAccess(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(documentService.logOrRequestDocAccess(id, body, false), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/documents/{id}/access-requests")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestDocAccess(
            @PathVariable String id, @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(documentService.logOrRequestDocAccess(id, body, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/move-in-requests/{id}", "/move-out-requests/{id}"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMoveDetail(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.getMoveOrNocDetail(id, false), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/noc-requests/{id}", "/noc-certificates/{id}"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNocDetail(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.getMoveOrNocDetail(id, true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/move-out-requests/{id}/clearance-checklist")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> moveOutChecklist(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.getMoveOutChecklist(id), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/move-in-requests/{id}/submit", "/move-out-requests/{id}/submit"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitMove(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.transitionMove(id, MoveRequestStatus.SUBMITTED), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/move-in-requests/{id}/cancel", "/move-out-requests/{id}/cancel"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelMove(@PathVariable String id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(nocAndMoveService.transitionMove(id, MoveRequestStatus.CANCELLED), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/occupancy-records", "/occupancy/units/{unitId}/documents", "/societies/{societyId}/units/{unitId}/occupancy-timeline"})
    public ResponseEntity<ApiResponse<Object>> occupancyHistoryViews(
            @PathVariable(required = false) String societyId, @PathVariable(required = false) String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.TIMELINE), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/owner-history")
    public ResponseEntity<ApiResponse<Object>> ownerHistory(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.OWNER_HISTORY), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/tenant-history")
    public ResponseEntity<ApiResponse<Object>> tenantHistory(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.TENANT_HISTORY), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/occupancy-overview")
    public ResponseEntity<ApiResponse<Object>> occupancyOverview(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.OVERVIEW), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/current-owner")
    public ResponseEntity<ApiResponse<Object>> currentOwner(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.CURRENT_OWNER), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/current-tenant")
    public ResponseEntity<ApiResponse<Object>> currentTenant(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.CURRENT_TENANT), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/access-status")
    public ResponseEntity<ApiResponse<Object>> accessStatus(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.ACCESS_STATUS), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/societies/{societyId}/units/{unitId}/family-members")
    public ResponseEntity<ApiResponse<Object>> unitFamilyMembers(
            @PathVariable String societyId, @PathVariable String unitId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.getOccupancyView(societyId, unitId, OccupancyView.FAMILY_MEMBERS), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/societies/{societyId}/units/{unitId}/access/activate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> activateAccess(@PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.occupancyLifecycleMutation(societyId, OccupancyMutationAction.ACTIVATE_ACCESS, null), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/societies/{societyId}/units/{unitId}/access/revoke")
    public ResponseEntity<ApiResponse<Map<String, Object>>> revokeAccess(@PathVariable String societyId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.occupancyLifecycleMutation(societyId, OccupancyMutationAction.REVOKE_ACCESS, null), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/family-members/copy")
    public ResponseEntity<ApiResponse<Map<String, Object>>> copyFamilyMembers(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.occupancyLifecycleMutation(null, OccupancyMutationAction.COPY_FAMILY_MEMBERS, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/residences/{residenceId}/short-stays")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createShortStay(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(connectService.occupancyLifecycleMutation(null, OccupancyMutationAction.CREATE_SHORT_STAY, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/residences/{residenceId}/short-stays/{stayId}/{action}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateShortStay(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.occupancyLifecycleMutation(null, OccupancyMutationAction.UPDATE_SHORT_STAY, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/residences/{residenceId}/family-portability", "/residences/{residenceId}/rental-declaration"})
    public ResponseEntity<ApiResponse<Object>> residenceLifecycleGet(@PathVariable String residenceId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.residenceLifecycleGet(residenceId, false), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/residences/{residenceId}/short-stays")
    public ResponseEntity<ApiResponse<Object>> listResidenceShortStays(@PathVariable String residenceId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.residenceLifecycleGet(residenceId, true), ApiConstants.extractTraceId(request)));
    }

    @PutMapping("/residences/{residenceId}/rental-declaration")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRentalDeclaration(
            @PathVariable String residenceId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(connectService.updateRentalDeclaration(residenceId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/elections")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createElection(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(governanceService.createElection(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/governance/elections/{electionId}/nominations")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listNominations(
            @PathVariable String electionId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.listNominations(electionId), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/elections/{electionId}/nominations")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createNomination(
            @PathVariable String electionId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(governanceService.createNomination(electionId, body), ApiConstants.extractTraceId(request)));
    }
}
