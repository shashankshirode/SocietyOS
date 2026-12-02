import React from 'react';
import { PrivacyNoticePanel } from '../../../../ui/patterns/PrivacyNoticePanel';
import { WorkflowWorkspaceScreen } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { usePrivateComplaint } from '../hooks/usePrivateComplaint';
import { apiClient } from '../../../../core/api/apiClient';
import type { ComplaintCategory } from '../../../../shared/types/complaint.types';

export function PrivateComplaintPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = usePrivateComplaint();

  return (
    <WorkflowWorkspaceScreen
      title="Confidential Grievance Desk"
      subtitle="Submit sensitive security, harassment, or governance complaints visible strictly to authorized committee stewards."
      badgeLabel="CONFIDENTIAL"
      workflowCode="PRIV_DESK"
      icon="eye-off-outline"
      accentColors={['#4C1D95', '#7C3AED']}
      topSection={
        <PrivacyNoticePanel
          title="Zero Resident Directory Exposure"
          description="Private grievances bypass the shared society feed and are routed only to the Secretary & Ombudsman."
          points={[
            'Identity masked from neighbour feeds',
            'Immutable escalation audit trail',
            'Direct encrypted status notifications',
          ]}
        />
      }
      fields={[
        { key: 'category', label: 'Confidential Category', options: ['SECURITY', 'HOUSEKEEPING', 'NOISE', 'PARKING', 'OTHER'], required: true },
        { key: 'severity', label: 'Urgency', options: ['HIGH', 'MEDIUM', 'LOW'], required: true },
        { key: 'title', label: 'Subject Summary', placeholder: 'Brief confidential subject', required: true },
        { key: 'description', label: 'Detailed Description', placeholder: 'Describe the concern clearly...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Guard Conduct Report', values: { category: 'SECURITY', severity: 'HIGH', title: 'Late-night lobby protocol lapse', description: 'Visitor allowed past boom barrier without flat confirmation at 11:45 PM.' } },
        { label: 'Noise & Privacy Report', values: { category: 'NOISE', severity: 'MEDIUM', title: 'Confidential disturbance escalation', description: 'Requesting committee steward review for recurring quiet-hour violation.' } },
      ]}
      submitLabel="Submit Confidential Grievance"
      successTitle="Confidential Case Logged"
      onSubmit={async (values) => {
        const res = await apiClient.post<JsonValue>('/complaints', {
          category: values.category,
          priority: values.severity,
          title: values.title,
          description: values.description,
          isPrivate: true,
        });
        await submit({
          title: values.title ?? 'Private Grievance',
          description: values.description ?? '',
          category: (values.category ?? 'SECURITY') as ComplaintCategory,
          priority: values.severity === 'HIGH' ? 'HIGH' : values.severity === 'LOW' ? 'LOW' : 'MEDIUM',
          location: 'Confidential Wing',
          isPrivate: true,
        });
        return res;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}

export default PrivateComplaintPlaceholderScreen;
