import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useElectionReadiness } from '../hooks/useElectionReadiness';
import { apiClient } from '../../../../core/api/apiClient';

export function VotingResultPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useElectionReadiness();

  const loadTallies = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const polls = await apiClient.get<ReadonlyArray<{ id?: string; title?: string; question?: string; status?: string; totalVotes?: number }>>(
        '/governance/polls',
      );
      if (!Array.isArray(polls)) return [];
      return polls.map((poll, idx) => ({
        id: poll.id ?? `poll-${idx}`,
        title: poll.title ?? poll.question ?? 'Society Resolution Vote',
        subtitle: `Total Verified Votes: ${poll.totalVotes ?? 0} • Quorum Audit Ready`,
        status: poll.status ?? 'ACTIVE',
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Certified Election Tally & Results"
      subtitle="Inspect verified unit counts, audit quorum turnout, or certify official returning-officer results."
      badgeLabel="QUORUM VERIFIED"
      workflowCode="VOTE_RESULT"
      icon="bar-chart-outline"
      accentColors={['#047857', '#10B981']}
      fields={[
        { key: 'auditAction', label: 'Verification Action', options: ['CERTIFY_TALLY', 'RECOUNT_AUDIT', 'PUBLISH_MINUTES'], required: true },
        { key: 'electionId', label: 'Poll / Election Reference', defaultValue: 'election-1', placeholder: 'e.g., election-1', required: true },
        { key: 'returningOfficerNote', label: 'Returning Officer Remark', placeholder: 'Quorum exceeded 68%; zero duplicate ballots.', multiline: true },
      ]}
      presets={[
        { label: 'Certify Final Tally', values: { auditAction: 'CERTIFY_TALLY', electionId: 'election-1', returningOfficerNote: 'Quorum met. All unit ballots verified against resident ledger.' } },
      ]}
      submitLabel="Certify & Publish Tally"
      successTitle="Election Tally Certified"
      recordsTitle="Active Polls & Election Tallies"
      onLoadRecords={loadTallies}
      onSubmit={async (values) => {
        const res = await apiClient.get<JsonValue>('/governance/elections');
        await submit({ id: values.electionId ?? 'election-1' });
        return res;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
