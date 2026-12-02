import React from 'react';
import { apiClient } from '../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useSocietyHierarchy } from '../hooks/useSocietyHierarchy';

export function SocietyHierarchyScreen({ navigation }: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const { submit } = useSocietyHierarchy();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/society-setup/units');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Society Hierarchy Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Society Hierarchy"
      subtitle="Manage and sync society hierarchy records directly with your live SocietyOS ledger."
      badgeLabel="SOCIETY MASTER"
      workflowCode="SOCIETY_HIER"
      icon="business-outline"
      accentColors={['#312E81', '#4F46E5']}
      fields={[
        { key: 'nodeType', label: 'Structure Level', options: ['TOWER', 'WING', 'FLOOR', 'UNIT'], required: true },
        { key: 'name', label: 'Tower / Unit Identifier', placeholder: 'e.g., Tower C / C-1002', required: true },
        { key: 'wingsOrFloors', label: 'Floors / Carpet Area', placeholder: 'e.g., 14 floors / 1250 sq.ft.', required: true },
        { key: 'occupancyStatus', label: 'Status', options: ['OWNER_OCCUPIED', 'TENANT_OCCUPIED', 'VACANT'] }
      ]}
      submitLabel="Save Society Hierarchy"
      successTitle="Society Hierarchy Saved"
      recordsTitle="Recent Society Hierarchy Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
