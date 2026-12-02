import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useResolutionProposal } from '../hooks/useResolutionProposal';

export function ResolutionProposalScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useResolutionProposal();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/inter-flat-issues');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Resolution Proposal Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Resolution Proposal"
      subtitle="Manage and sync resolution proposal records directly with your live SocietyOS ledger."
      badgeLabel="NEIGHBOUR MEDIATION"
      workflowCode="RESOLUTION_P"
      icon="people-circle-outline"
      accentColors={['#B45309', '#F59E0B']}
      fields={[
        { key: 'issueType', label: 'Issue Category', options: ['WATER_LEAKAGE', 'NOISE', 'PARKING', 'PET_NUISANCE', 'RENOVATION'], required: true },
        { key: 'involvedFlat', label: 'Involved Flat / Reference ID', placeholder: 'e.g., A-1304 / issue-101', required: true },
        { key: 'description', label: 'Observation & Mediation Details', placeholder: 'Describe observed issue, mediation assignment, or closure proof...', multiline: true, required: true }
      ]}
      submitLabel="Save Resolution Proposal"
      successTitle="Resolution Proposal Saved"
      recordsTitle="Recent Resolution Proposal Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
