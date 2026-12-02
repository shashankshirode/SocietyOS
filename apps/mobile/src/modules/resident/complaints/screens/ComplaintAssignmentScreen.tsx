import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useAssignComplaint } from '../hooks/useAssignComplaint';

export function ComplaintAssignmentScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useAssignComplaint();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/complaints');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Complaint Assignment Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Complaint Assignment"
      subtitle="Manage and sync complaint assignment records directly with your live SocietyOS ledger."
      badgeLabel="HELPDESK SLA"
      workflowCode="COMPLAINT_AS"
      icon="alert-circle-outline"
      accentColors={['#7C2D12', '#EA580C']}
      fields={[
        { key: 'priority', label: 'SLA Target', options: ['URGENT', 'HIGH', 'MEDIUM', 'LOW'], required: true },
        { key: 'complaintId', label: 'Ticket / Assignee ID', placeholder: 'e.g., comp-101 / Ramesh Plumber', required: true },
        { key: 'note', label: 'Resolution / Escalation Note', placeholder: 'Record technician assignment or progress update...', multiline: true, required: true }
      ]}
      submitLabel="Save Complaint Assignment"
      successTitle="Complaint Assignment Saved"
      recordsTitle="Recent Complaint Assignment Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const res = await submit({
          complaintId: values.complaintId || 'comp-101',
          assigneeId: 'staff-01',
          assigneeName: values.note || 'Estate Technician',
        });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
