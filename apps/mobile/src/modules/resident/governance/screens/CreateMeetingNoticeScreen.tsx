import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useCreateMeetingNotice } from '../hooks/useCreateMeetingNotice';

export function CreateMeetingNoticeScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useCreateMeetingNotice();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/governance/meetings');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Create Meeting Notice Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Create Meeting Notice"
      subtitle="Manage and sync create meeting notice records directly with your live SocietyOS ledger."
      badgeLabel="COMMITTEE GOVERNANCE"
      workflowCode="CREATE_MEETI"
      icon="ribbon-outline"
      accentColors={['#5B21B6', '#8B5CF6']}
      fields={[
        { key: 'governanceType', label: 'Governance Item', options: ['RESOLUTION', 'POLL', 'AGM_MEETING', 'VOTING_ELIGIBILITY'], required: true },
        { key: 'title', label: 'Agenda / Candidate / Poll Title', placeholder: 'e.g., Approve solar AMC & parking bye-law amendment', required: true },
        { key: 'description', label: 'Official Summary / Quorum Note', placeholder: 'Enter motion text, eligibility check, or minutes...', multiline: true, required: true }
      ]}
      submitLabel="Save Create Meeting Notice"
      successTitle="Create Meeting Notice Saved"
      recordsTitle="Recent Create Meeting Notice Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
