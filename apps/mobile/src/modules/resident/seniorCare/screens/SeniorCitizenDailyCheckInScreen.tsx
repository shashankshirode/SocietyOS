import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useSeniorDailyCheckIn } from '../../emergency/hooks/useSeniorDailyCheckIn';

export function SeniorCitizenDailyCheckInScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useSeniorDailyCheckIn();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/emergency');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Senior Citizen Daily Check In Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Senior Citizen Daily Check In"
      subtitle="Manage and sync senior citizen daily check in records directly with your live SocietyOS ledger."
      badgeLabel="SENIOR WELLNESS"
      workflowCode="SENIOR_CITIZ"
      icon="heart-outline"
      accentColors={['#BE123C', '#F43F5E']}
      fields={[
        { key: 'wellnessStatus', label: 'Daily Check-In Status', options: ['ALL_WELL', 'NEEDS_GROCERY_HELP', 'NURSE_CALL_REQUESTED', 'FAMILY_CALLBACK'], required: true },
        { key: 'unitLabel', label: 'Senior Citizen Flat', defaultValue: 'A-402', required: true },
        { key: 'notes', label: 'Caregiver / Welfare Note', placeholder: 'Vitals checked; medicine delivery confirmed' }
      ]}
      submitLabel="Save Senior Citizen Daily Check In"
      successTitle="Senior Citizen Daily Check In Saved"
      recordsTitle="Recent Senior Citizen Daily Check In Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
