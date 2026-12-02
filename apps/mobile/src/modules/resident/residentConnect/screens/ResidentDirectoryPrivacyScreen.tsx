import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useResidentDirectoryPrivacy } from '../hooks/useResidentDirectoryPrivacy';

export function ResidentDirectoryPrivacyScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useResidentDirectoryPrivacy();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/connect/first-contact-requests');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Resident Directory Privacy Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Resident Directory Privacy"
      subtitle="Manage and sync resident directory privacy records directly with your live SocietyOS ledger."
      badgeLabel="NEIGHBOUR CONNECT"
      workflowCode="RESIDENT_DIR"
      icon="chatbubbles-outline"
      accentColors={['#047857', '#10B981']}
      fields={[
        { key: 'channelType', label: 'Connect Channel', options: ['DIRECT_REQUEST', 'GROUP_CHAT', 'DEPARTMENT_DESK', 'PRIVACY_CONTROLS'], required: true },
        { key: 'targetUnit', label: 'Target Flat / Department', placeholder: 'e.g., B-704 / Estate Office', required: true },
        { key: 'message', label: 'Message / Privacy Setting', placeholder: 'Enter greeting, query, or privacy rule...', multiline: true, required: true }
      ]}
      submitLabel="Save Resident Directory Privacy"
      successTitle="Resident Directory Privacy Saved"
      recordsTitle="Recent Resident Directory Privacy Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
