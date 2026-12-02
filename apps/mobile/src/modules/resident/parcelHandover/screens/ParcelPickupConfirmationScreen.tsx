import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useParcelPickupConfirmation } from '../hooks/useParcelPickupConfirmation';

export function ParcelPickupConfirmationScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useParcelPickupConfirmation();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/parcel-handovers');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Parcel Pickup Confirmation Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Parcel Pickup Confirmation"
      subtitle="Manage and sync parcel pickup confirmation records directly with your live SocietyOS ledger."
      badgeLabel="COURIER DESK"
      workflowCode="PARCEL_PICKU"
      icon="cube-outline"
      accentColors={['#9A3412', '#F97316']}
      fields={[
        { key: 'courierCompany', label: 'Courier Partner', options: ['AMAZON', 'BLUEDART', 'DELHIVERY', 'BLINKIT'], required: true },
        { key: 'recipientFlat', label: 'Recipient Flat', placeholder: 'e.g., A-1204', required: true },
        { key: 'otpCode', label: 'Pickup OTP / Delivery Note', placeholder: 'e.g., 482910' }
      ]}
      submitLabel="Save Parcel Pickup Confirmation"
      successTitle="Parcel Pickup Confirmation Saved"
      recordsTitle="Recent Parcel Pickup Confirmation Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
