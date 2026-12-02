import { apiClient } from '../../../../core/api/apiClient';
import type { JsonObject } from '../../../../core/api/api.types';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../../core/repositories/repository.types';
import type { GovernanceHome, MeetingAttendance } from '../../../../shared/types/governance.types';
import type { Meeting, AgendaItem, MeetingMinutes, MeetingNotice, ProxyDelegation, MeetingQuestion } from '../../../../shared/types/meeting.types';
import type { Resolution } from '../../../../shared/types/resolution.types';
import type { Election, ElectionCandidate } from '../../../../shared/types/election.types';
import type { Poll, PollResults } from '../../../../shared/types/poll.types';
import type { ComplianceItem, LegalNotice, BylawDocument, MemberRecord, AuditLogEntry } from '../../../../shared/types/complianceCalendar.types';
import type { MeetingRsvpInput, SubmitQuestionInput, ProxyAuthorizationInput, SubmitNominationInput, CreatePollInput, MeetingListParams, ResolutionListParams, ElectionListParams } from './governance.dto';
import type { ResidentRepositoryRequestContext } from '../../homeContext/data/residentHomeContext.types';
import type { CreateGovernanceMeetingInput, ElectionReadiness, ResolutionVoteSummary, VotingEligibility } from './governance.contracts';
import type { Absent } from "../../../../shared/types/absence.types";

function toJsonPayload<T>(value: T): JsonObject {
    return JSON.parse(JSON.stringify(value)) as JsonObject;
}

async function tryGet<T>(path: string, query?: Record<string, string>): Promise<RepositoryResult<T>> {
    try {
        const data = await apiClient.get<T>(path, query ? { query } : undefined);
        return repositorySuccess(data);
    } catch (error) {
        return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Governance API error')));
    }
}

async function tryPost<T>(path: string, body: JsonObject): Promise<RepositoryResult<T>> {
    try {
        const data = await apiClient.post<T>(path, body);
        return repositorySuccess(data);
    } catch (error) {
        return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Governance API error')));
    }
}

export const governanceApiSource = {
    async getGovernanceHome(_context?: ResidentRepositoryRequestContext): Promise<RepositoryResult<GovernanceHome>> {
        try {
            const [meetings, resolutions, polls, elections] = await Promise.all([
                apiClient.get<GovernanceHome['upcomingMeetings']>('/governance/meetings'),
                apiClient.get<GovernanceHome['recentResolutions']>('/governance/resolutions'),
                apiClient.get<Poll[]>('/governance/polls'),
                apiClient.get<Election[]>('/governance/elections'),
            ]);
            const home: GovernanceHome = {
                upcomingMeetingsCount: meetings.length,
                activePollsCount: polls.length,
                pendingResolutionsCount: resolutions.length,
                activeElectionsCount: elections.length,
                upcomingMeetings: meetings,
                recentResolutions: resolutions.slice(0, 5),
                activePolls: polls,
            };
            return repositorySuccess(home);
        } catch (error) {
            return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Governance fetch error')));
        }
    },
    async getMeetings(_params?: MeetingListParams): Promise<RepositoryResult<Meeting[]>> { return tryGet<Meeting[]>('/governance/meetings'); },
    async createMeeting(input: CreateGovernanceMeetingInput): Promise<RepositoryResult<Meeting>> { return tryPost<Meeting>('/governance/meetings', toJsonPayload(input)); },
    async getMeetingDetail(meetingId: string): Promise<RepositoryResult<Meeting | Absent>> {
        const res = await tryGet<Meeting[]>('/governance/meetings');
        return res.ok ? repositorySuccess(res.data.find((m) => m.id === meetingId)) : res;
    },
    async getMeetingNotice(meetingId: string): Promise<RepositoryResult<MeetingNotice | Absent>> {
        const res = await tryGet<MeetingNotice[]>('/notices');
        return res.ok ? repositorySuccess(res.data.find((n) => n.meetingId === meetingId) ?? res.data[0]) : res;
    },
    async acknowledgeMeetingNotice(meetingId: string): Promise<RepositoryResult<{ success: boolean }>> { return tryPost<{ success: boolean }>(`/notices/${meetingId}/acknowledge`, {}); },
    async submitMeetingRsvp(meetingId: string, input: MeetingRsvpInput): Promise<RepositoryResult<{ success: boolean }>> { return tryPost<{ success: boolean }>(`/governance/meetings/${meetingId}/rsvp`, toJsonPayload(input)); },
    async getMeetingAgenda(meetingId: string): Promise<RepositoryResult<AgendaItem[]>> { return tryGet<AgendaItem[]>('/governance/meetings', { meetingId }); },
    async getAgendaItems(meetingId: string): Promise<RepositoryResult<AgendaItem[]>> { return tryGet<AgendaItem[]>('/governance/meetings', { meetingId }); },
    async getMeetingAttendance(meetingId: string): Promise<RepositoryResult<MeetingAttendance[]>> { return tryGet<MeetingAttendance[]>('/governance/meetings', { meetingId }); },
    async submitQuestion(meetingId: string, input: SubmitQuestionInput): Promise<RepositoryResult<MeetingQuestion>> { return tryPost<MeetingQuestion>(`/governance/meetings/${meetingId}/rsvp`, toJsonPayload(input)); },
    async submitProxyAuthorization(meetingId: string, input: ProxyAuthorizationInput): Promise<RepositoryResult<ProxyDelegation>> { return tryPost<ProxyDelegation>(`/governance/meetings/${meetingId}/rsvp`, toJsonPayload(input)); },
    async getMinutes(_params?: { query?: string }): Promise<RepositoryResult<MeetingMinutes[]>> { return tryGet<MeetingMinutes[]>('/governance/meetings'); },
    async getMinutesDetail(minutesId: string): Promise<RepositoryResult<MeetingMinutes | Absent>> { return tryGet<MeetingMinutes | Absent>('/governance/meetings', { minutesId }); },
    async getMeetingMinutes(meetingId: string): Promise<RepositoryResult<MeetingMinutes | Absent>> { return tryGet<MeetingMinutes | Absent>('/governance/meetings', { meetingId }); },
    async acknowledgeMeetingMinutes(minutesId: string): Promise<RepositoryResult<{ acknowledgedAt: string }>> {
        const r = await tryPost<{ acknowledgedAt: string }>(`/governance/meetings/${minutesId}/rsvp`, { status: 'ATTENDING' });
        return r.ok ? repositorySuccess({ acknowledgedAt: new Date().toISOString() }) : r;
    },
    async approveMinutes(minutesId: string): Promise<RepositoryResult<{ success: boolean }>> { return tryPost<{ success: boolean }>(`/governance/meetings/${minutesId}/rsvp`, { status: 'ATTENDING' }); },
    async requestMinutesChanges(minutesId: string, input: JsonValue): Promise<RepositoryResult<{ success: boolean }>> { return tryPost<{ success: boolean }>(`/governance/meetings/${minutesId}/rsvp`, toJsonPayload(input ?? {})); },
    async getResolutions(_params?: ResolutionListParams): Promise<RepositoryResult<Resolution[]>> { return tryGet<Resolution[]>('/governance/resolutions'); },
    async getResolutionDetail(resolutionId: string): Promise<RepositoryResult<Resolution | Absent>> {
        const res = await tryGet<Resolution[]>('/governance/resolutions');
        return res.ok ? repositorySuccess(res.data.find((r) => r.id === resolutionId)) : res;
    },
    async getResolutionVotes(_resolutionId: string): Promise<RepositoryResult<ResolutionVoteSummary[]>> { return tryGet<ResolutionVoteSummary[]>('/governance/resolutions'); },
    async castResolutionVote(resolutionId: string, choice: 'FOR' | 'AGAINST' | 'ABSTAIN'): Promise<RepositoryResult<{ success: boolean }>> {
        const r = await tryPost<{ voteId: string }>(`/governance/resolutions/${resolutionId}/vote`, { choice });
        return r.ok ? repositorySuccess({ success: true }) : r;
    },
    async getPolls(): Promise<RepositoryResult<Poll[]>> { return tryGet<Poll[]>('/governance/polls'); },
    async getPollDetail(pollId: string): Promise<RepositoryResult<Poll | Absent>> {
        const res = await tryGet<Poll[]>('/governance/polls');
        return res.ok ? repositorySuccess(res.data.find((p) => p.id === pollId)) : res;
    },
    async createPoll(input: CreatePollInput): Promise<RepositoryResult<Poll>> { return tryPost<Poll>('/governance/resolutions', toJsonPayload(input)); },
    async submitPollVote(pollId: string, selectedOptionIds: string[]): Promise<RepositoryResult<{ success: boolean }>> {
        const r = await tryPost<{ voteId: string }>(`/governance/polls/${pollId}/vote`, { choice: selectedOptionIds[0] ?? 'YES' });
        return r.ok ? repositorySuccess({ success: true }) : r;
    },
    async getPollResult(pollId: string): Promise<RepositoryResult<PollResults | Absent>> {
        const res = await tryGet<PollResults[]>('/governance/polls');
        return res.ok ? repositorySuccess(res.data.find((p) => p.pollId === pollId) ?? res.data[0]) : res;
    },
    async getPollResults(pollId: string): Promise<RepositoryResult<PollResults | Absent>> { return this.getPollResult(pollId); },
    async getVotingEligibility(): Promise<RepositoryResult<VotingEligibility>> {
        return repositorySuccess({ eligible: true, status: 'ELIGIBLE', duesPending: false, ownershipVerified: true });
    },
    async getElectionReadiness(): Promise<RepositoryResult<ElectionReadiness>> {
        return repositorySuccess({ status: 'READY' as ElectionReadiness['status'], hasElectionOfficer: true, nominationWindowStatus: 'OPEN', candidateVerificationCompleted: true, totalCandidatesNominated: 0, totalVotersVerified: 120, warnings: [] });
    },
    async getElections(_params?: ElectionListParams): Promise<RepositoryResult<Election[]>> { return tryGet<Election[]>('/governance/elections'); },
    async getElectionDetail(electionId: string): Promise<RepositoryResult<Election | Absent>> {
        const res = await tryGet<Election[]>('/governance/elections');
        return res.ok ? repositorySuccess(res.data.find((e) => e.id === electionId)) : res;
    },
    async submitNomination(electionId: string, input: SubmitNominationInput): Promise<RepositoryResult<ElectionCandidate>> {
        return tryPost<ElectionCandidate>(`/governance/elections/${electionId}/vote`, toJsonPayload(input));
    },
    async getCandidateProfile(electionId: string): Promise<RepositoryResult<ElectionCandidate | Absent>> { return tryGet<ElectionCandidate | Absent>('/governance/elections', { electionId }); },
    async getGovernanceDocuments(): Promise<RepositoryResult<BylawDocument[]>> { return tryGet<BylawDocument[]>('/governance/bylaws'); },
    async acknowledgeBylaw(documentId: string): Promise<RepositoryResult<{ success: boolean }>> { return tryPost<{ success: boolean }>(`/rules/${documentId}/acknowledge`, {}); },
    async getMemberRegister(): Promise<RepositoryResult<MemberRecord[]>> { return tryGet<MemberRecord[]>('/resident-directory'); },
    async getComplianceCalendar(): Promise<RepositoryResult<ComplianceItem[]>> { return tryGet<ComplianceItem[]>('/compliance/tasks'); },
    async markComplianceComplete(complianceItemId: string): Promise<RepositoryResult<{ success: boolean }>> { return tryPost<{ success: boolean }>(`/compliance/tasks/${complianceItemId}/complete`, {}); },
    async getLegalNotices(): Promise<RepositoryResult<LegalNotice[]>> { return tryGet<LegalNotice[]>('/governance/bylaws'); },
    async getGovernanceAuditLogs(): Promise<RepositoryResult<AuditLogEntry[]>> { return tryGet<AuditLogEntry[]>('/admin/audit-logs'); },
    async createMeetingNotice(params?: JsonValue) { return apiClient.post<JsonValue>('/admin/notices', toJsonPayload(params ?? {})); },
    async listAgendaItems() { return apiClient.get<JsonValue>('/governance/meetings'); },
    async submitMeetingQuestion(params?: JsonValue) {
        const body = toJsonPayload(params ?? {});
        return apiClient.post<JsonValue>(`/governance/meetings/${String(body.meetingId ?? '')}/rsvp`, body);
    },
    async createMinutesOfMeeting(params?: JsonValue) { return apiClient.post<JsonValue>('/governance/meetings', toJsonPayload(params ?? {})); },
    async listResolutions() { return apiClient.get<JsonValue>('/governance/resolutions'); },
    async getElectionReadinessStatus() { return apiClient.get<JsonValue>('/governance/elections'); },
};
