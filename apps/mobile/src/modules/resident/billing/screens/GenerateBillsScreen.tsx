import React from 'react';
import { apiClient } from '../../../../core/api/apiClient';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useGenerateBills } from '../hooks/useGenerateBills';
import type { BillingPlaceholderScreenProps } from "./billingPlaceholderScreen.types";

export function GenerateBillsScreen({ navigation }: BillingPlaceholderScreenProps) {
  const { submit } = useGenerateBills();
  const loadLiveRecords = async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const res = await apiClient.get<ReadonlyArray<Record<string, string | number | undefined>>>('/accounting/cycles');
      const items = Array.isArray(res) ? res : [];
      return items.slice(0, 8).map((item, idx) => ({
        id: String(item.id ?? idx),
        title: String(item.title ?? item.name ?? item.fullName ?? item.flatNumber ?? item.unitNumber ?? 'Generate Bills Entry'),
        subtitle: String(item.description ?? item.subtitle ?? item.status ?? item.category ?? 'Synced with SocietyOS'),
        status: String(item.status ?? 'ACTIVE'),
      }));
    } catch {
      return [];
    }
  };

  return (
    <WorkflowWorkspaceScreen
      title="Generate Bills"
      subtitle="Manage and sync generate bills records directly with your live SocietyOS ledger."
      badgeLabel="TREASURY & LEDGER"
      workflowCode="GENERATE_BIL"
      icon="cash-outline"
      accentColors={['#92400E', '#D97706']}
      fields={[
        { key: 'cycleMonth', label: 'Billing Cycle / Period', options: ['2026-11', '2026-12', '2027-01'], required: true },
        { key: 'unitLabel', label: 'Flat / Ledger Account', placeholder: 'All Units or e.g., A-1204', required: true },
        { key: 'amount', label: 'Amount (INR)', placeholder: 'e.g., 4500', keyboardType: 'numeric' },
        { key: 'notes', label: 'Narration / Reference', placeholder: 'e.g., UTR / IMPS Ref or narration note' }
      ]}
      submitLabel="Save Generate Bills"
      successTitle="Generate Bills Saved"
      recordsTitle="Recent Generate Bills Records"
      onLoadRecords={loadLiveRecords}
      onSubmit={async (values) => {
        const refId = values.unitLabel || values.cycleMonth || 'GENERATE_BIL';
        const res = await submit({ id: refId });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
