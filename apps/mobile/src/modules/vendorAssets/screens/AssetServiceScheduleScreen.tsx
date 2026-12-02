import React from 'react';
import { apiClient } from '../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useAssetServiceSchedule } from '../hooks/useAssetServiceSchedule';

export function AssetServiceScheduleScreen({ navigation }: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const { submit } = useAssetServiceSchedule();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/vendor-ops/vendors');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Asset Service Schedule Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Asset Service Schedule"
      subtitle="Manage and sync asset service schedule records directly with your live SocietyOS ledger."
      badgeLabel="ASSET & VENDOR"
      workflowCode="ASSET_SERVIC"
      icon="construct-outline"
      accentColors={['#1E40AF', '#3B82F6']}
      fields={[
        { key: 'category', label: 'Asset / Vendor Scope', options: ['ELEVATOR_AMC', 'DG_SET', 'FIRE_SAFETY', 'HOUSEKEEPING', 'SECURITY'], required: true },
        { key: 'entityName', label: 'Vendor or Asset Name', placeholder: 'e.g., Schindler Lift #2 / Apex Facility Services', required: true },
        { key: 'referenceCode', label: 'Contract / Serial / Asset ID', placeholder: 'e.g., AMC-2026-09' },
        { key: 'notes', label: 'Action / SLA Remarks', placeholder: 'Record schedule, score, or issue/return notes...', multiline: true }
      ]}
      submitLabel="Save Asset Service Schedule"
      successTitle="Asset Service Schedule Saved"
      recordsTitle="Recent Asset Service Schedule Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
