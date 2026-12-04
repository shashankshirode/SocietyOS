import { useMemo } from 'react';
import {
  AlertTriangle,
  ArrowRight,
  Building2,
  CheckCircle2,
  Clock,
  HardDriveDownload,
  Landmark,
  Layers,
  Rocket,
  ShieldCheck,
  Siren,
  Ticket,
  ToggleRight,
  Users,
} from 'lucide-react';
import {
  CANONICAL_PLANS,
  formatCategoryLabel,
  formatPlanLabel,
  formatStatusLabel,
  normalizePlanCode,
} from '../display';
import type {
  OnboardingDraft,
  PlatformDashboard,
  PlatformOperationalAlert,
  PlatformSociety,
  PlatformSupportTicket,
} from '../types';

interface OverviewPanelProps {
  dashboard: PlatformDashboard | null;
  societies: PlatformSociety[];
  drafts: OnboardingDraft[];
  tickets: PlatformSupportTicket[];
  alerts: PlatformOperationalAlert[];
  loading: boolean;
  onOpenSociety: (societyId: string) => void;
  onOpenOnboarding: () => void;
  onOpenOperations: () => void;
  onOpenGovernance: () => void;
  onFilterPlan: (planCode: string) => void;
}

export function OverviewPanel({
  dashboard,
  societies,
  drafts,
  tickets,
  alerts,
  loading,
  onOpenSociety,
  onOpenOnboarding,
  onOpenOperations,
  onOpenGovernance,
  onFilterPlan,
}: OverviewPanelProps) {
  const activePortfolio = useMemo(
    () => societies.filter((s) => s.status !== 'ARCHIVED'),
    [societies]
  );

  const pendingDrafts = useMemo(
    () => drafts.filter((d) => d.status !== 'ACTIVATED' && d.status !== 'REJECTED'),
    [drafts]
  );

  const planDistribution = useMemo(() => {
    const counts = new Map<string, number>();
    for (const code of CANONICAL_PLANS) {
      counts.set(code, 0);
    }
    for (const s of activePortfolio) {
      const canonical = normalizePlanCode(s.plan_code);
      counts.set(canonical, (counts.get(canonical) ?? 0) + 1);
    }
    const maxCount = Math.max(1, ...Array.from(counts.values()));
    return Array.from(counts.entries()).map(([planCode, count]) => ({
      planCode,
      label: formatPlanLabel(planCode),
      count,
      pct: Math.round((count / Math.max(1, activePortfolio.length)) * 100),
      barPct: Math.max(count > 0 ? 12 : 0, Math.round((count / maxCount) * 100)),
    }));
  }, [activePortfolio]);

  const openTickets = useMemo(
    () => tickets.filter((t) => t.status !== 'RESOLVED' && t.status !== 'CLOSED'),
    [tickets]
  );

  const activeAlerts = useMemo(
    () => alerts.filter((a) => a.status !== 'RESOLVED' && a.status !== 'ACKNOWLEDGED'),
    [alerts]
  );

  if (loading && !dashboard && societies.length === 0) {
    return (
      <div className="anim-enter">
        <div className="kpi-grid">
          {[0, 1, 2, 3, 4].map((idx) => (
            <div key={idx} className="kpi-card">
              <div className="skeleton-block" style={{ height: 18, width: '55%', marginBottom: 14 }} />
              <div className="skeleton-block" style={{ height: 34, width: '35%', marginBottom: 10 }} />
              <div className="skeleton-block" style={{ height: 14, width: '70%' }} />
            </div>
          ))}
        </div>
        <div className="bento-grid">
          <div className="card">
            <div className="skeleton-block" style={{ height: 220 }} />
          </div>
          <div className="card">
            <div className="skeleton-block" style={{ height: 220 }} />
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="anim-enter">
      <div className="kpi-grid">
        <div className="kpi-card stagger-item" style={{ animationDelay: '0ms' }}>
          <div className="kpi-top">
            <span className="kpi-label">Managed Societies</span>
            <span className="kpi-icon">
              <Building2 size={16} />
            </span>
          </div>
          <div className="kpi-value">{activePortfolio.length}</div>
          <div className="kpi-sub">Active &amp; paused tenants</div>
        </div>

        <div className="kpi-card stagger-item" style={{ animationDelay: '35ms' }}>
          <div className="kpi-top">
            <span className="kpi-label">Live Communities</span>
            <span className="kpi-icon emerald">
              <Landmark size={16} />
            </span>
          </div>
          <div className="kpi-value">
            {activePortfolio.filter((s) => s.status === 'ACTIVE').length}
          </div>
          <div className="kpi-sub">Enabled on mobile &amp; web</div>
        </div>

        <div className="kpi-card stagger-item" style={{ animationDelay: '70ms' }}>
          <div className="kpi-top">
            <span className="kpi-label">Platform Users</span>
            <span className="kpi-icon">
              <Users size={16} />
            </span>
          </div>
          <div className="kpi-value">{dashboard?.activeUsers ?? 0}</div>
          <div className="kpi-sub">Admins, owners &amp; residents</div>
        </div>

        <div
          className="kpi-card stagger-item"
          style={{ animationDelay: '105ms', cursor: 'pointer' }}
          onClick={onOpenOnboarding}
        >
          <div className="kpi-top">
            <span className="kpi-label">Onboarding Queue</span>
            <span className="kpi-icon amber">
              <Clock size={16} />
            </span>
          </div>
          <div className="kpi-value">{dashboard?.pendingOnboardingDrafts ?? pendingDrafts.length}</div>
          <div className="kpi-sub">Awaiting owner approval</div>
        </div>

        <div
          className="kpi-card stagger-item"
          style={{ animationDelay: '140ms', cursor: 'pointer' }}
          onClick={onOpenOperations}
        >
          <div className="kpi-top">
            <span className="kpi-label">Open Operations</span>
            <span className="kpi-icon rose">
              <Siren size={16} />
            </span>
          </div>
          <div className="kpi-value">
            {(dashboard?.openSupportTickets ?? openTickets.length) +
              (dashboard?.activeAlerts ?? activeAlerts.length)}
          </div>
          <div className="kpi-sub">
            {dashboard?.openSupportTickets ?? openTickets.length} tickets &middot;{' '}
            {dashboard?.activeAlerts ?? activeAlerts.length} alerts
          </div>
        </div>
      </div>

      <div className="quick-actions-grid">
        <button type="button" className="quick-action-btn" onClick={onOpenOnboarding}>
          <span className="kpi-icon">
            <Rocket size={17} />
          </span>
          <div>
            <div style={{ fontWeight: 700, fontSize: 13.5 }}>Launch Society</div>
            <div className="muted" style={{ fontSize: 12 }}>Provision tenant &amp; admin</div>
          </div>
        </button>

        <button type="button" className="quick-action-btn" onClick={onOpenGovernance}>
          <span className="kpi-icon emerald">
            <ToggleRight size={17} />
          </span>
          <div>
            <div style={{ fontWeight: 700, fontSize: 13.5 }}>Platform Controls</div>
            <div className="muted" style={{ fontSize: 12 }}>Global commercial switches</div>
          </div>
        </button>

        <button type="button" className="quick-action-btn" onClick={onOpenOperations}>
          <span className="kpi-icon amber">
            <Ticket size={17} />
          </span>
          <div>
            <div style={{ fontWeight: 700, fontSize: 13.5 }}>Support Desk</div>
            <div className="muted" style={{ fontSize: 12 }}>Log or triage escalations</div>
          </div>
        </button>

        <button type="button" className="quick-action-btn" onClick={onOpenOperations}>
          <span className="kpi-icon rose">
            <HardDriveDownload size={17} />
          </span>
          <div>
            <div style={{ fontWeight: 700, fontSize: 13.5 }}>Backup &amp; Exports</div>
            <div className="muted" style={{ fontSize: 12 }}>DR checksum &amp; audit logs</div>
          </div>
        </button>
      </div>

      <div className="bento-grid">
        <div className="card card-elevated">
          <div className="panel-header">
            <div>
              <h2>Package Distribution</h2>
              <p className="muted">
                Select any tier to filter societies currently operating on that package.
              </p>
            </div>
            <span className="badge badge-plan">
              <Layers size={12} /> {activePortfolio.length}{' '}
              {activePortfolio.length === 1 ? 'Society' : 'Societies'}
            </span>
          </div>

          <div className="stack-list">
            {planDistribution.map((row) => (
              <button
                key={row.planCode}
                type="button"
                className="bar-row"
                onClick={() => onFilterPlan(row.planCode)}
                style={{
                  width: '100%',
                  background: 'transparent',
                  border: 0,
                  padding: '7px 6px',
                  textAlign: 'left',
                  cursor: 'pointer',
                }}
              >
                <div className="bar-meta">
                  <span style={{ fontWeight: 700, fontSize: 13 }}>{row.label}</span>
                  <span className="muted" style={{ fontSize: 12.5 }}>
                    {row.count} {row.count === 1 ? 'society' : 'societies'} ({row.pct}%)
                  </span>
                </div>
                <div className="progress-track">
                  <div
                    className={`progress-fill ${
                      row.planCode === 'FULL_ENTERPRISE' || row.planCode === 'PRO' ? 'emerald' : ''
                    }`}
                    style={{ width: `${row.barPct}%` }}
                  />
                </div>
              </button>
            ))}
          </div>
        </div>

        <div className="card card-elevated">
          <div className="panel-header">
            <div>
              <h2>Onboarding Spotlight</h2>
              <p className="muted">
                Registrations submitted via the onboarding portal awaiting approval.
              </p>
            </div>
            <button type="button" className="btn btn-ghost btn-sm" onClick={onOpenOnboarding}>
              Open Queue <ArrowRight size={14} />
            </button>
          </div>

          {pendingDrafts.length === 0 ? (
            <div className="empty-state">
              <CheckCircle2 size={28} style={{ color: '#059669', marginBottom: 8 }} />
              <div style={{ fontWeight: 700, color: '#0b1120' }}>All onboarding requests cleared</div>
              <p className="muted" style={{ marginTop: 4 }}>
                New society sign-up requests appear here automatically for one-click provisioning.
              </p>
            </div>
          ) : (
            <div className="stack-list">
              {pendingDrafts.slice(0, 4).map((draft) => (
                <div key={draft.id} className="spotlight-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 14 }}>{draft.society_name}</div>
                    <div className="muted" style={{ fontSize: 12.5 }}>
                      {draft.city}, {draft.state} &middot; {draft.approximate_unit_count} units &middot; Admin:{' '}
                      {draft.primary_contact_name}
                    </div>
                  </div>
                  <div className="row-actions">
                    <span className="badge badge-review">{formatStatusLabel(draft.status)}</span>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={onOpenOnboarding}
                    >
                      Review
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      <div className="bento-grid" style={{ marginTop: 20 }}>
        <div className="card">
          <div className="panel-header">
            <div>
              <h2>Live Society Directory</h2>
              <p className="muted">Direct access to society entitlements and committee officers.</p>
            </div>
            <span className="badge badge-active">
              <ShieldCheck size={12} /> {formatStatusLabel(dashboard?.systemHealth ?? 'HEALTHY')}
            </span>
          </div>

          {activePortfolio.length === 0 ? (
            <div className="empty-state">
              No active societies yet. Use Launch Society to onboard your first community.
            </div>
          ) : (
            <div className="stack-list">
              {activePortfolio.slice(0, 5).map((soc) => (
                <div key={soc.id} className="spotlight-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 14 }}>{soc.name}</div>
                    <div className="muted" style={{ fontSize: 12.5 }}>
                      {soc.city}, {soc.state} &middot; {soc.unit_count ?? soc.total_units} units &middot;{' '}
                      {soc.member_count ?? 0} members
                    </div>
                  </div>
                  <div className="row-actions">
                    <span className="badge badge-plan">{formatPlanLabel(soc.plan_code)}</span>
                    <span
                      className={`badge ${
                        soc.status === 'ACTIVE'
                          ? 'badge-active'
                          : soc.status === 'SUSPENDED'
                          ? 'badge-suspended'
                          : 'badge-review'
                      }`}
                    >
                      {formatStatusLabel(soc.status)}
                    </span>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => onOpenSociety(soc.id)}
                    >
                      Manage <ArrowRight size={13} />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="card">
          <div className="panel-header">
            <div>
              <h2>Operations &amp; Security Feed</h2>
              <p className="muted">Open support cases and platform telemetry signals.</p>
            </div>
            <button type="button" className="btn btn-ghost btn-sm" onClick={onOpenOperations}>
              Operations Center <ArrowRight size={14} />
            </button>
          </div>

          {openTickets.length === 0 && activeAlerts.length === 0 ? (
            <div className="empty-state">
              <ShieldCheck size={28} style={{ color: '#059669', marginBottom: 8 }} />
              <div style={{ fontWeight: 700, color: '#0b1120' }}>Zero unresolved tickets or alerts</div>
              <p className="muted" style={{ marginTop: 4 }}>
                All society portals and encrypted document vaults report healthy status.
              </p>
            </div>
          ) : (
            <div className="stack-list">
              {openTickets.slice(0, 3).map((t) => (
                <div key={t.id} className="spotlight-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13.5 }}>
                      <Ticket size={13} style={{ verticalAlign: 'middle', marginRight: 6 }} />
                      {t.subject}
                    </div>
                    <div className="muted" style={{ fontSize: 12.5 }}>
                      {t.ticket_number} &middot; {t.society_name} &middot;{' '}
                      {formatCategoryLabel(t.category)}
                    </div>
                  </div>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={onOpenOperations}
                  >
                    Triage
                  </button>
                </div>
              ))}
              {activeAlerts.slice(0, 3).map((a) => (
                <div key={a.id} className="spotlight-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13.5 }}>
                      <AlertTriangle size={13} style={{ verticalAlign: 'middle', marginRight: 6 }} />
                      {a.title}
                    </div>
                    <div className="muted" style={{ fontSize: 12.5 }}>
                      {a.source} &middot; {formatStatusLabel(a.severity)}
                    </div>
                  </div>
                  <span
                    className={`badge ${
                      a.severity === 'CRITICAL' ? 'badge-rejected' : 'badge-review'
                    }`}
                  >
                    {formatStatusLabel(a.severity)}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
