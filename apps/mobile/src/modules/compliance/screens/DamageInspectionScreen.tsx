import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useDamageInspection } from '../hooks/useDamageInspection';

export function DamageInspectionScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useDamageInspection();

  return (
    <WorkflowWorkspaceScreen
      title="Damage Inspection"
      subtitle="Manage and sync damage inspection records directly with your live SocietyOS ledger."
      badgeLabel="COMPLIANCE OPS"
      workflowCode="DAMAGE_INSPE"
      icon="shield-checkmark-outline"
      accentColors={['#991B1B', '#DC2626']}
      fields={[
        { key: 'category', label: 'Compliance Type', options: ['CONTRACTOR_PASS', 'RENOVATION', 'DEBRIS_CLEARANCE', 'RULE_AUDIT'], required: true },
        { key: 'unitLabel', label: 'Flat / Unit', placeholder: 'e.g., A-1204', required: true },
        { key: 'vendorOrParty', label: 'Contractor / Party Name', placeholder: 'Full name or company', required: true },
        { key: 'notes', label: 'Inspection / Permit Notes', placeholder: 'Enter checklist verification or conditions...', multiline: true }
      ]}
      submitLabel="Save Damage Inspection"
      successTitle="Damage Inspection Saved"
      recordsTitle="Recent Damage Inspection Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
