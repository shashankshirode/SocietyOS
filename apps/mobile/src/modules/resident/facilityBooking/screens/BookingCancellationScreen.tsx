import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useCancelFacilityBooking } from '../hooks/useCancelFacilityBooking';

export function BookingCancellationScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useCancelFacilityBooking();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/facilities');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Booking Cancellation Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Booking Cancellation"
      subtitle="Manage and sync booking cancellation records directly with your live SocietyOS ledger."
      badgeLabel="AMENITY OPS"
      workflowCode="BOOKING_CANC"
      icon="calendar-outline"
      accentColors={['#1D4ED8', '#0EA5E9']}
      fields={[
        { key: 'facilityName', label: 'Amenity', options: ['CLUBHOUSE', 'TENNIS_COURT', 'SWIMMING_POOL', 'BANQUET_HALL'], required: true },
        { key: 'bookingId', label: 'Booking / Slot ID', placeholder: 'e.g., booking-201', required: true },
        { key: 'date', label: 'Target Date (YYYY-MM-DD)', defaultValue: '2026-12-05', required: true },
        { key: 'reason', label: 'Approval / Slot Reason', placeholder: 'Member verification / schedule adjustment...' }
      ]}
      submitLabel="Save Booking Cancellation"
      successTitle="Booking Cancellation Saved"
      recordsTitle="Recent Booking Cancellation Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
