import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useCreateNotice } from '../hooks/useCreateNotice';

export function CreateNoticeScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useCreateNotice();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/notices');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Create Notice Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Create Notice"
      subtitle="Manage and sync create notice records directly with your live SocietyOS ledger."
      badgeLabel="OFFICIAL CIRCULARS"
      workflowCode="CREATE_NOTIC"
      icon="megaphone-outline"
      accentColors={['#1E293B', '#475569']}
      fields={[
        { key: 'audience', label: 'Target Audience', options: ['ALL_RESIDENTS', 'OWNERS_ONLY', 'TOWER_A', 'COMMITTEE'], required: true },
        { key: 'title', label: 'Circular / Notice Headline', placeholder: 'e.g., Annual Fire Drill & Tank Cleaning Schedule', required: true },
        { key: 'body', label: 'Circular Content & Publish Note', placeholder: 'Draft announcement body...', multiline: true, required: true }
      ]}
      submitLabel="Save Create Notice"
      successTitle="Create Notice Saved"
      recordsTitle="Recent Create Notice Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit({ noticeId: values.title || 'notice-draft', homeContextId: values.audience || 'ALL_RESIDENTS' });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
