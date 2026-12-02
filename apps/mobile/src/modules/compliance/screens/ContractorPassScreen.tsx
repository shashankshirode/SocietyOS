import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useContractorPass } from '../hooks/useContractorPass';

export function ContractorPassScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useContractorPass();

  return (
    <WorkflowWorkspaceScreen
      title="Contractor Pass"
      subtitle="Manage and sync contractor pass records directly with your live SocietyOS ledger."
      badgeLabel="COMPLIANCE OPS"
      workflowCode="CONTRACTOR_P"
      icon="shield-checkmark-outline"
      accentColors={['#991B1B', '#DC2626']}
      fields={[
        { key: 'category', label: 'Compliance Type', options: ['CONTRACTOR_PASS', 'RENOVATION', 'DEBRIS_CLEARANCE', 'RULE_AUDIT'], required: true },
        { key: 'unitLabel', label: 'Flat / Unit', placeholder: 'e.g., A-1204', required: true },
        { key: 'vendorOrParty', label: 'Contractor / Party Name', placeholder: 'Full name or company', required: true },
        { key: 'notes', label: 'Inspection / Permit Notes', placeholder: 'Enter checklist verification or conditions...', multiline: true }
      ]}
      submitLabel="Save Contractor Pass"
      successTitle="Contractor Pass Saved"
      recordsTitle="Recent Contractor Pass Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
