import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useReportedMessageModeration } from '../hooks/useReportedMessageModeration';
import { apiClient } from '../../../../core/api/apiClient';

export function ReportedMessageModerationPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useReportedMessageModeration();

  const loadReports = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const items = await apiClient.get<ReadonlyArray<{ id?: string; category?: string; description?: string; status?: string }>>(
        '/connect/reports',
      );
      if (!Array.isArray(items)) return [];
      return items.map((item, idx) => ({
        id: item.id ?? `rep-${idx}`,
        title: item.category ?? 'Community Report',
        subtitle: item.description ?? 'Privacy-scoped reported snippet only',
        status: item.status ?? 'PENDING_REVIEW',
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Reported Message Moderation"
      subtitle="Review privacy-isolated message snapshots flagged by residents and issue warnings or dismissals."
      badgeLabel="TRUST & SAFETY"
      workflowCode="MODERATION"
      icon="shield-outline"
      accentColors={['#991B1B', '#EF4444']}
      fields={[
        { key: 'decision', label: 'Moderation Action', options: ['DISMISS_REPORT', 'ISSUE_WARNING', 'MUTE_7_DAYS', 'ESCALATE_COMMITTEE'], required: true },
        { key: 'reportId', label: 'Report Reference ID', defaultValue: 'rep-101', placeholder: 'Enter report ID', required: true },
        { key: 'moderatorNote', label: 'Moderation Audit Note', placeholder: 'Record action rationale for society compliance log...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Issue Polite Warning', values: { decision: 'ISSUE_WARNING', reportId: 'rep-101', moderatorNote: 'Reminded member of respectful community group guidelines.' } },
      ]}
      submitLabel="Execute Moderation Decision"
      successTitle="Moderation Action Recorded"
      recordsTitle="Reported Messages Queue"
      onLoadRecords={loadReports}
      onSubmit={async (values) => {
        await submit({
          id: values.reportId ?? 'rep-101',
          decision: values.decision ?? 'ISSUE_WARNING',
          note: values.moderatorNote ?? '',
        });
        return { reportId: values.reportId, decision: values.decision };
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
