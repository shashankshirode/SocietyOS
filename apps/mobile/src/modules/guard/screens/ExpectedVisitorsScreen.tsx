import React from 'react';
import { apiClient } from '../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useExpectedVisitors } from '../hooks/useExpectedVisitors';

export function ExpectedVisitorsScreen() {
  const { submit } = useExpectedVisitors();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/guard/gate-logs');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Expected Visitors Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Expected Visitors"
      subtitle="Manage and sync expected visitors records directly with your live SocietyOS ledger."
      badgeLabel="GATE DESK"
      workflowCode="EXPECTED_VIS"
      icon="shield-outline"
      accentColors={['#0F766E', '#14B8A6']}
      fields={[
        { key: 'gateAction', label: 'Gate Channel', options: ['MAIN_GATE', 'SERVICE_GATE', 'BASEMENT_GATE'], required: true },
        { key: 'personName', label: 'Visitor / Driver / Vendor Name', placeholder: 'Full name', required: true },
        { key: 'flatNumber', label: 'Flat / Unit Number', placeholder: 'e.g., B-402', required: true },
        { key: 'vehicleOrPhone', label: 'Phone or Vehicle Plate', placeholder: 'e.g., +91 98200 12345 / MH-02-AB-1234' }
      ]}
      submitLabel="Save Expected Visitors"
      successTitle="Expected Visitors Saved"
      recordsTitle="Recent Expected Visitors Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      
    />
  );
}
