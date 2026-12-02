import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useAccessActivationRevocation } from '../hooks/useAccessActivationRevocation';

export function AccessActivationRevocationScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useAccessActivationRevocation();

  return (
    <WorkflowWorkspaceScreen
      title="Access Activation Revocation"
      subtitle="Manage and sync access activation revocation records directly with your live SocietyOS ledger."
      badgeLabel="OCCUPANCY LIFECYCLE"
      workflowCode="ACCESS_ACTIV"
      icon="key-outline"
      accentColors={['#0369A1', '#06B6D4']}
      fields={[
        { key: 'transitionType', label: 'Transition Flow', options: ['MOVE_IN', 'MOVE_OUT', 'TENANT_CHANGE', 'ACCESS_ACTIVATION'], required: true },
        { key: 'flatNumber', label: 'Flat / Unit Number', placeholder: 'e.g., A-1204', required: true },
        { key: 'residentName', label: 'Incoming / Outgoing Resident', placeholder: 'Full legal name', required: true },
        { key: 'moveDate', label: 'Effective Date (YYYY-MM-DD)', defaultValue: '2026-12-01' }
      ]}
      submitLabel="Save Access Activation Revocation"
      successTitle="Access Activation Revocation Saved"
      recordsTitle="Recent Access Activation Revocation Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
