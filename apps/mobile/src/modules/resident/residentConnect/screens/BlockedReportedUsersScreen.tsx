import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useBlockedReportedUsers } from '../hooks/useBlockedReportedUsers';

export function BlockedReportedUsersScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useBlockedReportedUsers();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/connect/first-contact-requests');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Blocked Reported Users Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Blocked Reported Users"
      subtitle="Manage and sync blocked reported users records directly with your live SocietyOS ledger."
      badgeLabel="NEIGHBOUR CONNECT"
      workflowCode="BLOCKED_REPO"
      icon="chatbubbles-outline"
      accentColors={['#047857', '#10B981']}
      fields={[
        { key: 'channelType', label: 'Connect Channel', options: ['DIRECT_REQUEST', 'GROUP_CHAT', 'DEPARTMENT_DESK', 'PRIVACY_CONTROLS'], required: true },
        { key: 'targetUnit', label: 'Target Flat / Department', placeholder: 'e.g., B-704 / Estate Office', required: true },
        { key: 'message', label: 'Message / Privacy Setting', placeholder: 'Enter greeting, query, or privacy rule...', multiline: true, required: true }
      ]}
      submitLabel="Save Blocked Reported Users"
      successTitle="Blocked Reported Users Saved"
      recordsTitle="Recent Blocked Reported Users Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
