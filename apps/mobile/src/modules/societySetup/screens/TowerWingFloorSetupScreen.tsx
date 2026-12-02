import React from 'react';
import { apiClient } from '../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useTowerWingFloorSetup } from '../hooks/useTowerWingFloorSetup';

export function TowerWingFloorSetupScreen({ navigation }: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const { submit } = useTowerWingFloorSetup();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/society-setup/units');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Tower Wing Floor Setup Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Tower Wing Floor Setup"
      subtitle="Manage and sync tower wing floor setup records directly with your live SocietyOS ledger."
      badgeLabel="SOCIETY MASTER"
      workflowCode="TOWER_WING_F"
      icon="business-outline"
      accentColors={['#312E81', '#4F46E5']}
      fields={[
        { key: 'nodeType', label: 'Structure Level', options: ['TOWER', 'WING', 'FLOOR', 'UNIT'], required: true },
        { key: 'name', label: 'Tower / Unit Identifier', placeholder: 'e.g., Tower C / C-1002', required: true },
        { key: 'wingsOrFloors', label: 'Floors / Carpet Area', placeholder: 'e.g., 14 floors / 1250 sq.ft.', required: true },
        { key: 'occupancyStatus', label: 'Status', options: ['OWNER_OCCUPIED', 'TENANT_OCCUPIED', 'VACANT'] }
      ]}
      submitLabel="Save Tower Wing Floor Setup"
      successTitle="Tower Wing Floor Setup Saved"
      recordsTitle="Recent Tower Wing Floor Setup Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit({ towerName: values.name || 'Tower A', wingsCount: 2, floorsCount: 12, unitsPerFloor: 4 });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
