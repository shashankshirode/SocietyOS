import { useMemo, useState, type FormEvent } from 'react';
import {
  Boxes,
  Check,
  Pencil,
  Plus,
  Search,
  ShieldCheck,
  Sparkles,
  ToggleRight,
  X,
} from 'lucide-react';
import {
  CANONICAL_PLANS,
  formatCategoryLabel,
  formatGlobalFlag,
  formatPlanLabel,
  formatTierMinLabel,
  normalizePlanCode,
} from '../display';
import { CategoryIcon, PackageTierIcon } from '../icons';
import type {
  FeatureCatalogItem,
  PackageTemplateCode,
  SaveFeatureCatalogPayload,
  SocietyFeatureFlag,
} from '../types';

interface GovernancePanelProps {
  globalFlags: SocietyFeatureFlag[];
  catalogFeatures: FeatureCatalogItem[];
  busyAction: boolean;
  onToggleGlobalFlag: (flagKey: string, title: string, nextEnabled: boolean) => Promise<void>;
  onSaveCatalogFeature: (
    payload: SaveFeatureCatalogPayload,
    existingFlagKey?: string,
  ) => Promise<void>;
}

const FEATURE_CATEGORIES = [
  { code: 'MODULE', label: 'Resident & Committee Module' },
  { code: 'HARDWARE', label: 'Hardware & IoT' },
  { code: 'BILLING', label: 'Billing & Finance' },
  { code: 'SECURITY', label: 'Security & Compliance' },
  { code: 'GOVERNANCE', label: 'Governance & Legal' },
];

export function GovernancePanel({
  globalFlags,
  catalogFeatures,
  busyAction,
  onToggleGlobalFlag,
  onSaveCatalogFeature,
}: GovernancePanelProps) {
  const [subTab, setSubTab] = useState<'catalog' | 'commercial'>('catalog');
  const [catalogSearch, setCatalogSearch] = useState('');
  const [commercialSearch, setCommercialSearch] = useState('');
  const [tierFilter, setTierFilter] = useState<string>('ALL');

  const [createOpen, setCreateOpen] = useState(false);
  const [newFeature, setNewFeature] = useState<SaveFeatureCatalogPayload>({
    flagKey: '',
    title: '',
    description: '',
    category: 'MODULE',
    minimumTier: 'PRO',
    syncExistingSocieties: true,
  });

  const [pendingTierDrafts, setPendingTierDrafts] = useState<Record<string, PackageTemplateCode>>({});
  const [syncOnUpdate, setSyncOnUpdate] = useState(true);
  const [editingFeature, setEditingFeature] = useState<{
    flagKey: string;
    title: string;
    description: string;
    category: string;
    minimumTier: PackageTemplateCode;
    syncExistingSocieties: boolean;
  } | null>(null);

  const platformScoped = useMemo(() => {
    const base = globalFlags.filter((f) => !f.societyId);
    const q = commercialSearch.trim().toLowerCase();
    if (!q) return base;
    return base.filter((flag) => {
      const copy = formatGlobalFlag(flag.flagKey, flag.description);
      return (
        copy.title.toLowerCase().includes(q) ||
        copy.description.toLowerCase().includes(q) ||
        copy.group.toLowerCase().includes(q) ||
        flag.flagKey.toLowerCase().includes(q)
      );
    });
  }, [globalFlags, commercialSearch]);

  const filteredCatalog = useMemo(() => {
    const q = catalogSearch.trim().toLowerCase();
    return catalogFeatures.filter((item) => {
      const matchesTier =
        tierFilter === 'ALL' || normalizePlanCode(item.minimumTier) === tierFilter;
      if (!matchesTier) return false;
      if (!q) return true;
      return (
        item.title.toLowerCase().includes(q) ||
        item.description.toLowerCase().includes(q) ||
        item.flagKey.toLowerCase().includes(q) ||
        formatCategoryLabel(item.category).toLowerCase().includes(q) ||
        formatPlanLabel(item.minimumTier).toLowerCase().includes(q)
      );
    });
  }, [catalogFeatures, catalogSearch, tierFilter]);

  const handleCreateSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (newFeature.title.trim().length < 3) return;
    await onSaveCatalogFeature({
      ...newFeature,
      title: newFeature.title.trim(),
      description: newFeature.description.trim(),
      flagKey: newFeature.flagKey?.trim() || undefined,
    });
    setNewFeature({
      flagKey: '',
      title: '',
      description: '',
      category: 'MODULE',
      minimumTier: 'PRO',
      syncExistingSocieties: true,
    });
    setCreateOpen(false);
  };

  const handleSaveTierAssignment = async (item: FeatureCatalogItem) => {
    const targetTier =
      pendingTierDrafts[item.flagKey] ?? normalizePlanCode(item.minimumTier);
    await onSaveCatalogFeature(
      {
        title: item.title,
        description: item.description,
        category: item.category || 'MODULE',
        minimumTier: targetTier,
        syncExistingSocieties: syncOnUpdate,
      },
      item.flagKey,
    );
    setPendingTierDrafts((prev) => {
      const next = { ...prev };
      delete next[item.flagKey];
      return next;
    });
  };

  const handleEditSave = async (e: FormEvent) => {
    e.preventDefault();
    if (!editingFeature || editingFeature.title.trim().length < 3) return;
    await onSaveCatalogFeature(
      {
        title: editingFeature.title.trim(),
        description: editingFeature.description.trim(),
        category: editingFeature.category,
        minimumTier: editingFeature.minimumTier,
        syncExistingSocieties: editingFeature.syncExistingSocieties,
      },
      editingFeature.flagKey,
    );
    setEditingFeature(null);
  };

  return (
    <div className="anim-enter stack">
      <div className="inspector-hero">
        <div>
          <h3>Platform Feature Catalog &amp; Commercial Rollout</h3>
          <div className="muted-light">
            Introduce new Society OS modules, assign each feature to a package tier, and control commercial visibility globally.
          </div>
        </div>
        <div className="row-actions">
          <span className="badge badge-plan">
            <Boxes size={12} /> {catalogFeatures.length} Product Modules
          </span>
          <span className="badge badge-active">
            <ShieldCheck size={12} /> {globalFlags.filter((f) => !f.societyId).length} Global Policies
          </span>
        </div>
      </div>

      <div className="sub-tabs" role="tablist">
        <button
          type="button"
          className={`sub-tab-btn ${subTab === 'catalog' ? 'active' : ''}`}
          onClick={() => setSubTab('catalog')}
        >
          <Boxes size={14} /> Product Features &amp; Package Assignment ({catalogFeatures.length})
        </button>
        <button
          type="button"
          className={`sub-tab-btn ${subTab === 'commercial' ? 'active' : ''}`}
          onClick={() => setSubTab('commercial')}
        >
          <ToggleRight size={14} /> Global Commercial Switches ({globalFlags.filter((f) => !f.societyId).length})
        </button>
      </div>

      {subTab === 'catalog' && (
        <div className="card card-elevated">
          <div className="panel-header">
            <div>
              <h2>Feature Catalog &amp; Package Entitlement Matrix</h2>
              <p className="muted">
                Introduce new product modules or reassign which package unlocks each feature. Changes reflect immediately when configuring or applying society plans.
              </p>
            </div>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => setCreateOpen((o) => !o)}
            >
              {createOpen ? <X size={14} /> : <Plus size={14} />}
              {createOpen ? 'Close Creator' : 'Introduce New Feature'}
            </button>
          </div>

          {createOpen && (
            <form
              onSubmit={handleCreateSubmit}
              className="card"
              style={{
                background: 'var(--surface-muted)',
                borderColor: 'rgba(79, 70, 229, 0.25)',
                marginBottom: 18,
              }}
            >
              <div className="panel-header" style={{ marginBottom: 12 }}>
                <div>
                  <h3 style={{ margin: 0, fontSize: 15, display: 'inline-flex', alignItems: 'center', gap: 7 }}>
                    <Sparkles size={15} color="#4f46e5" /> Introduce New Product Feature
                  </h3>
                  <p className="muted" style={{ marginTop: 2 }}>
                    Registers a permanent module in PostgreSQL and binds it to your chosen package tier.
                  </p>
                </div>
              </div>

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="cat-title">Feature / Module Name *</label>
                  <input
                    id="cat-title"
                    required
                    placeholder="e.g. EV Charging & Smart Metering"
                    value={newFeature.title}
                    onChange={(e) => setNewFeature((p) => ({ ...p, title: e.target.value }))}
                  />
                </div>

                <div className="field">
                  <label htmlFor="cat-tier">Assigned Minimum Package *</label>
                  <select
                    id="cat-tier"
                    value={newFeature.minimumTier}
                    onChange={(e) =>
                      setNewFeature((p) => ({
                        ...p,
                        minimumTier: e.target.value as PackageTemplateCode,
                      }))
                    }
                  >
                    {CANONICAL_PLANS.map((plan) => (
                      <option key={plan} value={plan}>
                        {formatPlanLabel(plan)}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="cat-category">Module Category</label>
                  <select
                    id="cat-category"
                    value={newFeature.category}
                    onChange={(e) => setNewFeature((p) => ({ ...p, category: e.target.value }))}
                  >
                    {FEATURE_CATEGORIES.map((c) => (
                      <option key={c.code} value={c.code}>
                        {c.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="cat-key">Custom Feature Key (optional)</label>
                  <input
                    id="cat-key"
                    placeholder="Auto-generated if blank (e.g. module.evCharging)"
                    value={newFeature.flagKey ?? ''}
                    onChange={(e) => setNewFeature((p) => ({ ...p, flagKey: e.target.value }))}
                  />
                </div>

                <div className="field full">
                  <label htmlFor="cat-desc">Feature Description *</label>
                  <input
                    id="cat-desc"
                    required
                    placeholder="Describe what this capability provides for Society Admins and Residents..."
                    value={newFeature.description}
                    onChange={(e) => setNewFeature((p) => ({ ...p, description: e.target.value }))}
                  />
                </div>

                <div className="field full">
                  <label style={{ justifyContent: 'flex-start', gap: 9, cursor: 'pointer' }}>
                    <input
                      type="checkbox"
                      style={{ width: 'auto' }}
                      checked={newFeature.syncExistingSocieties}
                      onChange={(e) =>
                        setNewFeature((p) => ({ ...p, syncExistingSocieties: e.target.checked }))
                      }
                    />
                    <span>
                      Immediately unlock this feature for existing societies on{' '}
                      <strong>{formatPlanLabel(newFeature.minimumTier)}</strong> or higher tiers
                    </span>
                  </label>
                </div>

                <div className="field full">
                  <div className="row-actions">
                    <button
                      type="submit"
                      className="btn btn-primary"
                      disabled={busyAction || newFeature.title.trim().length < 3}
                    >
                      <Plus size={14} /> Save &amp; Publish Feature
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost"
                      onClick={() => setCreateOpen(false)}
                    >
                      Cancel
                    </button>
                  </div>
                </div>
              </div>
            </form>
          )}

          <div className="row-actions" style={{ marginBottom: 14, justifyContent: 'space-between' }}>
            <div style={{ position: 'relative', flex: 1, minWidth: 220 }}>
              <Search
                size={15}
                style={{
                  position: 'absolute',
                  left: 11,
                  top: '50%',
                  transform: 'translateY(-50%)',
                  color: '#64748b',
                }}
              />
              <input
                className="search-input"
                style={{ paddingLeft: 34 }}
                placeholder="Real-time search features by name, key, package, or category..."
                value={catalogSearch}
                onChange={(e) => setCatalogSearch(e.target.value)}
              />
            </div>

            <div className="row-actions">
              <select
                className="catalog-tier-select"
                value={tierFilter}
                onChange={(e) => setTierFilter(e.target.value)}
              >
                <option value="ALL">All Packages</option>
                {CANONICAL_PLANS.map((plan) => (
                  <option key={plan} value={plan}>
                    {formatPlanLabel(plan)}
                  </option>
                ))}
              </select>

              <label
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 6,
                  fontSize: 12,
                  color: 'var(--text-secondary)',
                  cursor: 'pointer',
                }}
              >
                <input
                  type="checkbox"
                  checked={syncOnUpdate}
                  onChange={(e) => setSyncOnUpdate(e.target.checked)}
                />
                Auto-sync societies on tier save
              </label>
            </div>
          </div>

          {filteredCatalog.length === 0 ? (
            <div className="empty-state">No product features match your real-time search.</div>
          ) : (
            <div className="stack-list">
              {filteredCatalog.map((item) => {
                const currentTier = normalizePlanCode(item.minimumTier);
                const selectedDraftTier = pendingTierDrafts[item.flagKey] ?? currentTier;
                const tierChanged = selectedDraftTier !== currentTier;

                return (
                  <div key={item.flagKey} className="feature-item">
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div className="society-title-row">
                        <strong>{item.title}</strong>
                        <span className="badge badge-plan" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                          <PackageTierIcon planCode={currentTier} size={11} />
                          {formatTierMinLabel(currentTier)}
                        </span>
                        <span className="badge badge-review" style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                          <CategoryIcon category={item.category} size={11} />
                          {formatCategoryLabel(item.category)}
                        </span>
                        {!item.isSystem && <span className="badge badge-active">Custom Module</span>}
                      </div>
                      <div className="muted" style={{ marginTop: 4 }}>
                        {item.description || 'Society OS configurable capability module.'}
                      </div>
                      <div className="row-actions" style={{ marginTop: 7, gap: 6 }}>
                        <span className="muted" style={{ fontSize: 11 }}>Included in:</span>
                        {(item.includedPackages ?? []).map((pkg) => (
                          <span key={pkg} className="badge badge-neutral" style={{ fontSize: 11 }}>
                            {formatPlanLabel(pkg)}
                          </span>
                        ))}
                      </div>
                    </div>

                    <div className="row-actions" style={{ flexShrink: 0 }}>
                      <select
                        className="catalog-tier-select"
                        aria-label={`Package tier for ${item.title}`}
                        value={selectedDraftTier}
                        onChange={(e) =>
                          setPendingTierDrafts((prev) => ({
                            ...prev,
                            [item.flagKey]: e.target.value as PackageTemplateCode,
                          }))
                        }
                      >
                        {CANONICAL_PLANS.map((plan) => (
                          <option key={plan} value={plan}>
                            {formatPlanLabel(plan)}
                          </option>
                        ))}
                      </select>

                      {tierChanged && (
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          disabled={busyAction}
                          onClick={() => void handleSaveTierAssignment(item)}
                        >
                          <Check size={13} /> Save
                        </button>
                      )}

                      <button
                        type="button"
                        className="btn btn-ghost btn-sm"
                        title="Edit feature title, description & package"
                        onClick={() =>
                          setEditingFeature({
                            flagKey: item.flagKey,
                            title: item.title,
                            description: item.description,
                            category: item.category || 'MODULE',
                            minimumTier: currentTier,
                            syncExistingSocieties: syncOnUpdate,
                          })
                        }
                      >
                        <Pencil size={13} />
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {subTab === 'commercial' && (
        <div className="card card-elevated">
          <div className="panel-header">
            <div>
              <h2>Commercial Visibility &amp; Feature Policies</h2>
              <p className="muted">
                Manage rollout pricing visibility, upgrade callouts, and global platform behaviors across mobile &amp; web apps.
              </p>
            </div>
            <span className="badge badge-plan">
              <ToggleRight size={12} /> Environment Policy
            </span>
          </div>

          <div style={{ position: 'relative', marginBottom: 14 }}>
            <Search
              size={15}
              style={{
                position: 'absolute',
                left: 11,
                top: '50%',
                transform: 'translateY(-50%)',
                color: '#64748b',
              }}
            />
            <input
              className="search-input"
              style={{ paddingLeft: 34 }}
              placeholder="Real-time search commercial rollout switches..."
              value={commercialSearch}
              onChange={(e) => setCommercialSearch(e.target.value)}
            />
          </div>

          {platformScoped.length === 0 ? (
            <div className="empty-state">
              No global commercial policies match your search.
            </div>
          ) : (
            <div className="stack-list">
              {platformScoped.map((flag, idx) => {
                const copy = formatGlobalFlag(flag.flagKey, flag.description);
                return (
                  <div
                    key={flag.id}
                    className="feature-item stagger-item"
                    style={{ animationDelay: `${idx * 35}ms` }}
                  >
                    <div>
                      <div className="society-title-row">
                        <strong>{copy.title}</strong>
                        <span className="badge badge-plan">{copy.group}</span>
                        <span className="badge badge-review" style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                          <CategoryIcon category={flag.category} size={11} />
                          {formatCategoryLabel(flag.category)}
                        </span>
                        <span
                          className={`badge ${
                            flag.enabled ? 'badge-active' : 'badge-suspended'
                          }`}
                        >
                          {flag.enabled ? 'Enabled' : 'Disabled'}
                        </span>
                      </div>
                      <div className="muted" style={{ marginTop: 4 }}>
                        {copy.description}
                      </div>
                    </div>
                    <button
                      type="button"
                      role="switch"
                      aria-checked={flag.enabled}
                      aria-label={`Toggle ${copy.title}`}
                      className={`switch-btn ${flag.enabled ? 'on' : ''}`}
                      disabled={busyAction}
                      onClick={() =>
                        void onToggleGlobalFlag(flag.flagKey, copy.title, !flag.enabled)
                      }
                    >
                      <span className="switch-thumb" />
                    </button>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {editingFeature && (
        <div className="modal-backdrop" onClick={() => setEditingFeature(null)}>
          <div className="modal-dialog" style={{ maxWidth: 520 }} onClick={(e) => e.stopPropagation()}>
            <div className="panel-header" style={{ marginBottom: 12 }}>
              <div>
                <h3 style={{ margin: 0 }}>Edit Feature &amp; Package Assignment</h3>
                <p className="muted" style={{ marginTop: 2 }}>
                  Key: <code>{editingFeature.flagKey}</code>
                </p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setEditingFeature(null)}
              >
                <X size={15} />
              </button>
            </div>

            <form onSubmit={handleEditSave} className="stack">
              <div className="field">
                <label>Feature Title *</label>
                <input
                  required
                  value={editingFeature.title}
                  onChange={(e) =>
                    setEditingFeature((p) => (p ? { ...p, title: e.target.value } : null))
                  }
                />
              </div>

              <div className="form-grid">
                <div className="field">
                  <label>Minimum Package Tier *</label>
                  <select
                    value={editingFeature.minimumTier}
                    onChange={(e) =>
                      setEditingFeature((p) =>
                        p ? { ...p, minimumTier: e.target.value as PackageTemplateCode } : null,
                      )
                    }
                  >
                    {CANONICAL_PLANS.map((plan) => (
                      <option key={plan} value={plan}>
                        {formatPlanLabel(plan)}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="field">
                  <label>Category</label>
                  <select
                    value={editingFeature.category}
                    onChange={(e) =>
                      setEditingFeature((p) => (p ? { ...p, category: e.target.value } : null))
                    }
                  >
                    {FEATURE_CATEGORIES.map((c) => (
                      <option key={c.code} value={c.code}>
                        {c.label}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div className="field">
                <label>Description</label>
                <textarea
                  rows={3}
                  value={editingFeature.description}
                  onChange={(e) =>
                    setEditingFeature((p) => (p ? { ...p, description: e.target.value } : null))
                  }
                />
              </div>

              <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 12.5 }}>
                <input
                  type="checkbox"
                  checked={editingFeature.syncExistingSocieties}
                  onChange={(e) =>
                    setEditingFeature((p) =>
                      p ? { ...p, syncExistingSocieties: e.target.checked } : null,
                    )
                  }
                />
                Sync updated tier access to all existing active societies immediately
              </label>

              <div className="row-actions" style={{ justifyContent: 'flex-end', marginTop: 8 }}>
                <button
                  type="button"
                  className="btn btn-ghost"
                  onClick={() => setEditingFeature(null)}
                >
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={busyAction}>
                  <Check size={14} /> Save Feature Assignment
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
