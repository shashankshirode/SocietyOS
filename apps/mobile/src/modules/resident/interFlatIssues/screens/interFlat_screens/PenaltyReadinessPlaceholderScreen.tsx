import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../../ui/patterns/WorkflowWorkspaceScreen';
import { usePenaltyReadiness } from '../../data/usePenaltyReadiness';
import type { InterFlatScreenProps } from '../../../../../app/navigation/navigation.types';
import { apiClient } from '../../../../../core/api/apiClient';

export function PenaltyReadinessPlaceholderScreen({ navigation, route }: InterFlatScreenProps<'PenaltyReadinessPlaceholder'>) {
  const { data } = usePenaltyReadiness();
  const initialViolationId = route?.params?.violationId ?? data?.[0]?.violationNumber ?? 'VIOL-2026-001';

  const loadViolations = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const list = await apiClient.get<ReadonlyArray<{ id?: string; violationNumber?: string; ruleTitle?: string; flatNumber?: string; penaltyAmount?: number; status?: string }>>(
        '/rules/violations',
      );
      if (!Array.isArray(list)) return [];
      return list.map((item, idx) => ({
        id: item.id ?? `viol-${idx}`,
        title: `${item.violationNumber ?? 'VIOL'} • ${item.ruleTitle ?? 'Bye-Law Violation'}`,
        subtitle: `Unit ${item.flatNumber ?? 'B-803'} • Proposed Fine: INR ${item.penaltyAmount ?? 500}`,
        status: item.status ?? 'PENDING_APPROVAL',
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Penalty Levy & Ledger Posting"
      subtitle="Verify bye-law notice expiry, approve committee penalty readiness, and post debit entries to unit maintenance."
      badgeLabel="COMMITTEE GATE"
      workflowCode="PENALTY"
      icon="document-text-outline"
      accentColors={['#9A3412', '#EA580C']}
      fields={[
        { key: 'action', label: 'Committee Decision', options: ['APPROVE_AND_BILL', 'ISSUE_FINAL_WARNING', 'WAIVE_PENALTY'], required: true },
        { key: 'violationId', label: 'Violation Reference', defaultValue: initialViolationId, required: true },
        { key: 'flatNumber', label: 'Target Flat / Unit', defaultValue: data?.[0]?.flatNumber ?? 'B-803', required: true },
        { key: 'amount', label: 'Penalty Amount (INR)', defaultValue: String(data?.[0]?.proposedAmount ?? 500), keyboardType: 'numeric', required: true },
        { key: 'resolutionNote', label: 'Committee Resolution Note', placeholder: 'Approved per Bye-Law Section 14(b)...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Post Bye-Law Fine', values: { action: 'APPROVE_AND_BILL', violationId: initialViolationId, flatNumber: 'B-803', amount: '500', resolutionNote: 'Notice window elapsed; fine posted to next maintenance cycle.' } },
      ]}
      submitLabel="Finalize Penalty Decision"
      successTitle="Penalty Workflow Executed"
      recordsTitle="Violation & Penalty Queue"
      onLoadRecords={loadViolations}
      onSubmit={async (values) => {
        const refId = encodeURIComponent(values.violationId || initialViolationId);
        return apiClient.post<JsonValue>(`/inter-flat/issues/${refId}/escalate`, {
          flatNumber: values.flatNumber,
          action: values.action,
          amount: Number(values.amount || '0'),
          note: values.resolutionNote,
        });
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
