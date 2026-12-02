import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useElectionReadiness } from '../hooks/useElectionReadiness';
import { apiClient } from '../../../../core/api/apiClient';

export function ElectionSetupPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useElectionReadiness();

  const loadElections = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const items = await apiClient.get<ReadonlyArray<{ id?: string; title?: string; status?: string; votingDate?: string }>>(
        '/governance/elections',
      );
      if (!Array.isArray(items)) return [];
      return items.map((item, idx) => ({
        id: item.id ?? `elec-${idx}`,
        title: item.title ?? 'Committee Election',
        subtitle: `Voting Date: ${item.votingDate ?? 'Scheduled'} • ID: ${item.id ?? idx}`,
        status: item.status ?? 'ACTIVE',
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Election & Quorum Setup"
      subtitle="Configure society managing committee election schedules, positions, and secret-ballot quorum thresholds."
      badgeLabel="E-VOTING SETUP"
      workflowCode="ELECTION"
      icon="checkbox-outline"
      accentColors={['#312E81', '#4F46E5']}
      fields={[
        { key: 'ballotType', label: 'Ballot Rule', options: ['ONE_UNIT_ONE_VOTE', 'SECRET_BALLOT', 'HYBRID_PROXY'], required: true },
        { key: 'title', label: 'Election Cycle Title', placeholder: 'e.g., 2026 Managing Committee Election', required: true },
        { key: 'positions', label: 'Open Positions (Comma Separated)', placeholder: 'President, Secretary, Treasurer', required: true },
        { key: 'votingDate', label: 'Voting Date (YYYY-MM-DD)', placeholder: '2026-12-20', required: true },
      ]}
      presets={[
        { label: 'Annual MC Election', values: { ballotType: 'SECRET_BALLOT', title: '2026-27 Managing Committee Election', positions: 'President, Secretary, Treasurer, 4 Members', votingDate: '2026-12-20' } },
        { label: 'Bye-Election Bye-Law', values: { ballotType: 'ONE_UNIT_ONE_VOTE', title: 'Treasurer Casual Vacancy Bye-Election', positions: 'Joint Treasurer', votingDate: '2026-12-12' } },
      ]}
      submitLabel="Publish Election Schedule"
      successTitle="Election Cycle Configured"
      recordsTitle="Active Society Elections"
      onLoadRecords={loadElections}
      onSubmit={async (values) => {
        const res = await apiClient.post<JsonValue>('/governance/elections', {
          title: values.title,
          ballotType: values.ballotType,
          positions: values.positions,
          votingDate: values.votingDate,
        });
        await submit({ id: values.title ?? 'election-setup' });
        return res;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
