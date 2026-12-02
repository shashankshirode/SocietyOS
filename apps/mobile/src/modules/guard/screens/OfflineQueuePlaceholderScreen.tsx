import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useOfflineGateQueue } from '../hooks/useOfflineGateQueue';
import { GuardApiSource } from '../data/guard.apiSource';
import { gateRepository } from '../data/gate.repository';

const guardApi = new GuardApiSource();

export function OfflineQueuePlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useOfflineGateQueue();

  const loadQueuedEntries = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    const res = await gateRepository.offlineQueue();
    if (!res.ok) return [];
    return res.data.map((item) => ({
      id: item.id,
      title: `${item.personName} (${item.flatNumber})`,
      subtitle: `${item.entryType} • ${item.createdTime}`,
      status: item.syncStatus,
    }));
  }, []);

  const handleCaptureOffline = async (values: Record<string, string>) => {
    const clientEventId = `offline-${Date.now()}`;
    await guardApi.syncOfflineBatch([
      {
        clientEventId,
        personName: values.personName ?? 'Walk-in Visitor',
        unitLabel: values.flatNumber ?? 'A-101',
        actionType: values.entryType ?? 'VISITOR',
        createdAtClient: new Date().toISOString(),
      },
    ]);
    return submit({
      id: clientEventId,
      personName: values.personName ?? '',
      flatNumber: values.flatNumber ?? '',
      entryType: values.entryType ?? 'VISITOR',
      notes: values.notes ?? '',
    });
  };

  return (
    <WorkflowWorkspaceScreen
      title="Offline Gate Sync Queue"
      subtitle="Capture gate entries during internet outages and sync automatically once connectivity returns."
      badgeLabel="OFFLINE RESILIENCE"
      workflowCode="GATE_SYNC"
      icon="cloud-offline-outline"
      accentColors={['#0F766E', '#14B8A6']}
      fields={[
        { key: 'entryType', label: 'Entry Category', options: ['VISITOR', 'DELIVERY', 'CAB', 'VENDOR', 'STAFF'], required: true },
        { key: 'personName', label: 'Person / Courier Name', placeholder: 'e.g., Ramesh Kumar / Swiggy', required: true },
        { key: 'flatNumber', label: 'Flat / Unit Number', placeholder: 'e.g., A-1204', required: true },
        { key: 'notes', label: 'Vehicle / Gate Note', placeholder: 'Optional vehicle no. or badge note' },
      ]}
      presets={[
        { label: 'Delivery Drop', values: { entryType: 'DELIVERY', personName: 'BlueDart Express', flatNumber: 'A-1204', notes: 'Parcel at Main Gate' } },
        { label: 'Cab Pickup', values: { entryType: 'CAB', personName: 'Uber Cab MH-02', flatNumber: 'B-402', notes: 'Main Lobby Pickup' } },
      ]}
      submitLabel="Queue & Sync Gate Entry"
      successTitle="Gate Entry Queued & Synced"
      recordsTitle="Queued & Synced Gate Logs"
      onLoadRecords={loadQueuedEntries}
      onSubmit={handleCaptureOffline}
      onBack={() => navigation.goBack()}
    />
  );
}
