import { useEffect, useMemo, useState, type FormEvent } from 'react';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  CreditCard,
  History,
  MinusCircle,
  RotateCcw,
  ShieldAlert,
  ShieldCheck,
  SlidersHorizontal,
  X,
  XCircle,
} from 'lucide-react';
import {
  formatBillingCycle,
  formatPlanLabel,
  formatServiceTier,
  formatStatusLabel,
  formatSubscriptionEventType,
  normalizePlanCode,
} from '../display';
import type {
  FeatureEntitlementItem,
  SocietyDetailResponse,
  SocietySubscription,
  SocietySubscriptionEvent,
} from '../types';

interface SocietySubscriptionPanelProps {
  society: SocietyDetailResponse;
  subscription?: SocietySubscription;
  events: SocietySubscriptionEvent[];
  features: FeatureEntitlementItem[];
  busy: boolean;
  onUpdateSubscription: (payload: {
    planCode?: string;
    subscriptionStatus?: string;
    billingCycle?: string;
    serviceTier?: string;
    monthlyFeeInr?: number;
    maxUnitsQuota?: number;
    autoRenew?: boolean;
    currentPeriodEnd?: string;
    publiclyDiscoverable?: boolean;
    notes?: string;
    reason?: string;
  }) => Promise<void>;
  onPartialCancel: (payload: {
    moduleKeys: string[];
    targetPlanCode?: string;
    effectiveMode: 'IMMEDIATE' | 'END_OF_PERIOD';
    adjustedMonthlyFeeInr?: number;
    reason: string;
  }) => Promise<void>;
  onCancelSubscription: (payload: {
    effectiveMode: 'IMMEDIATE' | 'END_OF_PERIOD';
    suspendSocietyPortal: boolean;
    reason: string;
  }) => Promise<void>;
  onReactivateSubscription: (payload: {
    planCode?: string;
    restorePackageModules?: boolean;
    reason?: string;
  }) => Promise<void>;
}

type SubView = 'terms' | 'partial_cancel' | 'full_cancel' | 'history';

export function SocietySubscriptionPanel({
  society,
  subscription,
  events,
  features,
  busy,
  onUpdateSubscription,
  onPartialCancel,
  onCancelSubscription,
  onReactivateSubscription,
}: SocietySubscriptionPanelProps) {
  const [view, setView] = useState<SubView>('terms');

  // Plan & commercial terms editor state
  const [termsForm, setTermsForm] = useState({
    planCode: normalizePlanCode(subscription?.plan_code ?? society.plan_code),
    subscriptionStatus: subscription?.subscription_status ?? 'ACTIVE',
    billingCycle: subscription?.billing_cycle ?? 'ANNUAL',
    serviceTier: subscription?.service_tier ?? 'STANDARD',
    monthlyFeeInr: Number(subscription?.monthly_fee_inr ?? 0),
    maxUnitsQuota: Number(subscription?.max_units_quota ?? Math.max(100, society.total_units + 50)),
    autoRenew: subscription?.auto_renew ?? true,
    currentPeriodEnd:
      subscription?.current_period_end ??
      new Date(Date.now() + 365 * 24 * 60 * 60 * 1000).toISOString().slice(0, 10),
    publiclyDiscoverable: Boolean(society.is_publicly_discoverable),
    notes: subscription?.notes ?? '',
  });

  // Partial cancellation form state
  const [selectedModulesToCancel, setSelectedModulesToCancel] = useState<string[]>([]);
  const [downgradePlanCode, setDowngradePlanCode] = useState<string>('');
  const [partialEffectiveMode, setPartialEffectiveMode] = useState<'IMMEDIATE' | 'END_OF_PERIOD'>(
    'IMMEDIATE'
  );
  const [partialAdjustedFee, setPartialAdjustedFee] = useState<string>('');
  const [partialReason, setPartialReason] = useState('');
  const [confirmPartialOpen, setConfirmPartialOpen] = useState(false);

  // Full cancellation form state
  const [fullEffectiveMode, setFullEffectiveMode] = useState<'IMMEDIATE' | 'END_OF_PERIOD'>(
    'END_OF_PERIOD'
  );
  const [suspendPortalOnCancel, setSuspendPortalOnCancel] = useState(false);
  const [fullCancelReason, setFullCancelReason] = useState('');
  const [confirmFullCancelOpen, setConfirmFullCancelOpen] = useState(false);

  useEffect(() => {
    setTermsForm({
      planCode: normalizePlanCode(subscription?.plan_code ?? society.plan_code),
      subscriptionStatus: subscription?.subscription_status ?? 'ACTIVE',
      billingCycle: subscription?.billing_cycle ?? 'ANNUAL',
      serviceTier: subscription?.service_tier ?? 'STANDARD',
      monthlyFeeInr: Number(subscription?.monthly_fee_inr ?? 0),
      maxUnitsQuota: Number(
        subscription?.max_units_quota ?? Math.max(100, society.total_units + 50)
      ),
      autoRenew: subscription?.auto_renew ?? true,
      currentPeriodEnd:
        subscription?.current_period_end ??
        new Date(Date.now() + 365 * 24 * 60 * 60 * 1000).toISOString().slice(0, 10),
      publiclyDiscoverable: Boolean(society.is_publicly_discoverable),
      notes: subscription?.notes ?? '',
    });
    setSelectedModulesToCancel([]);
    setDowngradePlanCode('');
    setPartialAdjustedFee('');
    setPartialReason('');
    setFullCancelReason('');
  }, [society.id, society.is_publicly_discoverable, society.plan_code, society.total_units, subscription]);

  const activeServices = useMemo(() => features.filter((f) => f.enabled), [features]);

  const featureTitleByKey = useMemo(() => {
    const map = new Map<string, string>();
    for (const f of features) {
      map.set(f.flagKey, f.title);
    }
    return map;
  }, [features]);

  const subStatus = subscription?.subscription_status ?? 'ACTIVE';
  const cancelledModules = subscription?.cancelledModules ?? [];

  const handleSaveTerms = async (e: FormEvent) => {
    e.preventDefault();
    await onUpdateSubscription({
      planCode: termsForm.planCode,
      subscriptionStatus: termsForm.subscriptionStatus,
      billingCycle: termsForm.billingCycle,
      serviceTier: termsForm.serviceTier,
      monthlyFeeInr: Math.max(0, Number(termsForm.monthlyFeeInr) || 0),
      maxUnitsQuota: Math.max(1, Number(termsForm.maxUnitsQuota) || 1),
      autoRenew: termsForm.autoRenew,
      currentPeriodEnd: termsForm.currentPeriodEnd,
      publiclyDiscoverable: termsForm.publiclyDiscoverable,
      notes: termsForm.notes,
      reason: 'Updated commercial contract & service controls',
    });
  };

  const toggleModuleCancelSelection = (flagKey: string) => {
    setSelectedModulesToCancel((prev) =>
      prev.includes(flagKey) ? prev.filter((k) => k !== flagKey) : [...prev, flagKey]
    );
  };

  const partialReady =
    (selectedModulesToCancel.length > 0 || downgradePlanCode !== '') &&
    partialReason.trim().length >= 5;

  const fullCancelReady = fullCancelReason.trim().length >= 5;

  const executePartialCancel = async () => {
    const parsedFee = partialAdjustedFee.trim()
      ? Math.max(0, Number(partialAdjustedFee) || 0)
      : undefined;
    await onPartialCancel({
      moduleKeys: selectedModulesToCancel,
      targetPlanCode: downgradePlanCode || undefined,
      effectiveMode: partialEffectiveMode,
      adjustedMonthlyFeeInr: parsedFee,
      reason: partialReason.trim(),
    });
    setConfirmPartialOpen(false);
    setSelectedModulesToCancel([]);
    setDowngradePlanCode('');
    setPartialReason('');
  };

  const executeFullCancel = async () => {
    await onCancelSubscription({
      effectiveMode: fullEffectiveMode,
      suspendSocietyPortal: suspendPortalOnCancel,
      reason: fullCancelReason.trim(),
    });
    setConfirmFullCancelOpen(false);
    setFullCancelReason('');
  };

  return (
    <div className="stack">
      {/* Live Contract Overview Strip */}
      <div className="ring-card" style={{ flexWrap: 'wrap', justifyContent: 'space-between' }}>
        <div style={{ flex: 1, minWidth: 220 }}>
          <div className="society-title-row">
            <strong style={{ fontSize: 15 }}>
              {formatPlanLabel(subscription?.plan_code ?? society.plan_code)} Plan
            </strong>
            <span
              className={`badge ${
                subStatus === 'ACTIVE' || subStatus === 'TRIAL'
                  ? 'badge-active'
                  : subStatus === 'CANCELLED' || subStatus === 'EXPIRED'
                  ? 'badge-rejected'
                  : 'badge-review'
              }`}
            >
              {formatStatusLabel(subStatus)}
            </span>
            <span className="badge badge-plan">
              {formatBillingCycle(subscription?.billing_cycle)}
            </span>
            <span className="badge badge-review">
              {formatServiceTier(subscription?.service_tier)}
            </span>
          </div>
          <div className="muted" style={{ marginTop: 6 }}>
            Monthly Fee: <strong>₹{Number(subscription?.monthly_fee_inr ?? 0).toLocaleString()}</strong> &middot; Unit Quota:{' '}
            <strong>{subscription?.max_units_quota ?? society.total_units} flats</strong> &middot; Renewal / End:{' '}
            <strong>{subscription?.current_period_end ?? 'Not set'}</strong> &middot; Auto-Renew:{' '}
            <strong>{subscription?.auto_renew ? 'On' : 'Off'}</strong>
          </div>
        </div>

        {subStatus !== 'ACTIVE' && (
          <button
            type="button"
            className="btn btn-success btn-sm"
            disabled={busy}
            onClick={() =>
              void onReactivateSubscription({
                planCode: normalizePlanCode(subscription?.plan_code ?? society.plan_code),
                restorePackageModules: true,
                reason: 'Full subscription & services restored by Product Owner',
              })
            }
          >
            <RotateCcw size={14} /> Reactivate Full Subscription
          </button>
        )}
      </div>

      {/* Scheduled / Partial / Cancelled Banner */}
      {(subStatus === 'PARTIAL_CANCEL' ||
        subStatus === 'CANCEL_SCHEDULED' ||
        subStatus === 'CANCELLED') && (
        <div
          className={`alert ${
            subStatus === 'CANCELLED' ? 'alert-error' : 'alert-success'
          }`}
          style={{
            background: subStatus === 'CANCELLED' ? '#fef2f2' : '#fffbeb',
            color: subStatus === 'CANCELLED' ? '#991b1b' : '#92400e',
            borderColor: subStatus === 'CANCELLED' ? '#fecaca' : '#fde68a',
          }}
        >
          <AlertTriangle size={18} style={{ flexShrink: 0, marginTop: 1 }} />
          <div>
            <div style={{ fontWeight: 700 }}>
              {subStatus === 'CANCELLED'
                ? 'Subscription Cancelled'
                : subStatus === 'CANCEL_SCHEDULED'
                ? `Full Cancellation Scheduled for ${subscription?.scheduled_cancel_at ?? subscription?.current_period_end}`
                : 'Partial Service Cancellation Active'}
            </div>
            {subscription?.cancellation_reason && (
              <div style={{ marginTop: 2 }}>Reason: {subscription.cancellation_reason}</div>
            )}
            {cancelledModules.length > 0 && (
              <div style={{ marginTop: 4 }}>
                Cancelled Services ({cancelledModules.length}):{' '}
                {cancelledModules.map((k) => featureTitleByKey.get(k) ?? k).join(', ')}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Action Sub-Navigation */}
      <div className="sub-tabs" style={{ marginBottom: 4 }}>
        <button
          type="button"
          className={`sub-tab-btn ${view === 'terms' ? 'active' : ''}`}
          onClick={() => setView('terms')}
        >
          <CreditCard size={14} /> Plan, Billing &amp; Service SLA
        </button>
        <button
          type="button"
          className={`sub-tab-btn ${view === 'partial_cancel' ? 'active' : ''}`}
          onClick={() => setView('partial_cancel')}
        >
          <MinusCircle size={14} /> Partial Cancel / Downgrade ({activeServices.length} active)
        </button>
        <button
          type="button"
          className={`sub-tab-btn ${view === 'full_cancel' ? 'active' : ''}`}
          onClick={() => setView('full_cancel')}
        >
          <XCircle size={14} /> Full Cancel / Terminate
        </button>
        <button
          type="button"
          className={`sub-tab-btn ${view === 'history' ? 'active' : ''}`}
          onClick={() => setView('history')}
        >
          <History size={14} /> Audit Log ({events.length})
        </button>
      </div>

      {view === 'terms' && (
        <form onSubmit={handleSaveTerms} className="form-grid">
          <div className="field">
            <label htmlFor="sub-plan">Subscription Package</label>
            <select
              id="sub-plan"
              value={termsForm.planCode}
              onChange={(e) =>
                setTermsForm((p) => ({
                  ...p,
                  planCode: normalizePlanCode(e.target.value),
                }))
              }
            >
              <option value="FREE_LAUNCH">Free Launch</option>
              <option value="STARTER">Starter</option>
              <option value="GROWTH">Growth</option>
              <option value="PRO">Professional</option>
              <option value="FULL_ENTERPRISE">Enterprise</option>
            </select>
          </div>

          <div className="field">
            <label htmlFor="sub-status">Subscription Status</label>
            <select
              id="sub-status"
              value={termsForm.subscriptionStatus}
              onChange={(e) =>
                setTermsForm((p) => ({
                  ...p,
                  subscriptionStatus: e.target.value as SocietySubscription['subscription_status'],
                }))
              }
            >
              <option value="ACTIVE">Active</option>
              <option value="TRIAL">Trial</option>
              <option value="PARTIAL_CANCEL">Partially Cancelled</option>
              <option value="PAUSED">Paused</option>
              <option value="EXPIRED">Expired</option>
            </select>
          </div>

          <div className="field">
            <label htmlFor="sub-cycle">Billing Cycle</label>
            <select
              id="sub-cycle"
              value={termsForm.billingCycle}
              onChange={(e) =>
                setTermsForm((p) => ({
                  ...p,
                  billingCycle: e.target.value as SocietySubscription['billing_cycle'],
                }))
              }
            >
              <option value="MONTHLY">Monthly</option>
              <option value="QUARTERLY">Quarterly</option>
              <option value="ANNUAL">Annual</option>
              <option value="CUSTOM">Custom Contract</option>
            </select>
          </div>

          <div className="field">
            <label htmlFor="sub-sla">Service &amp; Support Tier</label>
            <select
              id="sub-sla"
              value={termsForm.serviceTier}
              onChange={(e) =>
                setTermsForm((p) => ({
                  ...p,
                  serviceTier: e.target.value as SocietySubscription['service_tier'],
                }))
              }
            >
              <option value="STANDARD">Standard Support SLA</option>
              <option value="PRIORITY">Priority Engineering SLA</option>
              <option value="DEDICATED_TAM">Dedicated Account Manager</option>
            </select>
          </div>

          <div className="field">
            <label htmlFor="sub-fee">Monthly Subscription Fee (₹)</label>
            <input
              id="sub-fee"
              type="number"
              min={0}
              step="1"
              value={termsForm.monthlyFeeInr}
              onChange={(e) =>
                setTermsForm((p) => ({ ...p, monthlyFeeInr: Math.max(0, Number(e.target.value) || 0) }))
              }
            />
          </div>

          <div className="field">
            <label htmlFor="sub-quota">Licensed Flats / Units Quota</label>
            <input
              id="sub-quota"
              type="number"
              min={1}
              value={termsForm.maxUnitsQuota}
              onChange={(e) =>
                setTermsForm((p) => ({ ...p, maxUnitsQuota: Math.max(1, Number(e.target.value) || 1) }))
              }
            />
          </div>

          <div className="field">
            <label htmlFor="sub-period-end">Renewal / Period End Date</label>
            <input
              id="sub-period-end"
              type="date"
              value={termsForm.currentPeriodEnd}
              onChange={(e) => setTermsForm((p) => ({ ...p, currentPeriodEnd: e.target.value }))}
            />
          </div>

          <div className="field">
            <label>Service Toggles</label>
            <div className="stack" style={{ gap: 8, paddingTop: 4 }}>
              <label style={{ justifyContent: 'space-between', cursor: 'pointer' }}>
                <span>Auto-Renew Subscription</span>
                <input
                  type="checkbox"
                  style={{ width: 'auto' }}
                  checked={termsForm.autoRenew}
                  onChange={(e) => setTermsForm((p) => ({ ...p, autoRenew: e.target.checked }))}
                />
              </label>
              <label style={{ justifyContent: 'space-between', cursor: 'pointer' }}>
                <span>List in Public Onboarding Directory</span>
                <input
                  type="checkbox"
                  style={{ width: 'auto' }}
                  checked={termsForm.publiclyDiscoverable}
                  onChange={(e) =>
                    setTermsForm((p) => ({ ...p, publiclyDiscoverable: e.target.checked }))
                  }
                />
              </label>
            </div>
          </div>

          <div className="field full">
            <label htmlFor="sub-notes">Contract / Account Notes</label>
            <textarea
              id="sub-notes"
              rows={2}
              placeholder="Optional commercial notes, GST/PO reference, or SLA instructions"
              value={termsForm.notes}
              onChange={(e) => setTermsForm((p) => ({ ...p, notes: e.target.value }))}
            />
          </div>

          <div className="field full">
            <button type="submit" className="btn btn-primary" disabled={busy}>
              <SlidersHorizontal size={15} /> Save Subscription &amp; Service Terms
            </button>
          </div>
        </form>
      )}

      {view === 'partial_cancel' && (
        <div className="stack">
          <div className="spotlight-row" style={{ cursor: 'default' }}>
            <div>
              <strong style={{ fontSize: 14 }}>Partial Service Cancellation &amp; Downgrade</strong>
              <div className="muted" style={{ marginTop: 2 }}>
                Cancel specific add-on modules (e.g., IoT Hardware, Emergency SOS, Marketplace) or downgrade package tier while keeping core society operations running.
              </div>
            </div>
          </div>

          <div className="form-grid">
            <div className="field">
              <label htmlFor="pc-downgrade">Optional Package Downgrade</label>
              <select
                id="pc-downgrade"
                value={downgradePlanCode}
                onChange={(e) => setDowngradePlanCode(e.target.value)}
              >
                <option value="">Keep Current Package &amp; Cancel Specific Services Below</option>
                <option value="PRO">Downgrade to Professional</option>
                <option value="GROWTH">Downgrade to Growth</option>
                <option value="STARTER">Downgrade to Starter</option>
              </select>
            </div>

            <div className="field">
              <label htmlFor="pc-mode">Effective Timing</label>
              <select
                id="pc-mode"
                value={partialEffectiveMode}
                onChange={(e) =>
                  setPartialEffectiveMode(e.target.value as 'IMMEDIATE' | 'END_OF_PERIOD')
                }
              >
                <option value="IMMEDIATE">Cancel Selected Services Immediately</option>
                <option value="END_OF_PERIOD">
                  Schedule Partial Cancel at Period End ({subscription?.current_period_end})
                </option>
              </select>
            </div>

            <div className="field">
              <label htmlFor="pc-fee">Adjusted Monthly Fee (₹, optional)</label>
              <input
                id="pc-fee"
                type="number"
                min={0}
                placeholder={`Current: ₹${Number(subscription?.monthly_fee_inr ?? 0)}`}
                value={partialAdjustedFee}
                onChange={(e) => setPartialAdjustedFee(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="pc-reason">
                <span>Partial Cancellation Reason *</span>
                {partialReason && (
                  <span
                    className={`field-check ${
                      partialReason.trim().length >= 5 ? 'valid' : 'invalid'
                    }`}
                  >
                    {partialReason.trim().length >= 5 ? 'OK' : 'Min 5 chars'}
                  </span>
                )}
              </label>
              <input
                id="pc-reason"
                required
                placeholder="e.g. Society discontinued ANPR gate hardware"
                value={partialReason}
                onChange={(e) => setPartialReason(e.target.value)}
              />
            </div>
          </div>

          <div>
            <div className="panel-header" style={{ marginBottom: 8 }}>
              <div>
                <strong style={{ fontSize: 13.5 }}>
                  Select Active Services to Cancel ({selectedModulesToCancel.length} selected)
                </strong>
              </div>
              {selectedModulesToCancel.length > 0 && (
                <button
                  type="button"
                  className="btn btn-ghost btn-sm"
                  onClick={() => setSelectedModulesToCancel([])}
                >
                  Clear Selection
                </button>
              )}
            </div>

            {activeServices.length === 0 ? (
              <div className="empty-state">
                No active modules remain to cancel for this society.
              </div>
            ) : (
              <div className="stack-list">
                {activeServices.map((item) => {
                  const checked = selectedModulesToCancel.includes(item.flagKey);
                  return (
                    <label
                      key={item.flagKey}
                      className={`feature-item ${checked ? 'locked' : ''}`}
                      style={{
                        cursor: 'pointer',
                        borderColor: checked ? '#dc2626' : undefined,
                        background: checked ? '#fef2f2' : undefined,
                      }}
                    >
                      <div>
                        <div className="society-title-row">
                          <strong>{item.title}</strong>
                          <span className="badge badge-plan">
                            {formatPlanLabel(item.minimumTier)}
                          </span>
                        </div>
                        <div className="muted" style={{ marginTop: 2 }}>
                          {item.description}
                        </div>
                      </div>
                      <input
                        type="checkbox"
                        style={{ width: 18, height: 18, accentColor: '#dc2626' }}
                        checked={checked}
                        onChange={() => toggleModuleCancelSelection(item.flagKey)}
                      />
                    </label>
                  );
                })}
              </div>
            )}
          </div>

          <div className="row-actions">
            <button
              type="button"
              className="btn btn-danger"
              disabled={busy || !partialReady}
              onClick={() => setConfirmPartialOpen(true)}
            >
              <MinusCircle size={15} /> Apply Partial Cancellation
            </button>
          </div>
        </div>
      )}

      {view === 'full_cancel' && (
        <div className="stack">
          <div className="alert alert-error">
            <ShieldAlert size={18} style={{ flexShrink: 0, marginTop: 1 }} />
            <div>
              <strong>Full Subscription Cancellation</strong>
              <div style={{ marginTop: 3 }}>
                Cancels the society contract either at the end of the current billing cycle (recommended) or immediately across all 13 modules.
              </div>
            </div>
          </div>

          <div className="form-grid">
            <div className="field full">
              <label htmlFor="fc-mode">Cancellation Mode</label>
              <select
                id="fc-mode"
                value={fullEffectiveMode}
                onChange={(e) =>
                  setFullEffectiveMode(e.target.value as 'IMMEDIATE' | 'END_OF_PERIOD')
                }
              >
                <option value="END_OF_PERIOD">
                  Cancel at Period End ({subscription?.current_period_end ?? 'End of Billing Cycle'}) — Keep Services Active Until Then
                </option>
                <option value="IMMEDIATE">
                  Cancel Immediately — Disable All Subscribed Modules Now
                </option>
              </select>
            </div>

            {fullEffectiveMode === 'IMMEDIATE' && (
              <div className="field full">
                <label style={{ justifyContent: 'flex-start', gap: 10, cursor: 'pointer' }}>
                  <input
                    type="checkbox"
                    style={{ width: 'auto' }}
                    checked={suspendPortalOnCancel}
                    onChange={(e) => setSuspendPortalOnCancel(e.target.checked)}
                  />
                  <span>Also suspend Society Admin &amp; Resident portal login immediately</span>
                </label>
              </div>
            )}

            <div className="field full">
              <label htmlFor="fc-reason">
                <span>Cancellation Reason (mandatory audit note) *</span>
                {fullCancelReason && (
                  <span
                    className={`field-check ${
                      fullCancelReason.trim().length >= 5 ? 'valid' : 'invalid'
                    }`}
                  >
                    {fullCancelReason.trim().length >= 5 ? 'OK' : 'Min 5 chars'}
                  </span>
                )}
              </label>
              <textarea
                id="fc-reason"
                required
                rows={3}
                placeholder="Document committee cancellation request, non-renewal notice, or contract termination details"
                value={fullCancelReason}
                onChange={(e) => setFullCancelReason(e.target.value)}
              />
            </div>
          </div>

          <div className="row-actions">
            <button
              type="button"
              className="btn btn-danger"
              disabled={busy || !fullCancelReady}
              onClick={() => setConfirmFullCancelOpen(true)}
            >
              <XCircle size={15} />
              {fullEffectiveMode === 'END_OF_PERIOD'
                ? 'Schedule End-of-Period Cancellation'
                : 'Cancel Subscription Immediately'}
            </button>

            {subStatus !== 'ACTIVE' && (
              <button
                type="button"
                className="btn btn-success"
                disabled={busy}
                onClick={() =>
                  void onReactivateSubscription({
                    restorePackageModules: true,
                    reason: 'Reactivated from full cancellation screen',
                  })
                }
              >
                <RotateCcw size={15} /> Reactivate Subscription
              </button>
            )}
          </div>
        </div>
      )}

      {view === 'history' && (
        <div className="stack-list">
          {events.length === 0 ? (
            <div className="empty-state">
              <CalendarClock size={26} style={{ marginBottom: 6 }} />
              <div>No subscription changes recorded yet.</div>
            </div>
          ) : (
            events.map((ev) => (
              <div key={ev.id} className="draft-card">
                <div className="draft-top">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 14 }}>
                      <CheckCircle2
                        size={14}
                        style={{ verticalAlign: 'middle', marginRight: 6, color: '#4f46e5' }}
                      />
                      {formatSubscriptionEventType(ev.event_type)}
                    </div>
                    <div className="muted" style={{ fontSize: 12.5, marginTop: 4 }}>
                      By {ev.actor_name} &middot; {new Date(ev.created_at).toLocaleString()} &middot;{' '}
                      {ev.effective_mode === 'END_OF_PERIOD' ? 'End of Period' : 'Immediate'}
                    </div>
                    {ev.reason && (
                      <div style={{ fontSize: 13, marginTop: 6 }}>{ev.reason}</div>
                    )}
                    {ev.affectedModules && ev.affectedModules.length > 0 && (
                      <div className="muted" style={{ fontSize: 12, marginTop: 4 }}>
                        Affected services:{' '}
                        {ev.affectedModules.map((k) => featureTitleByKey.get(k) ?? k).join(', ')}
                      </div>
                    )}
                  </div>
                  <div className="row-actions">
                    {ev.new_status && (
                      <span className="badge badge-review">
                        {formatStatusLabel(ev.new_status)}
                      </span>
                    )}
                    {ev.new_plan && (
                      <span className="badge badge-plan">{formatPlanLabel(ev.new_plan)}</span>
                    )}
                  </div>
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {/* Confirmation Modal for Partial Cancellation */}
      {confirmPartialOpen && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-dialog">
            <div className="panel-header">
              <div>
                <h3>Confirm Partial Cancellation</h3>
                <p className="muted">{society.name}</p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setConfirmPartialOpen(false)}
              >
                <X size={15} />
              </button>
            </div>
            <div className="stack" style={{ fontSize: 13.5 }}>
              <div>
                <strong>Timing:</strong>{' '}
                {partialEffectiveMode === 'IMMEDIATE'
                  ? 'Immediate deactivation of selected services'
                  : `Scheduled at period end (${subscription?.current_period_end})`}
              </div>
              {downgradePlanCode && (
                <div>
                  <strong>Package Change:</strong> Downgrade to {formatPlanLabel(downgradePlanCode)}
                </div>
              )}
              {selectedModulesToCancel.length > 0 && (
                <div>
                  <strong>Services Cancelled ({selectedModulesToCancel.length}):</strong>{' '}
                  {selectedModulesToCancel.map((k) => featureTitleByKey.get(k) ?? k).join(', ')}
                </div>
              )}
              <div>
                <strong>Reason:</strong> {partialReason}
              </div>
            </div>
            <div className="row-actions" style={{ justifyContent: 'flex-end', marginTop: 18 }}>
              <button
                type="button"
                className="btn btn-ghost"
                onClick={() => setConfirmPartialOpen(false)}
              >
                Back
              </button>
              <button
                type="button"
                className="btn btn-danger"
                disabled={busy}
                onClick={() => void executePartialCancel()}
              >
                {busy ? 'Processing...' : 'Confirm Partial Cancel'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Confirmation Modal for Full Cancellation */}
      {confirmFullCancelOpen && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-dialog">
            <div className="panel-header">
              <div>
                <h3>Confirm Full Subscription Cancellation</h3>
                <p className="muted">{society.name}</p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setConfirmFullCancelOpen(false)}
              >
                <X size={15} />
              </button>
            </div>
            <div className="stack" style={{ fontSize: 13.5 }}>
              <div>
                <strong>Effective Mode:</strong>{' '}
                {fullEffectiveMode === 'IMMEDIATE'
                  ? 'Immediate cancellation of all modules'
                  : `Scheduled cancellation on ${subscription?.current_period_end}`}
              </div>
              {fullEffectiveMode === 'IMMEDIATE' && suspendPortalOnCancel && (
                <div style={{ color: '#dc2626', fontWeight: 600 }}>
                  Portal &amp; mobile access will be suspended immediately.
                </div>
              )}
              <div>
                <strong>Reason:</strong> {fullCancelReason}
              </div>
            </div>
            <div className="row-actions" style={{ justifyContent: 'flex-end', marginTop: 18 }}>
              <button
                type="button"
                className="btn btn-ghost"
                onClick={() => setConfirmFullCancelOpen(false)}
              >
                Back
              </button>
              <button
                type="button"
                className="btn btn-danger"
                disabled={busy}
                onClick={() => void executeFullCancel()}
              >
                <ShieldCheck size={14} style={{ display: 'none' }} />
                {busy ? 'Cancelling...' : 'Confirm Cancellation'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
