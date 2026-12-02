import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useResidentApprovals } from '../hooks/useResidentApprovals';

export function ResidentApprovalQueueScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useResidentApprovals();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/admin/approvals');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Resident Approval Queue Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Resident Approval Queue"
      subtitle="Manage and sync resident approval queue records directly with your live SocietyOS ledger."
      badgeLabel="MEMBER REGISTRY"
      workflowCode="RESIDENT_APP"
      icon="person-outline"
      accentColors={['#4338CA', '#6366F1']}
      fields={[
        { key: 'profileRole', label: 'Member Category', options: ['OWNER', 'TENANT', 'FAMILY_MEMBER', 'KYC_VERIFIED'], required: true },
        { key: 'fullName', label: 'Resident Legal Name', placeholder: 'Enter full name', required: true },
        { key: 'unitLabel', label: 'Flat / Unit Number', placeholder: 'e.g., A-1204', required: true },
        { key: 'notes', label: 'Verification / KYC Note', placeholder: 'Aadhaar/Agreement checked & approved' }
      ]}
      submitLabel="Save Resident Approval Queue"
      successTitle="Resident Approval Queue Saved"
      recordsTitle="Recent Resident Approval Queue Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
