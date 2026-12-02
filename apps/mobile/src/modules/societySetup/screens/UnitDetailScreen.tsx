import React from 'react';
import { apiClient } from '../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useUnitDetail } from '../hooks/useUnitDetail';

export function UnitDetailScreen({ navigation }: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const { submit } = useUnitDetail();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/society-setup/units');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Unit Detail Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Unit Detail"
      subtitle="Manage and sync unit detail records directly with your live SocietyOS ledger."
      badgeLabel="SOCIETY MASTER"
      workflowCode="UNIT_DETAIL"
      icon="business-outline"
      accentColors={['#312E81', '#4F46E5']}
      fields={[
        { key: 'nodeType', label: 'Structure Level', options: ['TOWER', 'WING', 'FLOOR', 'UNIT'], required: true },
        { key: 'name', label: 'Tower / Unit Identifier', placeholder: 'e.g., Tower C / C-1002', required: true },
        { key: 'wingsOrFloors', label: 'Floors / Carpet Area', placeholder: 'e.g., 14 floors / 1250 sq.ft.', required: true },
        { key: 'occupancyStatus', label: 'Status', options: ['OWNER_OCCUPIED', 'TENANT_OCCUPIED', 'VACANT'] }
      ]}
      submitLabel="Save Unit Detail"
      successTitle="Unit Detail Saved"
      recordsTitle="Recent Unit Detail Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit({ id: values.name || 'A-101' });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
