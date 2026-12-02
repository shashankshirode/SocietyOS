import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useMediationAssignment } from '../hooks/useMediationAssignment';

export function MediationAssignmentScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useMediationAssignment();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/inter-flat-issues');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Mediation Assignment Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Mediation Assignment"
      subtitle="Manage and sync mediation assignment records directly with your live SocietyOS ledger."
      badgeLabel="NEIGHBOUR MEDIATION"
      workflowCode="MEDIATION_AS"
      icon="people-circle-outline"
      accentColors={['#B45309', '#F59E0B']}
      fields={[
        { key: 'issueType', label: 'Issue Category', options: ['WATER_LEAKAGE', 'NOISE', 'PARKING', 'PET_NUISANCE', 'RENOVATION'], required: true },
        { key: 'involvedFlat', label: 'Involved Flat / Reference ID', placeholder: 'e.g., A-1304 / issue-101', required: true },
        { key: 'description', label: 'Observation & Mediation Details', placeholder: 'Describe observed issue, mediation assignment, or closure proof...', multiline: true, required: true }
      ]}
      submitLabel="Save Mediation Assignment"
      successTitle="Mediation Assignment Saved"
      recordsTitle="Recent Mediation Assignment Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit({ mediationId: values.involvedFlat || 'med-101', mediatorName: values.description || 'Committee Ombudsman' });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
