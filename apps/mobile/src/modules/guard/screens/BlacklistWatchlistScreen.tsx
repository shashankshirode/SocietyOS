import React from 'react';
import { apiClient } from '../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useBlacklistWatchlist } from '../hooks/useBlacklistWatchlist';

export function BlacklistWatchlistScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useBlacklistWatchlist();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/guard/gate-logs');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Blacklist Watchlist Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Blacklist Watchlist"
      subtitle="Manage and sync blacklist watchlist records directly with your live SocietyOS ledger."
      badgeLabel="GATE DESK"
      workflowCode="BLACKLIST_WA"
      icon="shield-outline"
      accentColors={['#0F766E', '#14B8A6']}
      fields={[
        { key: 'gateAction', label: 'Gate Channel', options: ['MAIN_GATE', 'SERVICE_GATE', 'BASEMENT_GATE'], required: true },
        { key: 'personName', label: 'Visitor / Driver / Vendor Name', placeholder: 'Full name', required: true },
        { key: 'flatNumber', label: 'Flat / Unit Number', placeholder: 'e.g., B-402', required: true },
        { key: 'vehicleOrPhone', label: 'Phone or Vehicle Plate', placeholder: 'e.g., +91 98200 12345 / MH-02-AB-1234' }
      ]}
      submitLabel="Save Blacklist Watchlist"
      successTitle="Blacklist Watchlist Saved"
      recordsTitle="Recent Blacklist Watchlist Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
