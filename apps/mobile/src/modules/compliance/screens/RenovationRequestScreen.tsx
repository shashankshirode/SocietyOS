import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useCreateRenovationRequest } from '../hooks/useCreateRenovationRequest';

export function RenovationRequestScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useCreateRenovationRequest();

  return (
    <WorkflowWorkspaceScreen
      title="Renovation Request"
      subtitle="Manage and sync renovation request records directly with your live SocietyOS ledger."
      badgeLabel="COMPLIANCE OPS"
      workflowCode="RENOVATION_R"
      icon="shield-checkmark-outline"
      accentColors={['#991B1B', '#DC2626']}
      fields={[
        { key: 'category', label: 'Compliance Type', options: ['CONTRACTOR_PASS', 'RENOVATION', 'DEBRIS_CLEARANCE', 'RULE_AUDIT'], required: true },
        { key: 'unitLabel', label: 'Flat / Unit', placeholder: 'e.g., A-1204', required: true },
        { key: 'vendorOrParty', label: 'Contractor / Party Name', placeholder: 'Full name or company', required: true },
        { key: 'notes', label: 'Inspection / Permit Notes', placeholder: 'Enter checklist verification or conditions...', multiline: true }
      ]}
      submitLabel="Save Renovation Request"
      successTitle="Renovation Request Saved"
      recordsTitle="Recent Renovation Request Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
