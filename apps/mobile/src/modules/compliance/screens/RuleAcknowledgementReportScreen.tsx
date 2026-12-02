import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { useRuleAcknowledgementReport } from '../hooks/useRuleAcknowledgementReport';

export function RuleAcknowledgementReportScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useRuleAcknowledgementReport();

  return (
    <WorkflowWorkspaceScreen
      title="Rule Acknowledgement Report"
      subtitle="Manage and sync rule acknowledgement report records directly with your live SocietyOS ledger."
      badgeLabel="COMPLIANCE OPS"
      workflowCode="RULE_ACKNOWL"
      icon="shield-checkmark-outline"
      accentColors={['#991B1B', '#DC2626']}
      fields={[
        { key: 'category', label: 'Compliance Type', options: ['CONTRACTOR_PASS', 'RENOVATION', 'DEBRIS_CLEARANCE', 'RULE_AUDIT'], required: true },
        { key: 'unitLabel', label: 'Flat / Unit', placeholder: 'e.g., A-1204', required: true },
        { key: 'vendorOrParty', label: 'Contractor / Party Name', placeholder: 'Full name or company', required: true },
        { key: 'notes', label: 'Inspection / Permit Notes', placeholder: 'Enter checklist verification or conditions...', multiline: true }
      ]}
      submitLabel="Save Rule Acknowledgement Report"
      successTitle="Rule Acknowledgement Report Saved"
      recordsTitle="Recent Rule Acknowledgement Report Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
