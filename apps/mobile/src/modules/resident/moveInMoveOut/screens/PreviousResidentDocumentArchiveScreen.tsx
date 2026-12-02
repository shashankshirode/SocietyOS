import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { usePreviousResidentDocumentArchive } from '../hooks/usePreviousResidentDocumentArchive';

export function PreviousResidentDocumentArchiveScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = usePreviousResidentDocumentArchive();

  return (
    <WorkflowWorkspaceScreen
      title="Previous Resident Document Archive"
      subtitle="Manage and sync previous resident document archive records directly with your live SocietyOS ledger."
      badgeLabel="OCCUPANCY LIFECYCLE"
      workflowCode="PREVIOUS_RES"
      icon="key-outline"
      accentColors={['#0369A1', '#06B6D4']}
      fields={[
        { key: 'transitionType', label: 'Transition Flow', options: ['MOVE_IN', 'MOVE_OUT', 'TENANT_CHANGE', 'ACCESS_ACTIVATION'], required: true },
        { key: 'flatNumber', label: 'Flat / Unit Number', placeholder: 'e.g., A-1204', required: true },
        { key: 'residentName', label: 'Incoming / Outgoing Resident', placeholder: 'Full legal name', required: true },
        { key: 'moveDate', label: 'Effective Date (YYYY-MM-DD)', defaultValue: '2026-12-01' }
      ]}
      submitLabel="Save Previous Resident Document Archive"
      successTitle="Previous Resident Document Archive Saved"
      recordsTitle="Recent Previous Resident Document Archive Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
