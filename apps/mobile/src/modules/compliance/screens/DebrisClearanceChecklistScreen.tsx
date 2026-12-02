import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useDebrisClearanceChecklist } from '../hooks/useDebrisClearanceChecklist';

export function DebrisClearanceChecklistScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useDebrisClearanceChecklist();

  return (
    <WorkflowWorkspaceScreen
      title="Debris Clearance Checklist"
      subtitle="Manage and sync debris clearance checklist records directly with your live SocietyOS ledger."
      badgeLabel="COMPLIANCE OPS"
      workflowCode="DEBRIS_CLEAR"
      icon="shield-checkmark-outline"
      accentColors={['#991B1B', '#DC2626']}
      fields={[
        { key: 'category', label: 'Compliance Type', options: ['CONTRACTOR_PASS', 'RENOVATION', 'DEBRIS_CLEARANCE', 'RULE_AUDIT'], required: true },
        { key: 'unitLabel', label: 'Flat / Unit', placeholder: 'e.g., A-1204', required: true },
        { key: 'vendorOrParty', label: 'Contractor / Party Name', placeholder: 'Full name or company', required: true },
        { key: 'notes', label: 'Inspection / Permit Notes', placeholder: 'Enter checklist verification or conditions...', multiline: true }
      ]}
      submitLabel="Save Debris Clearance Checklist"
      successTitle="Debris Clearance Checklist Saved"
      recordsTitle="Recent Debris Clearance Checklist Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
