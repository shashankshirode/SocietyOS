import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useCreateMoveInRequest } from '../hooks/useCreateMoveInRequest';

export function MoveInRequestScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useCreateMoveInRequest();

  return (
    <WorkflowWorkspaceScreen
      title="Move In Request"
      subtitle="Manage and sync move in request records directly with your live SocietyOS ledger."
      badgeLabel="OCCUPANCY LIFECYCLE"
      workflowCode="MOVE_IN_REQU"
      icon="key-outline"
      accentColors={['#0369A1', '#06B6D4']}
      fields={[
        { key: 'transitionType', label: 'Transition Flow', options: ['MOVE_IN', 'MOVE_OUT', 'TENANT_CHANGE', 'ACCESS_ACTIVATION'], required: true },
        { key: 'flatNumber', label: 'Flat / Unit Number', placeholder: 'e.g., A-1204', required: true },
        { key: 'residentName', label: 'Incoming / Outgoing Resident', placeholder: 'Full legal name', required: true },
        { key: 'moveDate', label: 'Effective Date (YYYY-MM-DD)', defaultValue: '2026-12-01' }
      ]}
      submitLabel="Save Move In Request"
      successTitle="Move In Request Saved"
      recordsTitle="Recent Move In Request Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
