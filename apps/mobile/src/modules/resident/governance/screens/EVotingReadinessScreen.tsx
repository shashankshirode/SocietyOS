import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useElectionReadiness } from '../hooks/useElectionReadiness';

export function EVotingReadinessScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useElectionReadiness();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/governance/meetings');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'E Voting Readiness Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="E Voting Readiness"
      subtitle="Manage and sync e voting readiness records directly with your live SocietyOS ledger."
      badgeLabel="COMMITTEE GOVERNANCE"
      workflowCode="E_VOTING_REA"
      icon="ribbon-outline"
      accentColors={['#5B21B6', '#8B5CF6']}
      fields={[
        { key: 'governanceType', label: 'Governance Item', options: ['RESOLUTION', 'POLL', 'AGM_MEETING', 'VOTING_ELIGIBILITY'], required: true },
        { key: 'title', label: 'Agenda / Candidate / Poll Title', placeholder: 'e.g., Approve solar AMC & parking bye-law amendment', required: true },
        { key: 'description', label: 'Official Summary / Quorum Note', placeholder: 'Enter motion text, eligibility check, or minutes...', multiline: true, required: true }
      ]}
      submitLabel="Save E Voting Readiness"
      successTitle="E Voting Readiness Saved"
      recordsTitle="Recent E Voting Readiness Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
