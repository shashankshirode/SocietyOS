package com.societyos.governance.api;

import com.societyos.governance.application.CommunityConnectService;
import com.societyos.governance.application.GovernanceService;
import com.societyos.governance.domain.GovernanceEnums.ListingType;
import com.societyos.governance.domain.GovernanceEnums.VoteSubjectType;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Governance, Inter-Flat, Resident Connect & Community", description = "AGM/Committee meetings, unit-scoped e-voting, bylaws, inter-flat mediation, resident connect & community marketplace")
public class GovernanceAndCommunityController {

    private final GovernanceService governanceService;
    private final CommunityConnectService communityConnectService;

    public GovernanceAndCommunityController(GovernanceService governanceService, CommunityConnectService communityConnectService) {
        this.governanceService = governanceService;
        this.communityConnectService = communityConnectService;
    }

    @GetMapping("/governance/meetings")
    @Operation(summary = "List governance meetings (AGM, EGM, Committee)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMeetings(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.listMeetings(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/meetings")
    @Operation(summary = "Schedule new governance meeting")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMeeting(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(governanceService.createMeeting(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/meetings/{meetingId}/rsvp")
    @Operation(summary = "RSVP or submit proxy authorization for a meeting")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rsvpMeeting(
            @PathVariable String meetingId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.rsvpMeeting(meetingId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/governance/resolutions")
    @Operation(summary = "List resolutions with live vote tallies")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listResolutions(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.listResolutions(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/resolutions")
    @Operation(summary = "Propose new governance resolution")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createResolution(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(governanceService.createResolution(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/resolutions/{id}/vote")
    @Operation(summary = "Cast unit-scoped vote on resolution (rejects duplicate unit votes with HTTP 409)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> voteResolution(
            @PathVariable String id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(governanceService.castVote(id, VoteSubjectType.RESOLUTION, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/polls/{id}/vote")
    @Operation(summary = "Cast unit-scoped vote on poll (rejects duplicate unit votes with HTTP 409)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> votePoll(
            @PathVariable String id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(governanceService.castVote(id, VoteSubjectType.POLL, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/governance/elections/{id}/vote")
    @Operation(summary = "Cast unit-scoped vote on election (rejects duplicate unit votes with HTTP 409)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> voteElection(
            @PathVariable String id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(governanceService.castVote(id, VoteSubjectType.ELECTION, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/governance/polls")
    @Operation(summary = "List community polls")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPolls(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.listPolls(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/governance/elections")
    @Operation(summary = "List society committee elections")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listElections(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.listElections(), ApiConstants.extractTraceId(request)));
    }

    @GetMapping({"/governance/bylaws", "/rules"})
    @Operation(summary = "List society bylaws, rules & legal notices")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listRulesAndBylaws(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.listRulesAndBylaws(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/rules/{ruleId}/acknowledge")
    @Operation(summary = "Acknowledge society rule or bylaw update")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acknowledgeRule(
            @PathVariable String ruleId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.acknowledgeRule(ruleId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/compliance/tasks")
    @Operation(summary = "List statutory compliance tasks")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listComplianceTasks(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.listComplianceTasks(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/compliance/tasks/{taskId}/complete")
    @Operation(summary = "Mark compliance task complete")
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeComplianceTask(
            @PathVariable String taskId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(governanceService.completeComplianceTask(taskId), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/inter-flat/issues")
    @Operation(summary = "List inter-flat dispute and mediation cases")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listInterFlatIssues(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(communityConnectService.listInterFlatIssues(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/inter-flat/issues")
    @Operation(summary = "Raise an inter-flat issue for peaceful committee mediation")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createInterFlatIssue(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(communityConnectService.createInterFlatIssue(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/resident-connect/threads")
    @Operation(summary = "List resident chat threads")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listChatThreads(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(communityConnectService.listChatThreads(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/resident-connect/threads/{threadId}/messages")
    @Operation(summary = "Send message inside a resident chat thread")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendChatMessage(
            @PathVariable String threadId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(communityConnectService.sendChatMessage(threadId, body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/community/listings")
    @Operation(summary = "List community listings with optional type filter")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCommunityListings(
            @RequestParam(required = false) String type, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(communityConnectService.listCommunityListings(type), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/community/marketplace")
    @Operation(summary = "List community marketplace listings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMarketplace(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(communityConnectService.listCommunityListings(ListingType.MARKETPLACE.name()), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/community/lost-found")
    @Operation(summary = "List community lost & found listings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listLostFound(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(communityConnectService.listCommunityListings(ListingType.LOST_FOUND.name()), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/community/borrow-lend")
    @Operation(summary = "List community borrow & lend listings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBorrowLend(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(communityConnectService.listCommunityListings(ListingType.BORROW_LEND.name()), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/community/skills")
    @Operation(summary = "List community skill & service offer listings")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSkills(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(communityConnectService.listCommunityListings(ListingType.SERVICE_OFFER.name()), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/community/listings", "/community/marketplace"})
    @Operation(summary = "Create community marketplace listing")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMarketplaceListing(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(communityConnectService.createCommunityListing(ListingType.MARKETPLACE, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/community/lost-found")
    @Operation(summary = "Create lost & found listing")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createLostFoundListing(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(communityConnectService.createCommunityListing(ListingType.LOST_FOUND, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/community/borrow-lend")
    @Operation(summary = "Create borrow & lend listing")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createBorrowLendListing(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(communityConnectService.createCommunityListing(ListingType.BORROW_LEND, body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/community/skills")
    @Operation(summary = "Create community skill/service offer listing")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSkillListing(
            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(communityConnectService.createCommunityListing(ListingType.SERVICE_OFFER, body), ApiConstants.extractTraceId(request)));
    }
}
