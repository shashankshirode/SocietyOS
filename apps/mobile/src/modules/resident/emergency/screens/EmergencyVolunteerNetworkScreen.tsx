import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useEmergencyVolunteers } from '../hooks/useEmergencyVolunteers';

export function EmergencyVolunteerNetworkScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useEmergencyVolunteers();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/emergency');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Emergency Volunteer Network Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Emergency Volunteer Network"
      subtitle="Manage and sync emergency volunteer network records directly with your live SocietyOS ledger."
      badgeLabel="EMERGENCY COMMAND"
      workflowCode="EMERGENCY_VO"
      icon="warning-outline"
      accentColors={['#9F1239', '#E11D48']}
      fields={[
        { key: 'incidentType', label: 'Alert Severity / Type', options: ['FIRE', 'MEDICAL', 'LIFT_TRAP', 'SECURITY_BREACH'], required: true },
        { key: 'location', label: 'Tower / Flat / Zone', placeholder: 'e.g., Tower A, 12th Floor / Lobby', required: true },
        { key: 'responderNote', label: 'Responder Action / Dispatch Note', placeholder: 'Dispatch fire marshal, ambulance or volunteer team...', multiline: true }
      ]}
      submitLabel="Save Emergency Volunteer Network"
      successTitle="Emergency Volunteer Network Saved"
      recordsTitle="Recent Emergency Volunteer Network Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
