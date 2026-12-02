import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useDocumentsByCategory } from '../hooks/useDocumentsByCategory';

export function ComplianceDocumentsScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useDocumentsByCategory();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/documents');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Compliance Documents Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Compliance Documents"
      subtitle="Manage and sync compliance documents records directly with your live SocietyOS ledger."
      badgeLabel="SOCIETY VAULT"
      workflowCode="COMPLIANCE_D"
      icon="document-text-outline"
      accentColors={['#1E3A8A', '#2563EB']}
      fields={[
        { key: 'category', label: 'Vault Category', options: ['COMPLIANCE', 'BYE_LAWS', 'VENDOR_KYC', 'STAFF_RECORDS'], required: true },
        { key: 'documentTitle', label: 'Document Reference / File', placeholder: 'e.g., Fire_NOC_2026.pdf', required: true },
        { key: 'reason', label: 'Access / Audit Purpose', placeholder: 'Annual audit / statutory review...' }
      ]}
      submitLabel="Save Compliance Documents"
      successTitle="Compliance Documents Saved"
      recordsTitle="Recent Compliance Documents Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
