import { useEffect, useState, type FormEvent } from 'react';
import { webApi } from '../api';
import type { CreateOnboardingPayload, PackageTemplateCode, PublicSocietyItem } from '../types';

const INITIAL_FORM: CreateOnboardingPayload = {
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
  notes: '',
};

const PACKAGE_OPTIONS: ReadonlyArray<{ code: PackageTemplateCode; label: string; summary: string }> = [
  { code: 'FREE_LAUNCH', label: 'Free Launch', summary: 'All 13 modules unlocked' },
  { code: 'STARTER', label: 'Starter', summary: 'Gate, Helpdesk, Billing, Notices' },
  { code: 'GROWTH', label: 'Growth', summary: '+ Facilities, Docs, NOC, Governance' },
  { code: 'PRO', label: 'Pro', summary: '+ SOS Panic, Marketplace' },
  { code: 'FULL_ENTERPRISE', label: 'Enterprise', summary: '+ ANPR, Barriers, IoT Hardware' },
];

export function PublicSocietyPortal() {
  const [form, setForm] = useState<CreateOnboardingPayload>(INITIAL_FORM);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submittedRef, setSubmittedRef] = useState<string | null>(null);

  const [search, setSearch] = useState('');
  const [societies, setSocieties] = useState<PublicSocietyItem[]>([]);
  const [loadingDirectory, setLoadingDirectory] = useState(false);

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
    void loadDirectory('');
  }, []);

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setSubmittedRef(null);
    setSubmitting(true);
    try {
      const draft = await webApi.submitPublicSocietyRequest({
        ...form,
        initialAdminEmail: form.initialAdminEmail || form.primaryContactEmail,
      });
      setSubmittedRef(`${draft.society_name} (${draft.city}) — Request ID: ${draft.id}`);
      setForm(INITIAL_FORM);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to submit registration request');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="stack">
      <div className="inspector-hero">
        <div>
          <h3>Launch Your Housing Society on Society OS</h3>
          <div className="muted-light">
            Submit society details (e.g. Gokhale Park, Nashik or Rohan Ananta, Pune). Once reviewed &amp; provisioned,
            your committee gets instant OTP login access in the SocietyOS mobile app.
          </div>
        </div>
        <span className="badge badge-plan">SELF-ONBOARDING PORTAL</span>
      </div>

      <div className="split-layout">
        <div className="card card-elevated">
          <div className="section-header">
            <div>
              <h2>Society Registration Request</h2>
              <span className="muted">Provisioned by Product Owner with towers, ledger &amp; Society Admin account</span>
            </div>
          </div>

          {error && <div className="alert alert-error">{error}</div>}
          {submittedRef && (
            <div className="alert alert-success">
              <span>
                Onboarding submitted: <strong>{submittedRef}</strong>. Once activated by the Product Owner, the
                designated contact can sign in via OTP on mobile as <code>SOCIETY_ADMIN</code>.
              </span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="form-grid">
            <div className="field">
              <label htmlFor="pub-name">Society Name *</label>
              <input
                id="pub-name"
                required
                placeholder="e.g. Gokhale Park"
                value={form.societyName}
                onChange={(e) => setForm((prev) => ({ ...prev, societyName: e.target.value }))}
              />
            </div>

            <div className="field">
              <label htmlFor="pub-type">Community Type</label>
              <select
                id="pub-type"
                value={form.societyType}
                onChange={(e) => setForm((prev) => ({ ...prev, societyType: e.target.value }))}
              >
                <option value="RESIDENTIAL_APARTMENT">Residential Apartment</option>
                <option value="GATED_COMMUNITY">Gated Villa Community</option>
                <option value="COOPERATIVE_CHS">Co-operative Housing Society</option>
                <option value="MIXED_USE">Mixed-Use Township</option>
              </select>
            </div>

            <div className="field">
              <label htmlFor="pub-city">City *</label>
              <input
                id="pub-city"
                required
                placeholder="e.g. Nashik / Pune"
                value={form.city}
                onChange={(e) => setForm((prev) => ({ ...prev, city: e.target.value }))}
              />
            </div>

            <div className="field">
              <label htmlFor="pub-state">State *</label>
              <input
                id="pub-state"
                required
                value={form.state}
                onChange={(e) => setForm((prev) => ({ ...prev, state: e.target.value }))}
              />
            </div>

            <div className="field full">
              <label htmlFor="pub-address">Full Street Address</label>
              <input
                id="pub-address"
                placeholder="Road, locality, landmark, PIN"
                value={form.address}
                onChange={(e) => setForm((prev) => ({ ...prev, address: e.target.value }))}
              />
            </div>

            <div className="field">
              <label htmlFor="pub-towers">Towers / Wings</label>
              <input
                id="pub-towers"
                type="number"
                min={1}
                max={20}
                value={form.numberOfTowersWings}
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, numberOfTowersWings: Number(e.target.value) || 1 }))
                }
              />
            </div>

            <div className="field">
              <label htmlFor="pub-units">Approximate Flats / Units</label>
              <input
                id="pub-units"
                type="number"
                min={1}
                value={form.approximateUnitCount}
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, approximateUnitCount: Number(e.target.value) || 1 }))
                }
              />
            </div>

            <div className="field">
              <label htmlFor="pub-contact-name">Designated Admin Name *</label>
              <input
                id="pub-contact-name"
                required
                placeholder="Secretary / Chairperson Name"
                value={form.primaryContactName}
                onChange={(e) => setForm((prev) => ({ ...prev, primaryContactName: e.target.value }))}
              />
            </div>

            <div className="field">
              <label htmlFor="pub-contact-mobile">Admin Mobile (10 digits) *</label>
              <input
                id="pub-contact-mobile"
                required
                placeholder="e.g. 9822001122"
                value={form.primaryContactMobile}
                onChange={(e) => setForm((prev) => ({ ...prev, primaryContactMobile: e.target.value }))}
              />
            </div>

            <div className="field full">
              <label htmlFor="pub-contact-email">Admin Email *</label>
              <input
                id="pub-contact-email"
                type="email"
                required
                placeholder="admin@society.in"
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
              <label>Select Requested Feature Package</label>
              <div className="package-grid" style={{ marginBottom: 0 }}>
                {PACKAGE_OPTIONS.map((pkg) => (
                  <button
                    key={pkg.code}
                    type="button"
                    className={`package-card-btn ${form.enabledModuleTemplate === pkg.code ? 'active' : ''}`}
                    onClick={() =>
                      setForm((prev) => ({ ...prev, enabledModuleTemplate: pkg.code }))
                    }
                  >
                    <div className="pkg-name">{pkg.label}</div>
                    <div className="pkg-sub">{pkg.summary}</div>
                  </button>
                ))}
              </div>
            </div>

            <div className="field full" style={{ marginTop: 4 }}>
              <button className="btn btn-primary" type="submit" disabled={submitting}>
                {submitting ? 'Submitting Onboarding Request...' : 'Submit Society Onboarding Request'}
              </button>
            </div>
          </form>
        </div>

        <div className="card">
          <div className="section-header">
            <div>
              <h3>Verified Society Directory</h3>
              <span className="muted">Active communities live on Society OS mobile &amp; web</span>
            </div>
            <span className="badge badge-active">{societies.length} LIVE</span>
          </div>

          <form
            className="row-actions"
            style={{ marginBottom: 14 }}
            onSubmit={(e) => {
              e.preventDefault();
              void loadDirectory(search);
            }}
          >
            <input
              className="search-input"
              style={{ flex: 1 }}
              placeholder="Search by society name, Nashik, Pune..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
            <button className="btn btn-ghost" type="submit">
              Search
            </button>
          </form>

          {loadingDirectory ? (
            <p className="muted">Loading communities directory...</p>
          ) : societies.length === 0 ? (
            <p className="muted">No matching societies found.</p>
          ) : (
            <div className="society-list">
              {societies.map((soc) => (
                <div key={soc.id} className="society-item" style={{ cursor: 'default' }}>
                  <div className="society-item-main">
                    <div className="society-title-row">
                      <strong>{soc.name}</strong>
                      <span className="badge badge-active">VERIFIED</span>
                    </div>
                    <div className="society-meta-row">
                      <span>
                        {soc.city}, {soc.state}
                      </span>
                      <span>&middot;</span>
                      <span>{soc.totalUnits} units</span>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
