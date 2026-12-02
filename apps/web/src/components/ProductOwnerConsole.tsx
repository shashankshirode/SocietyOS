import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { webApi } from '../api';
import type {
  CreateOnboardingPayload,
  InviteAdminResponse,
  OnboardingDraft,
  PackageTemplateCode,
  PlatformDashboard,
  PlatformSociety,
  SocietyDetailResponse,
} from '../types';

const DEFAULT_DRAFT: CreateOnboardingPayload = {
  societyName: '',
  societyType: 'RESIDENTIAL_APARTMENT',
  city: '',
  state: 'Maharashtra',
  address: '',
  numberOfTowersWings: 3,
  approximateUnitCount: 120,
  primaryContactName: '',
  primaryContactMobile: '',
  primaryContactEmail: '',
  initialAdminEmail: '',
  enabledModuleTemplate: 'FULL_ENTERPRISE',
};

const PACKAGE_CATALOG: ReadonlyArray<{ code: PackageTemplateCode; label: string; tagline: string }> = [
  { code: 'FREE_LAUNCH', label: 'Free Launch', tagline: 'All modules open' },
  { code: 'STARTER', label: 'Starter', tagline: 'Core essentials' },
  { code: 'GROWTH', label: 'Growth', tagline: '+ Facilities & Gov' },
  { code: 'PRO', label: 'Pro', tagline: '+ SOS & Market' },
  { code: 'FULL_ENTERPRISE', label: 'Enterprise', tagline: '+ IoT Hardware' },
];

type ConsoleTab = 'societies' | 'onboarding';
type InspectorTab = 'features' | 'admins' | 'profile';
type FeatureFilter = 'all' | 'enabled' | 'missing';

export function ProductOwnerConsole() {
  const [tab, setTab] = useState<ConsoleTab>('societies');
  const [inspectorTab, setInspectorTab] = useState<InspectorTab>('features');
  const [featureFilter, setFeatureFilter] = useState<FeatureFilter>('all');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'ACTIVE' | 'SUSPENDED'>('ALL');
  const [copiedPhone, setCopiedPhone] = useState<string | null>(null);

  const [dashboard, setDashboard] = useState<PlatformDashboard | null>(null);
  const [societies, setSocieties] = useState<PlatformSociety[]>([]);
  const [drafts, setDrafts] = useState<OnboardingDraft[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [selectedDetail, setSelectedDetail] = useState<SocietyDetailResponse | null>(null);
  const [societyFilter, setSocietyFilter] = useState('');

  const [newDraft, setNewDraft] = useState<CreateOnboardingPayload>(DEFAULT_DRAFT);
  const [inviteForm, setInviteForm] = useState({ fullName: '', mobileNumber: '', email: '', role: 'SOCIETY_ADMIN' });
  const [editForm, setEditForm] = useState({
    name: '',
    city: '',
    state: '',
    addressLine1: '',
    totalUnits: 0,
    planCode: 'FREE_LAUNCH',
  });

  const [banner, setBanner] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const [generatedAdmin, setGeneratedAdmin] = useState<InviteAdminResponse | null>(null);
  const [busy, setBusy] = useState(false);

  const copyPhone = async (phone: string) => {
    try {
      await navigator.clipboard.writeText(phone);
      setCopiedPhone(phone);
      setTimeout(() => setCopiedPhone((curr) => (curr === phone ? null : curr)), 1800);
    } catch {
      // Clipboard blocked in restricted browser contexts
    }
  };

  const loadSelectedSociety = useCallback(async (id: string) => {
    const detail = await webApi.getSocietyDetail(id);
    setSelectedDetail(detail);
    setEditForm({
      name: detail.name,
      city: detail.city,
      state: detail.state,
      addressLine1: detail.address_line1 ?? '',
      totalUnits: detail.total_units ?? 0,
      planCode: detail.plan_code ?? 'FREE_LAUNCH',
    });
  }, []);

  const refreshAll = useCallback(async () => {
    try {
      const [kpiRes, socRes, draftRes] = await Promise.all([
        webApi.getDashboard(),
        webApi.listSocieties(),
        webApi.listDrafts(),
      ]);
      setDashboard(kpiRes);
      setSocieties(socRes);
      setDrafts(draftRes);
      const nextSelected =
        selectedId && socRes.some((s) => s.id === selectedId) ? selectedId : (socRes[0]?.id ?? null);
      setSelectedId(nextSelected);
      if (nextSelected) {
        await loadSelectedSociety(nextSelected);
      }
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Failed to load platform data' });
    }
  }, [loadSelectedSociety, selectedId]);

  useEffect(() => {
    void refreshAll();
  }, [refreshAll]);

  const handleSelectSociety = async (societyId: string) => {
    setSelectedId(societyId);
    try {
      await loadSelectedSociety(societyId);
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Unable to load society detail' });
    }
  };

  const handleCreateAndActivate = async (event: FormEvent, activateImmediately: boolean) => {
    event.preventDefault();
    setBusy(true);
    setBanner(null);
    try {
      const created = await webApi.createDraft({
        ...newDraft,
        initialAdminEmail: newDraft.initialAdminEmail || newDraft.primaryContactEmail,
      });
      if (activateImmediately) {
        const result = await webApi.activateDraft(created.id);
        setBanner({
          kind: 'success',
          text: `Provisioned ${result.name}: SOCIETY_ADMIN ${result.adminMobile}, ${result.towersCreated} towers, ${result.glAccountsSeeded} GL accounts.`,
        });
        setSelectedId(result.societyId);
        setTab('societies');
        setInspectorTab('features');
      } else {
        setBanner({ kind: 'success', text: `Saved onboarding draft for ${created.society_name}.` });
      }
      setNewDraft(DEFAULT_DRAFT);
      await refreshAll();
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Failed to onboard society' });
    } finally {
      setBusy(false);
    }
  };

  const handleActivateDraft = async (draftId: string) => {
    setBusy(true);
    setBanner(null);
    try {
      const res = await webApi.activateDraft(draftId);
      setBanner({
        kind: 'success',
        text: `Activated ${res.name} (${res.slug}) with SOCIETY_ADMIN ${res.adminMobile} & ${res.packageTemplate} features.`,
      });
      setSelectedId(res.societyId);
      setTab('societies');
      await refreshAll();
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Activation failed' });
    } finally {
      setBusy(false);
    }
  };

  const handleRejectDraft = async (draftId: string) => {
    setBusy(true);
    setBanner(null);
    try {
      await webApi.rejectDraft(draftId, 'Rejected during onboarding review');
      setBanner({ kind: 'success', text: 'Onboarding draft rejected.' });
      await refreshAll();
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Rejection failed' });
    } finally {
      setBusy(false);
    }
  };

  const handleSaveSocietyProfile = async (event: FormEvent) => {
    event.preventDefault();
    if (!selectedDetail) return;
    setBusy(true);
    setBanner(null);
    try {
      await webApi.updateSociety(selectedDetail.id, editForm);
      setBanner({ kind: 'success', text: `Updated ${editForm.name} profile & plan settings.` });
      await refreshAll();
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Failed to update society' });
    } finally {
      setBusy(false);
    }
  };

  const handleToggleSocietyStatus = async (society: PlatformSociety) => {
    setBusy(true);
    setBanner(null);
    try {
      const next = society.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
      await webApi.updateSocietyStatus(society.id, next);
      setBanner({ kind: 'success', text: `${society.name} status updated to ${next}.` });
      await refreshAll();
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Status update failed' });
    } finally {
      setBusy(false);
    }
  };

  const handleInviteAdmin = async (event: FormEvent) => {
    event.preventDefault();
    if (!selectedDetail) return;
    setBusy(true);
    setBanner(null);
    setGeneratedAdmin(null);
    try {
      const created = await webApi.inviteSocietyAdmin(selectedDetail.id, inviteForm);
      setInviteForm({ fullName: '', mobileNumber: '', email: '', role: 'SOCIETY_ADMIN' });
      setGeneratedAdmin(created);
      setBanner({
        kind: 'success',
        text: `Generated ${created.role} account for ${created.fullName} (${created.phone}) on ${selectedDetail.name}.`,
      });
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Failed to generate admin' });
    } finally {
      setBusy(false);
    }
  };

  const handleToggleAdminStatus = async (userId: string, currentStatus: string) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      const next = currentStatus === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
      await webApi.updateSocietyAdminStatus(selectedDetail.id, userId, next);
      await loadSelectedSociety(selectedDetail.id);
    } finally {
      setBusy(false);
    }
  };

  const handleApplyPackage = async (pkg: PackageTemplateCode) => {
    if (!selectedDetail) return;
    setBusy(true);
    setBanner(null);
    try {
      await webApi.applySocietyPackage(selectedDetail.id, pkg);
      setBanner({ kind: 'success', text: `Applied ${pkg} package features to ${selectedDetail.name}.` });
      await refreshAll();
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Failed to apply package' });
    } finally {
      setBusy(false);
    }
  };

  const handleToggleFlag = async (flagKey: string, nextEnabled: boolean) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.toggleSocietyFeature(selectedDetail.id, flagKey, nextEnabled, 'Toggled via Product Owner web console');
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      setBanner({ kind: 'error', text: err instanceof Error ? err.message : 'Feature update failed' });
    } finally {
      setBusy(false);
    }
  };

  const filteredSocieties = societies.filter((s) => {
    if (statusFilter !== 'ALL' && s.status !== statusFilter) return false;
    const q = societyFilter.trim().toLowerCase();
    if (!q) return true;
    return (
      s.name.toLowerCase().includes(q) ||
      s.city.toLowerCase().includes(q) ||
      s.state.toLowerCase().includes(q) ||
      s.plan_code.toLowerCase().includes(q)
    );
  });

  const pendingDraftsCount = drafts.filter((d) => d.status !== 'ACTIVATED' && d.status !== 'REJECTED').length;

  const entitlements = selectedDetail?.entitlements;
  const activePlanCode = entitlements?.planCode ?? selectedDetail?.plan_code ?? 'FREE_LAUNCH';
  const totalFeaturesCount = entitlements?.totalCount ?? 0;
  const enabledCount = entitlements?.enabledCount ?? 0;
  const missingCount = entitlements?.missingCount ?? 0;
  const coveragePct = totalFeaturesCount > 0 ? Math.round((enabledCount / totalFeaturesCount) * 100) : 100;

  const visibleFeatures = (entitlements?.allFeatures ?? []).filter((item) => {
    if (featureFilter === 'enabled') return item.enabled;
    if (featureFilter === 'missing') return !item.enabled;
    return true;
  });

  return (
    <div className="stack">
      <div className="kpi-grid">
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Total Societies</span>
            <span className="kpi-icon">🏢</span>
          </div>
          <div className="kpi-value">{dashboard?.totalSocieties ?? societies.length}</div>
          <span className="kpi-sub">Multi-tenant instances</span>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Active Tenants</span>
            <span className="kpi-icon">✓</span>
          </div>
          <div className="kpi-value">{dashboard?.activeSocieties ?? 0}</div>
          <span className="kpi-sub">Live on mobile &amp; gate</span>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Active Users</span>
            <span className="kpi-icon">👥</span>
          </div>
          <div className="kpi-value">{dashboard?.activeUsers ?? 0}</div>
          <span className="kpi-sub">Admins, owners &amp; residents</span>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Pending Queue</span>
            <span className="kpi-icon">⏳</span>
          </div>
          <div className="kpi-value">{pendingDraftsCount}</div>
          <span className="kpi-sub">Awaiting activation</span>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Open Tickets</span>
            <span className="kpi-icon">⚡</span>
          </div>
          <div className="kpi-value">{dashboard?.openSupportTickets ?? 0}</div>
          <span className="kpi-sub">Platform escalations</span>
        </div>
      </div>

      <div className="workspace-tabs">
        <div className="pill-tabs" role="tablist">
          <button
            type="button"
            className={`pill-btn ${tab === 'societies' ? 'active' : ''}`}
            onClick={() => setTab('societies')}
          >
            Manage Societies
            <span className="count-chip">{societies.length}</span>
          </button>
          <button
            type="button"
            className={`pill-btn ${tab === 'onboarding' ? 'active' : ''}`}
            onClick={() => setTab('onboarding')}
          >
            Provision &amp; Onboarding Queue
            <span className="count-chip">{pendingDraftsCount}</span>
          </button>
        </div>

        <button type="button" className="btn btn-ghost btn-sm" disabled={busy} onClick={() => void refreshAll()}>
          ↻ Refresh Live State
        </button>
      </div>

      {banner && (
        <div className={`alert ${banner.kind === 'error' ? 'alert-error' : 'alert-success'}`}>
          <span>{banner.text}</span>
        </div>
      )}

      {tab === 'onboarding' ? (
        <div className="split-layout">
          <div className="card card-elevated">
            <div className="section-header">
              <div>
                <h2>Provision New Society</h2>
                <span className="muted">Creates tenant, towers, chart of accounts, package flags &amp; initial admin</span>
              </div>
            </div>
            <form onSubmit={(e) => void handleCreateAndActivate(e, true)} className="form-grid">
              <div className="field">
                <label>Society Name *</label>
                <input
                  required
                  placeholder="e.g. Gokhale Park"
                  value={newDraft.societyName}
                  onChange={(e) => setNewDraft((p) => ({ ...p, societyName: e.target.value }))}
                />
              </div>
              <div className="field">
                <label>City *</label>
                <input
                  required
                  placeholder="e.g. Nashik"
                  value={newDraft.city}
                  onChange={(e) => setNewDraft((p) => ({ ...p, city: e.target.value }))}
                />
              </div>
              <div className="field">
                <label>State *</label>
                <input
                  required
                  value={newDraft.state}
                  onChange={(e) => setNewDraft((p) => ({ ...p, state: e.target.value }))}
                />
              </div>
              <div className="field">
                <label>Society Type</label>
                <select
                  value={newDraft.societyType}
                  onChange={(e) => setNewDraft((p) => ({ ...p, societyType: e.target.value }))}
                >
                  <option value="RESIDENTIAL_APARTMENT">Residential Apartment</option>
                  <option value="GATED_COMMUNITY">Gated Villa Community</option>
                  <option value="COOPERATIVE_CHS">Co-operative Housing Society</option>
                </select>
              </div>
              <div className="field full">
                <label>Street Address</label>
                <input
                  placeholder="Locality, road, PIN"
                  value={newDraft.address}
                  onChange={(e) => setNewDraft((p) => ({ ...p, address: e.target.value }))}
                />
              </div>
              <div className="field">
                <label>Towers / Wings</label>
                <input
                  type="number"
                  min={1}
                  max={20}
                  value={newDraft.numberOfTowersWings}
                  onChange={(e) => setNewDraft((p) => ({ ...p, numberOfTowersWings: Number(e.target.value) || 1 }))}
                />
              </div>
              <div className="field">
                <label>Total Units</label>
                <input
                  type="number"
                  min={1}
                  value={newDraft.approximateUnitCount}
                  onChange={(e) => setNewDraft((p) => ({ ...p, approximateUnitCount: Number(e.target.value) || 1 }))}
                />
              </div>
              <div className="field">
                <label>Initial Society Admin Name *</label>
                <input
                  required
                  placeholder="Full name"
                  value={newDraft.primaryContactName}
                  onChange={(e) => setNewDraft((p) => ({ ...p, primaryContactName: e.target.value }))}
                />
              </div>
              <div className="field">
                <label>Initial Society Admin Mobile *</label>
                <input
                  required
                  placeholder="10-digit mobile"
                  value={newDraft.primaryContactMobile}
                  onChange={(e) => setNewDraft((p) => ({ ...p, primaryContactMobile: e.target.value }))}
                />
              </div>
              <div className="field">
                <label>Admin Email *</label>
                <input
                  required
                  type="email"
                  placeholder="admin@society.in"
                  value={newDraft.primaryContactEmail}
                  onChange={(e) =>
                    setNewDraft((p) => ({
                      ...p,
                      primaryContactEmail: e.target.value,
                      initialAdminEmail: e.target.value,
                    }))
                  }
                />
              </div>
              <div className="field">
                <label>Package Template</label>
                <select
                  value={newDraft.enabledModuleTemplate}
                  onChange={(e) =>
                    setNewDraft((p) => ({
                      ...p,
                      enabledModuleTemplate: e.target.value as PackageTemplateCode,
                    }))
                  }
                >
                  <option value="FREE_LAUNCH">Free Launch (All Modules)</option>
                  <option value="STARTER">Starter</option>
                  <option value="GROWTH">Growth</option>
                  <option value="PRO">Pro</option>
                  <option value="FULL_ENTERPRISE">Full Enterprise</option>
                </select>
              </div>

              <div className="field full" style={{ marginTop: 4 }}>
                <div className="row-actions">
                  <button className="btn btn-primary" type="submit" disabled={busy}>
                    Provision &amp; Activate Immediately
                  </button>
                  <button
                    className="btn btn-ghost"
                    type="button"
                    disabled={busy}
                    onClick={(e) => void handleCreateAndActivate(e, false)}
                  >
                    Save Draft Only
                  </button>
                </div>
              </div>
            </form>
          </div>

          <div className="card">
            <div className="section-header">
              <div>
                <h2>Onboarding Drafts &amp; Requests</h2>
                <span className="muted">Review public submissions and activate with 1 click</span>
              </div>
            </div>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Society</th>
                    <th>Admin Contact</th>
                    <th>Plan</th>
                    <th>Status</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {drafts.map((d) => (
                    <tr key={d.id}>
                      <td>
                        <strong>{d.society_name}</strong>
                        <div className="muted">
                          {d.city}, {d.state} &middot; {d.number_of_towers_wings}T / {d.approximate_unit_count}U
                        </div>
                      </td>
                      <td>
                        <div>{d.primary_contact_name}</div>
                        <div className="muted">{d.primary_contact_mobile}</div>
                      </td>
                      <td>
                        <span className="badge badge-plan">{d.enabled_module_template}</span>
                      </td>
                      <td>
                        <span
                          className={`badge ${
                            d.status === 'ACTIVATED'
                              ? 'badge-active'
                              : d.status === 'REJECTED'
                                ? 'badge-rejected'
                                : 'badge-review'
                          }`}
                        >
                          {d.status}
                        </span>
                      </td>
                      <td>
                        {d.status !== 'ACTIVATED' && d.status !== 'REJECTED' && (
                          <div className="row-actions">
                            <button
                              type="button"
                              className="btn btn-success btn-sm"
                              disabled={busy}
                              onClick={() => void handleActivateDraft(d.id)}
                            >
                              Approve
                            </button>
                            <button
                              type="button"
                              className="btn btn-danger btn-sm"
                              disabled={busy}
                              onClick={() => void handleRejectDraft(d.id)}
                            >
                              Reject
                            </button>
                          </div>
                        )}
                      </td>
                    </tr>
                  ))}
                  {drafts.length === 0 && (
                    <tr>
                      <td colSpan={5} className="muted">
                        No onboarding drafts queued.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : (
        <div className="split-layout">
          <div className="card">
            <div className="section-header">
              <div>
                <h2>All Society Tenants</h2>
                <span className="muted">Select any society to inspect entitlements &amp; admins</span>
              </div>
            </div>

            <div className="row-actions" style={{ marginBottom: 12 }}>
              <input
                className="search-input"
                style={{ flex: 1, minWidth: 180 }}
                placeholder="Filter by name, Nashik, Pune, plan..."
                value={societyFilter}
                onChange={(e) => setSocietyFilter(e.target.value)}
              />
              <div className="sub-tabs" style={{ marginBottom: 0, borderBottom: 'none', paddingBottom: 0 }}>
                {(['ALL', 'ACTIVE', 'SUSPENDED'] as const).map((st) => (
                  <button
                    key={st}
                    type="button"
                    className={`sub-tab-btn ${statusFilter === st ? 'active' : ''}`}
                    onClick={() => setStatusFilter(st)}
                  >
                    {st}
                  </button>
                ))}
              </div>
            </div>

            <div className="society-list">
              {filteredSocieties.map((soc) => {
                const isSelected = selectedId === soc.id;
                return (
                  <div
                    key={soc.id}
                    className={`society-item ${isSelected ? 'selected' : ''}`}
                    onClick={() => void handleSelectSociety(soc.id)}
                  >
                    <div className="society-item-main">
                      <div className="society-title-row">
                        <strong>{soc.name}</strong>
                        <span className="badge badge-plan">{soc.plan_code}</span>
                        <span className={`badge ${soc.status === 'ACTIVE' ? 'badge-active' : 'badge-suspended'}`}>
                          {soc.status}
                        </span>
                      </div>
                      <div className="society-meta-row">
                        <span>
                          {soc.city}, {soc.state}
                        </span>
                        <span>&middot;</span>
                        <span>{soc.unit_count ?? soc.total_units} units</span>
                        <span>&middot;</span>
                        <span>{soc.member_count ?? 0} members</span>
                      </div>
                    </div>

                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      disabled={busy}
                      onClick={(e) => {
                        e.stopPropagation();
                        void handleToggleSocietyStatus(soc);
                      }}
                    >
                      {soc.status === 'ACTIVE' ? 'Suspend' : 'Activate'}
                    </button>
                  </div>
                );
              })}

              {filteredSocieties.length === 0 && (
                <p className="muted">No societies match the active search or status filter.</p>
              )}
            </div>
          </div>

          {selectedDetail && (
            <div className="card card-elevated">
              <div className="inspector-hero">
                <div>
                  <div className="society-title-row">
                    <h3>{selectedDetail.name}</h3>
                    <span className="badge badge-plan">{activePlanCode}</span>
                  </div>
                  <div className="muted-light">
                    {selectedDetail.city}, {selectedDetail.state} &middot; <code>{selectedDetail.slug}</code> &middot;{' '}
                    {selectedDetail.total_units} units
                  </div>
                </div>
                <span className={`badge ${selectedDetail.status === 'ACTIVE' ? 'badge-active' : 'badge-suspended'}`}>
                  {selectedDetail.status}
                </span>
              </div>

              <div className="sub-tabs" role="tablist">
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'features' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('features')}
                >
                  Packages &amp; Features ({enabledCount}/{totalFeaturesCount})
                </button>
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'admins' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('admins')}
                >
                  Society Admins ({selectedDetail.admins.length})
                </button>
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'profile' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('profile')}
                >
                  Edit Society Profile
                </button>
              </div>

              {inspectorTab === 'features' && (
                <div>
                  <div className="coverage-bar-wrap">
                    <div className="coverage-header">
                      <span>
                        Module Entitlement Coverage — {enabledCount} included, {missingCount} locked
                      </span>
                      <span>{coveragePct}%</span>
                    </div>
                    <div className="progress-track">
                      <div className="progress-fill" style={{ width: `${coveragePct}%` }} />
                    </div>
                  </div>

                  <div className="package-grid">
                    {PACKAGE_CATALOG.map((pkg) => {
                      const activePlan = activePlanCode === pkg.code;
                      return (
                        <button
                          key={pkg.code}
                          type="button"
                          className={`package-card-btn ${activePlan ? 'active' : ''}`}
                          disabled={busy}
                          onClick={() => void handleApplyPackage(pkg.code)}
                        >
                          <div className="pkg-name">{pkg.label}</div>
                          <div className="pkg-sub">{activePlan ? 'Active Plan' : pkg.tagline}</div>
                        </button>
                      );
                    })}
                  </div>

                  <div className="section-header" style={{ marginBottom: 10 }}>
                    <span className="muted">Toggle individual modules synced to mobile app</span>
                    <div className="sub-tabs" style={{ marginBottom: 0, borderBottom: 'none', paddingBottom: 0 }}>
                      {(['all', 'enabled', 'missing'] as const).map((f) => (
                        <button
                          key={f}
                          type="button"
                          className={`sub-tab-btn ${featureFilter === f ? 'active' : ''}`}
                          onClick={() => setFeatureFilter(f)}
                        >
                          {f === 'all' ? 'All' : f === 'enabled' ? `Included (${enabledCount})` : `Locked (${missingCount})`}
                        </button>
                      ))}
                    </div>
                  </div>

                  {visibleFeatures.map((item) => (
                    <div key={item.flagKey} className={`feature-item ${item.enabled ? '' : 'locked'}`}>
                      <div>
                        <div className="society-title-row">
                          <strong>{item.title}</strong>
                          <span className="badge badge-plan">{item.minimumTier}+</span>
                          <span className={`badge ${item.enabled ? 'badge-active' : 'badge-rejected'}`}>
                            {item.enabled ? 'Included' : 'Locked'}
                          </span>
                        </div>
                        <div className="muted" style={{ marginTop: 3 }}>
                          {item.description}
                        </div>
                        <div style={{ marginTop: 4 }}>
                          <code>{item.flagKey}</code>
                        </div>
                      </div>
                      <button
                        type="button"
                        role="switch"
                        aria-checked={item.enabled}
                        aria-label={`Toggle ${item.title}`}
                        className={`switch-btn ${item.enabled ? 'on' : ''}`}
                        disabled={busy}
                        onClick={() => void handleToggleFlag(item.flagKey, !item.enabled)}
                      >
                        <span className="switch-thumb" />
                      </button>
                    </div>
                  ))}
                </div>
              )}

              {inspectorTab === 'admins' && (
                <div className="stack">
                  <div className="stack">
                    {selectedDetail.admins.map((adm) => (
                      <div key={adm.membership_id} className="feature-item">
                        <div>
                          <div className="society-title-row">
                            <strong>{adm.full_name}</strong>
                            <span className="badge badge-plan">{adm.role}</span>
                          </div>
                          <div className="row-actions" style={{ marginTop: 4 }}>
                            <button
                              type="button"
                              className="copy-chip"
                              onClick={() => void copyPhone(adm.phone_e164)}
                            >
                              {copiedPhone === adm.phone_e164 ? 'Copied!' : adm.phone_e164}
                            </button>
                            {adm.email && <span className="muted">{adm.email}</span>}
                          </div>
                        </div>
                        <div className="row-actions">
                          <span className={`badge ${adm.status === 'ACTIVE' ? 'badge-active' : 'badge-suspended'}`}>
                            {adm.status}
                          </span>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm"
                            disabled={busy}
                            onClick={() => void handleToggleAdminStatus(adm.user_id, adm.status)}
                          >
                            {adm.status === 'ACTIVE' ? 'Suspend' : 'Enable'}
                          </button>
                        </div>
                      </div>
                    ))}
                    {selectedDetail.admins.length === 0 && (
                      <p className="muted">No Society Admin assigned yet.</p>
                    )}
                  </div>

                  <form
                    onSubmit={handleInviteAdmin}
                    className="form-grid"
                    style={{ borderTop: '1px solid var(--border)', paddingTop: 14 }}
                  >
                    <div className="field">
                      <label>Admin Full Name *</label>
                      <input
                        required
                        placeholder="Full name"
                        value={inviteForm.fullName}
                        onChange={(e) => setInviteForm((p) => ({ ...p, fullName: e.target.value }))}
                      />
                    </div>
                    <div className="field">
                      <label>Mobile Number *</label>
                      <input
                        required
                        placeholder="10-digit mobile"
                        value={inviteForm.mobileNumber}
                        onChange={(e) => setInviteForm((p) => ({ ...p, mobileNumber: e.target.value }))}
                      />
                    </div>
                    <div className="field">
                      <label>Email</label>
                      <input
                        type="email"
                        placeholder="admin@society.in"
                        value={inviteForm.email}
                        onChange={(e) => setInviteForm((p) => ({ ...p, email: e.target.value }))}
                      />
                    </div>
                    <div className="field">
                      <label>Committee Role</label>
                      <select
                        value={inviteForm.role}
                        onChange={(e) => setInviteForm((p) => ({ ...p, role: e.target.value }))}
                      >
                        <option value="SOCIETY_ADMIN">SOCIETY_ADMIN</option>
                        <option value="SECRETARY">SECRETARY</option>
                        <option value="TREASURER">TREASURER</option>
                        <option value="CHAIRPERSON">CHAIRPERSON</option>
                      </select>
                    </div>
                    <div className="field full">
                      <button className="btn btn-primary" type="submit" disabled={busy}>
                        Generate / Assign Society Admin
                      </button>
                    </div>
                  </form>

                  {generatedAdmin && generatedAdmin.societyId === selectedDetail.id && (
                    <div className="alert alert-success">
                      <span>
                        <strong>Admin Account Ready:</strong> {generatedAdmin.fullName} ({generatedAdmin.role}) &middot; OTP
                        Mobile:{' '}
                        <button
                          type="button"
                          className="copy-chip"
                          onClick={() => void copyPhone(generatedAdmin.phone)}
                        >
                          {copiedPhone === generatedAdmin.phone ? 'Copied!' : generatedAdmin.phone}
                        </button>{' '}
                        &middot; Ready to sign in via mobile app OTP.
                      </span>
                    </div>
                  )}
                </div>
              )}

              {inspectorTab === 'profile' && (
                <form onSubmit={handleSaveSocietyProfile} className="form-grid">
                  <div className="field">
                    <label>Society Name</label>
                    <input
                      value={editForm.name}
                      onChange={(e) => setEditForm((p) => ({ ...p, name: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label>Package Plan</label>
                    <select
                      value={editForm.planCode}
                      onChange={(e) => setEditForm((p) => ({ ...p, planCode: e.target.value }))}
                    >
                      <option value="FREE_LAUNCH">FREE_LAUNCH</option>
                      <option value="STARTER">STARTER</option>
                      <option value="GROWTH">GROWTH</option>
                      <option value="PRO">PRO</option>
                      <option value="FULL_ENTERPRISE">FULL_ENTERPRISE</option>
                    </select>
                  </div>
                  <div className="field">
                    <label>City</label>
                    <input
                      value={editForm.city}
                      onChange={(e) => setEditForm((p) => ({ ...p, city: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label>State</label>
                    <input
                      value={editForm.state}
                      onChange={(e) => setEditForm((p) => ({ ...p, state: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label>Street Address</label>
                    <input
                      value={editForm.addressLine1}
                      onChange={(e) => setEditForm((p) => ({ ...p, addressLine1: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label>Declared Units</label>
                    <input
                      type="number"
                      value={editForm.totalUnits}
                      onChange={(e) => setEditForm((p) => ({ ...p, totalUnits: Number(e.target.value) || 0 }))}
                    />
                  </div>
                  <div className="field full">
                    <button className="btn btn-primary" type="submit" disabled={busy}>
                      Save Society Profile
                    </button>
                  </div>
                </form>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
