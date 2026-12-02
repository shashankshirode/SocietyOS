import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useBillingCorrection } from '../hooks/useBillingCorrection';
import type { BillingPlaceholderScreenProps } from './billingPlaceholderScreen.types';
import { apiClient } from '../../../../core/api/apiClient';
import { apiEndpoints } from '../../../../core/api/apiEndpoints';

export function ReversalCorrectionPlaceholderScreen({ navigation }: BillingPlaceholderScreenProps) {
  const { submit } = useBillingCorrection();

  const loadRecentCorrections = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const ledger = await apiClient.get<{ entries?: ReadonlyArray<{ id?: string; description?: string; amount?: number; entryType?: string; createdAt?: string }> }>(
        apiEndpoints.billing.residentLedger,
      );
      const list = Array.isArray(ledger?.entries) ? ledger.entries : [];
      return list.slice(0, 8).map((entry, idx) => ({
        id: entry.id ?? `led-${idx}`,
        title: entry.description ?? 'Ledger Adjustment',
        subtitle: `Amount: INR ${entry.amount ?? 0} • Type: ${entry.entryType ?? 'ADJUSTMENT'}`,
        status: 'POSTED',
        timestamp: entry.createdAt,
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Billing Reversal & Credit Note"
      subtitle="Post double-entry ledger reversals, late-fee waivers, or GST adjustments with maker-checker audit trail."
      badgeLabel="GL ADJUSTMENT"
      workflowCode="REVERSAL"
      icon="swap-horizontal-outline"
      accentColors={['#92400E', '#D97706']}
      fields={[
        { key: 'adjustmentType', label: 'Adjustment Type', options: ['LATE_FEE_WAIVER', 'CREDIT_NOTE', 'REVERSAL', 'GST_CORRECTION'], required: true },
        { key: 'billId', label: 'Bill or Ledger Reference ID', placeholder: 'e.g., bill-a1204-nov', required: true },
        { key: 'amount', label: 'Adjustment Amount (INR)', placeholder: 'e.g., 500', keyboardType: 'numeric', required: true },
        { key: 'reason', label: 'Audit Justification Reason', placeholder: 'Approved by Managing Committee...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Waive Late Penalty', values: { adjustmentType: 'LATE_FEE_WAIVER', billId: 'BILL-2026-11', amount: '250', reason: 'First-time grace waiver approved by Treasurer' } },
        { label: 'Duplicate Payment Reversal', values: { adjustmentType: 'REVERSAL', billId: 'TXN-DUP-104', amount: '4500', reason: 'Duplicate UPI debit reversed back to unit ledger' } },
      ]}
      submitLabel="Post Ledger Reversal Request"
      successTitle="Ledger Adjustment Submitted"
      recordsTitle="Recent Ledger Entries"
      onLoadRecords={loadRecentCorrections}
      onSubmit={async (values) => {
        const res = await apiClient.post<JsonValue>(
          `/accounting/ledger/${encodeURIComponent(values.billId ?? 'BILL-ADJ')}/reverse`,
          {
            adjustmentType: values.adjustmentType,
            amount: Number(values.amount || '0'),
            reason: values.reason,
          },
        );
        await submit({ id: values.billId ?? 'BILL-ADJ' });
        return res;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
