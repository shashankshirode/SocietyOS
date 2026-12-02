import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useCreateParcelHandoverRequest } from '../hooks/useCreateParcelHandoverRequest';

export function ParcelHandoverRequestScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useCreateParcelHandoverRequest();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/parcel-handovers');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Parcel Handover Request Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Parcel Handover Request"
      subtitle="Manage and sync parcel handover request records directly with your live SocietyOS ledger."
      badgeLabel="COURIER DESK"
      workflowCode="PARCEL_HANDO"
      icon="cube-outline"
      accentColors={['#9A3412', '#F97316']}
      fields={[
        { key: 'courierCompany', label: 'Courier Partner', options: ['AMAZON', 'BLUEDART', 'DELHIVERY', 'BLINKIT'], required: true },
        { key: 'recipientFlat', label: 'Recipient Flat', placeholder: 'e.g., A-1204', required: true },
        { key: 'otpCode', label: 'Pickup OTP / Delivery Note', placeholder: 'e.g., 482910' }
      ]}
      submitLabel="Save Parcel Handover Request"
      successTitle="Parcel Handover Request Saved"
      recordsTitle="Recent Parcel Handover Request Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
