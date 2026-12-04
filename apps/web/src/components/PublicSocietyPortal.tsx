import { useEffect, useMemo, useState, type FormEvent } from 'react';
import {
  Building2,
  Check,
  CheckCircle2,
  ClipboardList,
  Compass,
  GitFork,
  Landmark,
  Lock,
  MapPin,
  Rocket,
  Search,
  Send,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  UserCheck,
  Wand2,
} from 'lucide-react';
import { webApi } from '../api';
import { formatCategoryLabel } from '../display';
import { PackageTierIcon } from '../icons';
import type { CreateOnboardingPayload, PackageTemplateCode, PublicSocietyItem } from '../types';
import {
  isValidEmail,
  isValidIndianMobile,
  normalizeIndianMobile,
  parseBuildingNamesList,
  slugifySocietyName,
} from '../validation';

const INITIAL_FORM: CreateOnboardingPayload = {
  societyName: '',
  societyType: 'RESIDENTIAL_APARTMENT',
  city: '',
  state: '',
  address: '',
  numberOfTowersWings: 2,
  approximateUnitCount: 120,
  primaryContactName: '',
  primaryContactMobile: '',
  primaryContactEmail: '',
  initialAdminEmail: '',
  enabledModuleTemplate: 'FULL_ENTERPRISE',
  buildingNamesText: '',
  notes: '',
};

const PACKAGE_OPTIONS: ReadonlyArray<{
  code: PackageTemplateCode;
  label: string;
  badge?: string;
  summary: string;
}> = [
  {
    code: 'FREE_LAUNCH',
    label: 'Free Launch',
    summary: 'Complete launch suite unlocked for pilot committees',
  },
  {
    code: 'STARTER',
    label: 'Starter',
    summary: 'Gate Security, Visitor Pass, Helpdesk & Basic Ledger',
  },
  {
    code: 'GROWTH',
    label: 'Growth',
    summary: 'Starter + Clubhouse Amenities, Vault & AGM Governance',
  },
  {
    code: 'PRO',
    label: 'Professional',
    badge: 'Popular',
    summary: 'Growth + Emergency SOS, Marketplace & Audit Reports',
  },
  {
    code: 'FULL_ENTERPRISE',
    label: 'Enterprise',
    badge: 'Recommended',
    summary: 'Full Suite + ANPR Boom Barrier, FASTag & Biometric IoT',
  },
];

export function PublicSocietyPortal() {
  const [form, setForm] = useState<CreateOnboardingPayload>(INITIAL_FORM);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submittedRef, setSubmittedRef] = useState<string | null>(null);

  const [search, setSearch] = useState('');
  const [societies, setSocieties] = useState<PublicSocietyItem[]>([]);
  const [loadingDirectory, setLoadingDirectory] = useState(false);

  const customBuildings = useMemo(
    () => parseBuildingNamesList(form.buildingNamesText),
    [form.buildingNamesText],
  );

  const previewBuildings = useMemo(() => {
    if (customBuildings.length > 0) return customBuildings;
    const count = Math.min(Math.max(1, form.numberOfTowersWings), 6);
    return Array.from({ length: count }, (_, idx) => `Tower ${String.fromCharCode(65 + idx)}`);
  }, [customBuildings, form.numberOfTowersWings]);

  const selectedPackage = useMemo(
    () => PACKAGE_OPTIONS.find((pkg) => pkg.code === form.enabledModuleTemplate) ?? PACKAGE_OPTIONS[4],
    [form.enabledModuleTemplate],
  );

  const validation = useMemo(() => {
    const mobileOk = !form.primaryContactMobile || isValidIndianMobile(form.primaryContactMobile);
    const emailOk = !form.primaryContactEmail || isValidEmail(form.primaryContactEmail);
    const missingFields: string[] = [];
    if (form.societyName.trim().length < 3) missingFields.push('Society Name');
    if (form.city.trim().length < 2) missingFields.push('City');
    if (form.state.trim().length < 2) missingFields.push('State');
    if (form.primaryContactName.trim().length < 2) missingFields.push('Admin Name');
    if (!isValidIndianMobile(form.primaryContactMobile)) missingFields.push('10-digit Admin Mobile');
    if (!isValidEmail(form.primaryContactEmail)) missingFields.push('Admin Email');

    return { mobileOk, emailOk, missingFields, ready: missingFields.length === 0 };
  }, [form]);

  const loadDirectory = async (query: string) => {
    setLoadingDirectory(true);
    try {
      const data = await webApi.getPublicSocieties(query);
      setSocieties(data.items ?? []);
    } catch {
      setSocieties([]);
    } finally {
      setLoadingDirectory(false);
    }
  };

  useEffect(() => {
    const timer = setTimeout(() => {
      void loadDirectory(search.trim());
    }, 220);
    return () => clearTimeout(timer);
  }, [search]);

  const filteredSocieties = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return societies;
    return societies.filter(
      (soc) =>
        soc.name.toLowerCase().includes(q) ||
        soc.city.toLowerCase().includes(q) ||
        soc.state.toLowerCase().includes(q),
    );
  }, [societies, search]);

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validation.ready) {
      setError(`Please complete: ${validation.missingFields.join(', ')}.`);
      return;
    }
    setError(null);
    setSubmittedRef(null);
    setSubmitting(true);
    try {
      const draft = await webApi.submitPublicSocietyRequest({
        ...form,
        primaryContactMobile: normalizeIndianMobile(form.primaryContactMobile),
        initialAdminEmail: (form.initialAdminEmail || form.primaryContactEmail).trim(),
      });
      setSubmittedRef(`${draft.society_name} (${draft.city}) — Reference ID: ${draft.id}`);
      setForm(INITIAL_FORM);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to submit registration request');
    } finally {
      setSubmitting(false);
    }
  };

  const applySampleCommunity = () => {
    setError(null);
    setForm({
      societyName: 'Aurelia Crest Residences CHS',
      societyType: 'RESIDENTIAL_APARTMENT',
      city: 'Bengaluru',
      state: 'Karnataka',
      address: '14th Main Road, HAL 2nd Stage, Indiranagar, Bengaluru 560008',
      numberOfTowersWings: 4,
      approximateUnitCount: 240,
      primaryContactName: 'Siddharth Mehta',
      primaryContactMobile: '9820145678',
      primaryContactEmail: 'secretary@aureliacrest.in',
      initialAdminEmail: 'secretary@aureliacrest.in',
      enabledModuleTemplate: 'FULL_ENTERPRISE',
      buildingNamesText: 'Ashwa, Shastra, Kanha, Kanhaiya',
      buildingNames: ['Ashwa', 'Shastra', 'Kanha', 'Kanhaiya'],
      notes: '',
    });
  };

  return (
    <div className="onboarding-shell anim-enter">
      {/* Premium Architectural Hero */}
      <section className="onboarding-hero">
        <div className="onboarding-hero-top">
          <div>
            <div className="onboarding-hero-kicker">
              <Wand2 size={12} /> Verified Community Provisioning
            </div>
            <h2>Launch Your Community on Society OS</h2>
            <p className="onboarding-hero-sub">
              Submit your housing society or commercial complex dossier for Product Owner provisioning. Upon approval, your managing committee receives instant OTP access across iOS, Android, and Web.
            </p>
          </div>
          <button
            type="button"
            className="btn btn-topbar"
            onClick={applySampleCommunity}
            title="Preview with realistic luxury society details"
          >
            <Sparkles size={14} /> Auto-Fill Sample Dossier
          </button>
        </div>

        <div className="onboarding-trust-row">
          <span className="onboarding-trust-pill">
            <ShieldCheck size={14} /> PBKDF2 + AES-256-GCM Encrypted Document Vault
          </span>
          <span className="onboarding-trust-pill">
            <GitFork size={14} /> Custom Building Naming (Ashwa, Shastra, Solstice...)
          </span>
          <span className="onboarding-trust-pill">
            <Lock size={14} /> Multi-Tenant Schema &amp; Ledger Isolation
          </span>
        </div>
      </section>

      <div className="onboarding-grid">
        {/* Left: Structured Multi-Section Registration Form */}
        <div className="card card-elevated onboarding-form-card">
          <div className="panel-header" style={{ marginBottom: 12 }}>
            <div>
              <h2 style={{ margin: 0, fontSize: 20 }}>Community Registration Dossier</h2>
              <p className="muted" style={{ marginTop: 4 }}>
                Provisions custom tower/wing hierarchy, double-entry maintenance ledger, and initial Society Admin role.
              </p>
            </div>
            {form.societyName.trim() && (
              <span className="badge badge-plan">
                {slugifySocietyName(form.societyName) || '...'}
              </span>
            )}
          </div>

          {error && (
            <div className="alert alert-error">
              <ShieldAlert size={18} style={{ flexShrink: 0, marginTop: 1 }} />
              <span>{error}</span>
            </div>
          )}
          {submittedRef && (
            <div className="alert alert-success">
              <CheckCircle2 size={18} style={{ flexShrink: 0, marginTop: 1 }} />
              <span>
                Onboarding dossier logged: <strong>{submittedRef}</strong>. Once activated by the Product Owner, the designated officer can sign in via OTP as Society Admin.
              </span>
            </div>
          )}

          <form onSubmit={handleSubmit}>
            {/* Section 1: Identity & Location */}
            <div className="onboarding-section first">
              <div className="onboarding-section-head">
                <div className="onboarding-section-title">
                  <span className="onboarding-step-num">1</span>
                  Community Identity &amp; Address
                </div>
                <span className="muted">Required legal &amp; city metadata</span>
              </div>

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="pub-name">
                    <span>Society / Complex Name *</span>
                    {form.societyName && (
                      <span
                        className={`field-check ${
                          form.societyName.trim().length >= 3 ? 'valid' : 'invalid'
                        }`}
                      >
                        {form.societyName.trim().length >= 3 ? 'Valid' : 'Min 3 chars'}
                      </span>
                    )}
                  </label>
                  <input
                    id="pub-name"
                    required
                    placeholder="e.g. Aurelia Crest Residences CHS"
                    value={form.societyName}
                    onChange={(e) => setForm((prev) => ({ ...prev, societyName: e.target.value }))}
                  />
                </div>

                <div className="field">
                  <label htmlFor="pub-type">Community Classification</label>
                  <select
                    id="pub-type"
                    value={form.societyType}
                    onChange={(e) => setForm((prev) => ({ ...prev, societyType: e.target.value }))}
                  >
                    <option value="RESIDENTIAL_APARTMENT">Residential Apartment</option>
                    <option value="GATED_COMMUNITY">Gated Villa Enclave</option>
                    <option value="COOPERATIVE_CHS">Co-operative Housing Society</option>
                    <option value="MIXED_USE">Mixed-Use / Township Complex</option>
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="pub-city">City *</label>
                  <input
                    id="pub-city"
                    required
                    placeholder="e.g. Bengaluru or Mumbai"
                    value={form.city}
                    onChange={(e) => setForm((prev) => ({ ...prev, city: e.target.value }))}
                  />
                </div>

                <div className="field">
                  <label htmlFor="pub-state">State *</label>
                  <input
                    id="pub-state"
                    required
                    placeholder="e.g. Karnataka"
                    value={form.state}
                    onChange={(e) => setForm((prev) => ({ ...prev, state: e.target.value }))}
                  />
                </div>

                <div className="field full">
                  <label htmlFor="pub-address">Registered Street Address</label>
                  <input
                    id="pub-address"
                    placeholder="e.g. 14th Main Road, Indiranagar, Bengaluru 560008"
                    value={form.address}
                    onChange={(e) => setForm((prev) => ({ ...prev, address: e.target.value }))}
                  />
                </div>
              </div>
            </div>

            {/* Section 2: Architecture & Custom Naming */}
            <div className="onboarding-section">
              <div className="onboarding-section-head">
                <div className="onboarding-section-title">
                  <span className="onboarding-step-num">2</span>
                  Architectural Layout &amp; Building Names
                </div>
                <span className="muted">Supports custom cultural or tower names</span>
              </div>

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="pub-towers">Buildings / Towers / Wings *</label>
                  <input
                    id="pub-towers"
                    type="number"
                    min={1}
                    max={25}
                    value={form.numberOfTowersWings}
                    onChange={(e) =>
                      setForm((prev) => ({
                        ...prev,
                        numberOfTowersWings: Math.max(1, Number(e.target.value) || 1),
                      }))
                    }
                  />
                </div>

                <div className="field">
                  <label htmlFor="pub-units">Declared Units / Suites *</label>
                  <input
                    id="pub-units"
                    type="number"
                    min={1}
                    value={form.approximateUnitCount}
                    onChange={(e) =>
                      setForm((prev) => ({
                        ...prev,
                        approximateUnitCount: Math.max(1, Number(e.target.value) || 1),
                      }))
                    }
                  />
                </div>

                <div className="field full">
                  <label htmlFor="pub-bnames">
                    <span>Custom Building / Wing Names (optional)</span>
                    {customBuildings.length > 0 && (
                      <span className="field-check valid">
                        {customBuildings.length} custom nodes
                      </span>
                    )}
                  </label>
                  <input
                    id="pub-bnames"
                    placeholder="e.g. Ashwa, Shastra, Kanha, Kanhaiya (leave blank for Tower A, B...)"
                    value={form.buildingNamesText ?? ''}
                    onChange={(e) => {
                      const text = e.target.value;
                      const parsed = parseBuildingNamesList(text);
                      setForm((prev) => ({
                        ...prev,
                        buildingNamesText: text,
                        buildingNames: parsed,
                        numberOfTowersWings:
                          parsed.length > 0 ? parsed.length : prev.numberOfTowersWings,
                      }));
                    }}
                  />
                  {customBuildings.length > 0 && (
                    <div className="row-actions" style={{ marginTop: 6 }}>
                      {customBuildings.map((bname) => (
                        <span key={bname} className="badge badge-plan">
                          {bname}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            </div>

            {/* Section 3: Officer Credentials & Plan */}
            <div className="onboarding-section">
              <div className="onboarding-section-head">
                <div className="onboarding-section-title">
                  <span className="onboarding-step-num">3</span>
                  Designated Officer &amp; Platform Suite
                </div>
                <span className="muted">Receives initial Society Admin OTP</span>
              </div>

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="pub-contact-name">Designated Officer Name *</label>
                  <input
                    id="pub-contact-name"
                    required
                    placeholder="e.g. Siddharth Mehta"
                    value={form.primaryContactName}
                    onChange={(e) =>
                      setForm((prev) => ({ ...prev, primaryContactName: e.target.value }))
                    }
                  />
                </div>

                <div className="field">
                  <label htmlFor="pub-contact-mobile">
                    <span>Admin Mobile (10 digits) *</span>
                    {form.primaryContactMobile && (
                      <span className={`field-check ${validation.mobileOk ? 'valid' : 'invalid'}`}>
                        {validation.mobileOk ? 'Valid' : '10 digits (6-9)'}
                      </span>
                    )}
                  </label>
                  <input
                    id="pub-contact-mobile"
                    required
                    className={
                      form.primaryContactMobile && !validation.mobileOk ? 'input-invalid' : ''
                    }
                    placeholder="e.g. 9820145678"
                    value={form.primaryContactMobile}
                    onChange={(e) =>
                      setForm((prev) => ({ ...prev, primaryContactMobile: e.target.value }))
                    }
                  />
                </div>

                <div className="field full">
                  <label htmlFor="pub-contact-email">
                    <span>Official Committee Email *</span>
                    {form.primaryContactEmail && (
                      <span className={`field-check ${validation.emailOk ? 'valid' : 'invalid'}`}>
                        {validation.emailOk ? 'Valid' : 'Invalid email'}
                      </span>
                    )}
                  </label>
                  <input
                    id="pub-contact-email"
                    type="email"
                    required
                    className={
                      form.primaryContactEmail && !validation.emailOk ? 'input-invalid' : ''
                    }
                    placeholder="secretary@aureliacrest.in"
                    value={form.primaryContactEmail}
                    onChange={(e) =>
                      setForm((prev) => ({
                        ...prev,
                        primaryContactEmail: e.target.value,
                        initialAdminEmail: e.target.value,
                      }))
                    }
                  />
                </div>

                <div className="field full">
                  <label>Select Platform Capability Suite</label>
                  <div className="onboarding-pkg-grid">
                    {PACKAGE_OPTIONS.map((pkg) => {
                      const active = form.enabledModuleTemplate === pkg.code;
                      return (
                        <button
                          key={pkg.code}
                          type="button"
                          className={`onboarding-pkg-card ${active ? 'active' : ''}`}
                          onClick={() =>
                            setForm((prev) => ({ ...prev, enabledModuleTemplate: pkg.code }))
                          }
                        >
                          <div className="onboarding-pkg-top">
                            <span className="onboarding-pkg-title" style={{ display: 'inline-flex', alignItems: 'center', gap: 7 }}>
                              <PackageTierIcon planCode={pkg.code} size={15} />
                              {pkg.label}
                            </span>
                            {pkg.badge ? (
                              <span className="onboarding-pkg-tag">{pkg.badge}</span>
                            ) : active ? (
                              <Check size={14} color="#4f46e5" />
                            ) : null}
                          </div>
                          <div className="onboarding-pkg-desc">{pkg.summary}</div>
                        </button>
                      );
                    })}
                  </div>
                </div>

                <div className="field full" style={{ marginTop: 6 }}>
                  <button
                    className="btn btn-primary submit-cta-btn"
                    type="submit"
                    disabled={submitting || !validation.ready}
                  >
                    <Send size={15} />
                    {submitting
                      ? 'Submitting Onboarding Dossier...'
                      : 'Request Society Onboarding'}
                  </button>
                  {!validation.ready && (
                    <div className="muted" style={{ marginTop: 6, fontSize: 11.5 }}>
                      Remaining required fields: {validation.missingFields.join(' · ')}
                    </div>
                  )}
                </div>
              </div>
            </div>
          </form>
        </div>

        {/* Right Rail: Live Provisioning Preview + Verified Directory */}
        <div className="onboarding-rail">
          <div className="onboarding-blueprint-card">
            <div className="panel-header" style={{ marginBottom: 4 }}>
              <div>
                <h3 style={{ margin: 0, fontSize: 16, display: 'inline-flex', alignItems: 'center', gap: 7 }}>
                  <Compass size={16} color="#4f46e5" /> Live Provisioning Blueprint
                </h3>
                <p className="muted" style={{ marginTop: 2 }}>
                  Real-time preview of what gets created on approval
                </p>
              </div>
              <span className="badge badge-plan" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                <PackageTierIcon planCode={selectedPackage.code} size={12} /> {selectedPackage.label}
              </span>
            </div>

            <div className="blueprint-summary-box">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                <strong style={{ fontSize: 15 }}>
                  {form.societyName.trim() || 'Aurelia Crest Residences CHS'}
                </strong>
                <span className="badge badge-active">
                  {formatCategoryLabel(form.societyType)}
                </span>
              </div>
              <div className="muted" style={{ display: 'flex', alignItems: 'center', gap: 5 }}>
                <MapPin size={12} />
                {form.city.trim() || 'Bengaluru'}, {form.state.trim() || 'Karnataka'}
              </div>

              <div className="blueprint-metrics">
                <div className="blueprint-metric">
                  <strong>{previewBuildings.length}</strong>
                  <span>Buildings</span>
                </div>
                <div className="blueprint-metric">
                  <strong>{form.approximateUnitCount}</strong>
                  <span>Declared Units</span>
                </div>
                <div className="blueprint-metric">
                  <strong>OTP</strong>
                  <span>Instant Admin</span>
                </div>
              </div>

              <div>
                <div className="muted" style={{ fontSize: 11.5, marginBottom: 6 }}>
                  {customBuildings.length > 0 ? 'Custom Building Hierarchy' : 'Auto-Seeded Building Hierarchy'}
                </div>
                <div className="row-actions">
                  {previewBuildings.map((b) => (
                    <span key={b} className="badge badge-neutral">
                      {b}
                    </span>
                  ))}
                </div>
              </div>
            </div>

            <div className="onboarding-steps">
              <div className="onboarding-step-row">
                <span className="onboarding-step-dot">
                  <ClipboardList size={12} />
                </span>
                <div>
                  <strong>1. Dossier Submitted</strong>
                  <div className="muted">Stored with encrypted metadata &amp; custom building list.</div>
                </div>
              </div>
              <div className="onboarding-step-row">
                <span className="onboarding-step-dot">
                  <UserCheck size={12} />
                </span>
                <div>
                  <strong>2. Product Owner Verification</strong>
                  <div className="muted">Entitlements &amp; subscription tier reviewed &amp; provisioned.</div>
                </div>
              </div>
              <div className="onboarding-step-row">
                <span className="onboarding-step-dot">
                  <Rocket size={12} />
                </span>
                <div>
                  <strong>3. Committee Goes Live</strong>
                  <div className="muted">Designated officer signs in immediately with OTP on mobile.</div>
                </div>
              </div>
            </div>
          </div>

          <div className="card" style={{ borderRadius: 18, padding: 22 }}>
            <div className="panel-header" style={{ marginBottom: 12 }}>
              <div>
                <h3 style={{ margin: 0, fontSize: 16, display: 'inline-flex', alignItems: 'center', gap: 7 }}>
                  <Landmark size={16} color="#059669" /> Verified Society Directory
                </h3>
                <p className="muted" style={{ marginTop: 2 }}>
                  Active communities live on Society OS
                </p>
              </div>
              <span className="badge badge-active">{filteredSocieties.length} Live</span>
            </div>

            <div className="row-actions" style={{ marginBottom: 14 }}>
              <div style={{ position: 'relative', flex: 1 }}>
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
                  placeholder="Type to search live communities by name, city, or state..."
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                />
              </div>
              {search && (
                <button className="btn btn-ghost" type="button" onClick={() => setSearch('')}>
                  Clear
                </button>
              )}
            </div>

            {loadingDirectory ? (
              <div className="stack-list">
                {[0, 1, 2].map((i) => (
                  <div key={i} className="skeleton-block" style={{ height: 66 }} />
                ))}
              </div>
            ) : filteredSocieties.length === 0 ? (
              <div className="empty-state">
                <Building2 size={24} style={{ marginBottom: 6 }} />
                <div>No active verified communities match your search.</div>
              </div>
            ) : (
              <div className="society-list">
                {filteredSocieties.map((soc, idx) => (
                  <div
                    key={soc.id}
                    className="directory-card-item stagger-item"
                    style={{ animationDelay: `${idx * 35}ms` }}
                  >
                    <div className="directory-avatar">
                      <Building2 size={18} />
                    </div>
                    <div className="society-item-main">
                      <div className="society-title-row">
                        <strong>{soc.name}</strong>
                        <span className="badge badge-active">Verified</span>
                      </div>
                      <div className="society-meta-row">
                        <span>
                          <MapPin size={12} style={{ verticalAlign: 'middle', marginRight: 3 }} />
                          {soc.city}, {soc.state}
                        </span>
                        <span>&middot;</span>
                        <span>{soc.totalUnits} declared units</span>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
