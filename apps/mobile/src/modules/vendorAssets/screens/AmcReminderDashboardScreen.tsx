import React from 'react';
import { apiClient } from '../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useAmcReminders } from '../hooks/useAmcReminders';

export function AmcReminderDashboardScreen({ navigation }: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const { submit } = useAmcReminders();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/vendor-ops/vendors');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Amc Reminder Dashboard Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Amc Reminder Dashboard"
      subtitle="Manage and sync amc reminder dashboard records directly with your live SocietyOS ledger."
      badgeLabel="ASSET & VENDOR"
      workflowCode="AMC_REMINDER"
      icon="construct-outline"
      accentColors={['#1E40AF', '#3B82F6']}
      fields={[
        { key: 'category', label: 'Asset / Vendor Scope', options: ['ELEVATOR_AMC', 'DG_SET', 'FIRE_SAFETY', 'HOUSEKEEPING', 'SECURITY'], required: true },
        { key: 'entityName', label: 'Vendor or Asset Name', placeholder: 'e.g., Schindler Lift #2 / Apex Facility Services', required: true },
        { key: 'referenceCode', label: 'Contract / Serial / Asset ID', placeholder: 'e.g., AMC-2026-09' },
        { key: 'notes', label: 'Action / SLA Remarks', placeholder: 'Record schedule, score, or issue/return notes...', multiline: true }
      ]}
      submitLabel="Save Amc Reminder Dashboard"
      successTitle="Amc Reminder Dashboard Saved"
      recordsTitle="Recent Amc Reminder Dashboard Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
