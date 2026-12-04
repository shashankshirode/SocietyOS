import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  Activity,
  ArrowRight,
  Building2,
  CheckCircle2,
  ClipboardList,
  Compass,
  Globe,
  Globe2,
  KeyRound,
  Landmark,
  LayoutDashboard,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
  RefreshCw,
  Rocket,
  ShieldAlert,
  ShieldCheck,
  ToggleRight,
} from 'lucide-react';
import { setAuthToken, webApi } from './api';
import { ProductOwnerConsole, type ConsoleSection } from './components/ProductOwnerConsole';
import { PublicSocietyPortal } from './components/PublicSocietyPortal';
import type { AuthSession } from './types';
import { isValidIndianMobile, normalizeIndianMobile } from './validation';

const SESSION_STORAGE_KEY = 'societyos_po_session_v1';

type AppRoute = 'console' | 'public';

function loadStoredSession(): AuthSession | null {
  try {
    const raw = sessionStorage.getItem(SESSION_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as AuthSession;
    if (!parsed?.token || !parsed.isPlatformAdmin) return null;
    return parsed;
  } catch {
    return null;
  }
}

const SECTION_META: Record<ConsoleSection, { title: string; subtitle: string }> = {
  overview: {
    title: 'Command Overview',
    subtitle: 'Live multi-tenant society metrics, package distribution & onboarding queue',
  },
  societies: {
    title: 'Societies & Access',
    subtitle: 'Manage communities, module entitlements, package plans, towers & Society Admins',
  },
  onboarding: {
    title: 'Provision & Onboarding',
    subtitle: 'Review registration requests or provision new housing societies with one click',
  },
  governance: {
    title: 'Platform Controls',
    subtitle: 'Manage global commercial policies & rollout behavior across all mobile and web apps',
  },
  operations: {
    title: 'Operations, Support & DR',
    subtitle: 'Manage support escalations, security alerts, DR backups & compliance data exports',
  },
};

export function App() {
  const [route, setRoute] = useState<AppRoute>('console');
  const [activeSection, setActiveSection] = useState<ConsoleSection>('overview');
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [sidebarCollapsed, setSidebarCollapsed] = useState<boolean>(() => {
    try {
      return localStorage.getItem('societyos_sidebar_collapsed') === 'true';
    } catch {
      return false;
    }
  });

  const toggleSidebarCollapsed = () => {
    setSidebarCollapsed((prev) => {
      const next = !prev;
      try {
        localStorage.setItem('societyos_sidebar_collapsed', String(next));
      } catch {
        // Ignore storage restriction
      }
      return next;
    });
  };

  const [session, setSession] = useState<AuthSession | null>(() => {
    const restored = loadStoredSession();
    if (restored?.token) {
      setAuthToken(restored.token);
    }
    return restored;
  });

  const [counts, setCounts] = useState({ societies: 0, pendingDrafts: 0, openOps: 0 });
  const [refreshSignal, setRefreshSignal] = useState(0);
  const [lastSynced, setLastSynced] = useState<string | null>(null);

  const [mobile, setMobile] = useState('');
  const [challengeId, setChallengeId] = useState<string | null>(null);
  const [sandboxOtp, setSandboxOtp] = useState<string | null>(null);
  const [otp, setOtp] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);
  const [authBusy, setAuthBusy] = useState(false);

  useEffect(() => {
    if (session?.token) {
      setAuthToken(session.token);
    }
  }, [session]);

  const handleCountsChange = useCallback(
    (next: { societies: number; pendingDrafts: number; openOps: number }) => {
      setCounts(next);
    },
    []
  );

  const mobileValid = isValidIndianMobile(mobile);

  const handleRequestOtp = async (event: FormEvent) => {
    event.preventDefault();
    if (!mobileValid) {
      setAuthError('Enter a valid 10-digit mobile number (starting with 6-9).');
      return;
    }
    setAuthError(null);
    setAuthBusy(true);
    try {
      const normalized = normalizeIndianMobile(mobile);
      const res = await webApi.requestOtp(normalized);
      setChallengeId(res.challengeId);
      setSandboxOtp(res.demoOtp ?? null);
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Unable to dispatch verification code');
    } finally {
      setAuthBusy(false);
    }
  };

  const handleVerifyOtp = async (event: FormEvent) => {
    event.preventDefault();
    if (!challengeId) return;
    setAuthError(null);
    setAuthBusy(true);
    try {
      const normalized = normalizeIndianMobile(mobile);
      const res = await webApi.verifyOtp(challengeId, normalized, otp.trim());
      if (!res.session) {
        throw new Error('No Product Owner account matches this mobile number.');
      }
      if (!res.session.isPlatformAdmin) {
        throw new Error(
          'Access restricted: the web console is exclusively for Product Owners. Residents and Society Admins sign in through the SocietyOS mobile app.'
        );
      }
      setAuthToken(res.session.token);
      sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(res.session));
      setSession(res.session);
      setActiveSection('overview');
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Verification code failed');
    } finally {
      setAuthBusy(false);
    }
  };

  const handleLogout = () => {
    setAuthToken(null);
    sessionStorage.removeItem(SESSION_STORAGE_KEY);
    setSession(null);
    setChallengeId(null);
    setOtp('');
    setSandboxOtp(null);
    setMobile('');
    setDrawerOpen(false);
  };

  const initials = (session?.name ?? 'PO')
    .split(/\s+/)
    .map((p) => p[0])
    .join('')
    .slice(0, 2)
    .toUpperCase();

  if (route === 'public' || !session) {
    return (
      <div className="auth-shell-wrap">
        <header className="topbar-public">
          <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
            <div className="brand-mark">
              <Landmark size={20} />
            </div>
            <div>
              <div style={{ fontWeight: 800, fontSize: 15.5, color: '#fff' }}>
                Society OS{' '}
                <span
                  className="badge"
                  style={{
                    background: 'rgba(99, 102, 241, 0.25)',
                    color: '#c7d2fe',
                    border: '1px solid rgba(129, 140, 248, 0.35)',
                    marginLeft: 6,
                  }}
                >
                  Multi-Tenant Platform
                </span>
              </div>
              <div style={{ fontSize: 12, color: '#94a3b8' }}>
                Product Owner Governance &amp; Society Onboarding
              </div>
            </div>
          </div>

          <div className="row-actions">
            <button
              type="button"
              className={`btn btn-sm ${route === 'console' ? 'btn-primary' : 'btn-topbar'}`}
              onClick={() => setRoute('console')}
            >
              <KeyRound size={14} /> Product Owner Login
            </button>
            <button
              type="button"
              className={`btn btn-sm ${route === 'public' ? 'btn-primary' : 'btn-topbar'}`}
              onClick={() => setRoute('public')}
            >
              <Compass size={14} /> Society Onboarding Portal
            </button>
          </div>
        </header>

        {route === 'public' ? (
          <PublicSocietyPortal />
        ) : (
          <section className="auth-showcase">
            <div className="auth-hero">
              <div>
                <span className="hero-eyebrow">
                  <ShieldCheck size={13} /> Enterprise Control Plane
                </span>
                <h2>Provision &amp; Govern Multi-Society Communities</h2>
                <p>
                  Centralized console for Product Owners to onboard housing societies, assign committee administrators, configure package entitlements, and supervise operations.
                </p>
              </div>

              <ul className="hero-feature-list">
                <li>
                  <span className="hero-check">
                    <CheckCircle2 size={14} />
                  </span>
                  <span>
                    Automated provisioning of towers, double-entry ledger &amp; initial Society Admin
                  </span>
                </li>
                <li>
                  <span className="hero-check">
                    <CheckCircle2 size={14} />
                  </span>
                  <span>
                    Real-time package and feature entitlements synced to resident &amp; admin mobile apps
                  </span>
                </li>
                <li>
                  <span className="hero-check">
                    <CheckCircle2 size={14} />
                  </span>
                  <span>
                    Multi-layer encrypted document vault &amp; verified DR audit ledger
                  </span>
                </li>
              </ul>
            </div>

            <div className="auth-form-pane">
              <h2 style={{ margin: '0 0 6px', fontSize: 22 }}>Product Owner Sign In</h2>
              <p className="muted" style={{ marginTop: 0, marginBottom: 20 }}>
                Authenticate using your registered Product Owner mobile number via one-time passcode.
              </p>

              {authError && (
                <div className="alert alert-error">
                  <ShieldAlert size={17} style={{ flexShrink: 0, marginTop: 1 }} />
                  <span>{authError}</span>
                </div>
              )}

              {!challengeId ? (
                <form onSubmit={handleRequestOtp} className="stack">
                  <div className="field">
                    <label htmlFor="login-mobile">
                      <span>Platform Admin Mobile (10 digits) *</span>
                      {mobile && (
                        <span className={`field-check ${mobileValid ? 'valid' : 'invalid'}`}>
                          {mobileValid ? 'Valid' : '10 digits (6-9)'}
                        </span>
                      )}
                    </label>
                    <input
                      id="login-mobile"
                      type="tel"
                      required
                      className={mobile && !mobileValid ? 'input-invalid' : ''}
                      value={mobile}
                      onChange={(e) => setMobile(e.target.value)}
                      placeholder="10-digit mobile number"
                      autoComplete="tel"
                    />
                  </div>
                  <button
                    className="btn btn-primary"
                    type="submit"
                    disabled={authBusy || !mobileValid}
                  >
                    {authBusy ? 'Sending Code...' : 'Request Login OTP'}
                    <ArrowRight size={15} />
                  </button>
                  <button
                    type="button"
                    className="btn btn-ghost"
                    onClick={() => setRoute('public')}
                  >
                    <Globe size={15} /> New Society? Open Onboarding Portal
                  </button>
                </form>
              ) : (
                <form onSubmit={handleVerifyOtp} className="stack">
                  {sandboxOtp && (
                    <div className="alert alert-success">
                      <CheckCircle2 size={17} style={{ flexShrink: 0, marginTop: 1 }} />
                      <span>
                        Verification code issued (local environment): <strong>{sandboxOtp}</strong>
                      </span>
                    </div>
                  )}
                  <div className="field">
                    <label htmlFor="login-otp">
                      <span>6-digit OTP for {normalizeIndianMobile(mobile)} *</span>
                      {otp && (
                        <span
                          className={`field-check ${
                            /^\d{6}$/.test(otp.trim()) ? 'valid' : 'invalid'
                          }`}
                        >
                          {/^\d{6}$/.test(otp.trim()) ? 'Ready' : '6 digits required'}
                        </span>
                      )}
                    </label>
                    <input
                      id="login-otp"
                      inputMode="numeric"
                      maxLength={6}
                      required
                      value={otp}
                      onChange={(e) => setOtp(e.target.value)}
                      placeholder="Enter 6-digit OTP"
                      autoFocus
                    />
                  </div>
                  <div className="row-actions">
                    <button
                      className="btn btn-primary"
                      style={{ flex: 1 }}
                      type="submit"
                      disabled={authBusy || !/^\d{6}$/.test(otp.trim())}
                    >
                      {authBusy ? 'Verifying...' : 'Verify & Open Console'}
                    </button>
                    <button
                      className="btn btn-ghost"
                      type="button"
                      onClick={() => {
                        setChallengeId(null);
                        setOtp('');
                        setSandboxOtp(null);
                        setAuthError(null);
                      }}
                    >
                      Back
                    </button>
                  </div>
                </form>
              )}
            </div>
          </section>
        )}
      </div>
    );
  }

  const headerInfo = SECTION_META[activeSection];

  const selectSection = (next: ConsoleSection) => {
    setActiveSection(next);
    setDrawerOpen(false);
  };

  return (
    <div className={`app-shell ${sidebarCollapsed ? 'collapsed' : ''}`}>
      {drawerOpen && (
        <div className="sidebar-backdrop" onClick={() => setDrawerOpen(false)} />
      )}

      <aside className={`sidebar ${drawerOpen ? 'open' : ''}`}>
        <div>
          <div className="sidebar-brand">
            <div className="sidebar-brand-left">
              <div className="brand-mark">
                <Landmark size={20} />
              </div>
              <div className="brand-meta">
                <h1>Society OS</h1>
                <span>
                  <span className="live-dot" /> Live Control Plane
                </span>
              </div>
            </div>
            <button
              type="button"
              className="sidebar-collapse-btn"
              onClick={toggleSidebarCollapsed}
              aria-label={sidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              title={sidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            >
              {sidebarCollapsed ? <PanelLeftOpen size={15} /> : <PanelLeftClose size={15} />}
            </button>
          </div>

          <div className="sidebar-section-label">Governance</div>
          <nav className="sidebar-nav" aria-label="Product Owner Navigation">
            <button
              type="button"
              title="Command Overview"
              className={`nav-item ${activeSection === 'overview' ? 'active' : ''}`}
              onClick={() => selectSection('overview')}
            >
              <span className="nav-item-left">
                <LayoutDashboard size={17} /> <span className="nav-label">Command Overview</span>
              </span>
            </button>

            <button
              type="button"
              title="Societies & Access"
              className={`nav-item ${activeSection === 'societies' ? 'active' : ''}`}
              onClick={() => selectSection('societies')}
            >
              <span className="nav-item-left">
                <Building2 size={17} /> <span className="nav-label">Societies &amp; Access</span>
              </span>
              <span className="nav-badge">{counts.societies}</span>
            </button>

            <button
              type="button"
              title="Provision & Queue"
              className={`nav-item ${activeSection === 'onboarding' ? 'active' : ''}`}
              onClick={() => selectSection('onboarding')}
            >
              <span className="nav-item-left">
                <ClipboardList size={17} /> <span className="nav-label">Provision &amp; Queue</span>
              </span>
              <span className="nav-badge">{counts.pendingDrafts}</span>
            </button>

            <button
              type="button"
              title="Platform Controls"
              className={`nav-item ${activeSection === 'governance' ? 'active' : ''}`}
              onClick={() => selectSection('governance')}
            >
              <span className="nav-item-left">
                <ToggleRight size={17} /> <span className="nav-label">Platform Controls</span>
              </span>
            </button>

            <button
              type="button"
              title="Operations & DR"
              className={`nav-item ${activeSection === 'operations' ? 'active' : ''}`}
              onClick={() => selectSection('operations')}
            >
              <span className="nav-item-left">
                <Activity size={17} /> <span className="nav-label">Operations &amp; DR</span>
              </span>
              <span className="nav-badge">{counts.openOps}</span>
            </button>
          </nav>

          <div className="sidebar-section-label" style={{ marginTop: 18 }}>
            External Views
          </div>
          <nav className="sidebar-nav">
            <button
              type="button"
              title="Public Onboarding Page"
              className="nav-item"
              onClick={() => {
                setDrawerOpen(false);
                setRoute('public');
              }}
            >
              <span className="nav-item-left">
                <Globe2 size={17} /> <span className="nav-label">Public Onboarding Page</span>
              </span>
            </button>
          </nav>
        </div>

        <div className="sidebar-footer">
          <div className="profile-card" title={`${session.name} (Product Owner)`}>
            <div className="profile-avatar">{initials}</div>
            <div className="profile-meta">
              <strong>{session.name}</strong>
              <span>Product Owner</span>
            </div>
          </div>
          <button
            type="button"
            title="Sign Out"
            className="nav-item"
            onClick={handleLogout}
            style={{ color: '#fca5a5' }}
          >
            <span className="nav-item-left">
              <LogOut size={16} /> <span className="nav-label">Sign Out</span>
            </span>
          </button>
        </div>
      </aside>

      <div className="workspace-main">
        <header className="workspace-header">
          <div className="header-title-group">
            <button
              type="button"
              className="mobile-menu-btn"
              aria-label="Open navigation menu"
              onClick={() => setDrawerOpen((o) => !o)}
            >
              <Menu size={18} />
            </button>
            <div>
              <h2>{headerInfo.title}</h2>
              <p>{headerInfo.subtitle}</p>
            </div>
          </div>

          <div className="row-actions">
            {lastSynced && (
              <span className="muted" style={{ fontSize: 12 }}>
                Synced at {lastSynced}
              </span>
            )}
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => setRefreshSignal((s) => s + 1)}
            >
              <RefreshCw size={14} /> Refresh
            </button>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => selectSection('onboarding')}
            >
              <Rocket size={14} /> Launch Society
            </button>
          </div>
        </header>

        <main className="workspace-content">
          <ProductOwnerConsole
            activeSection={activeSection}
            onSectionChange={setActiveSection}
            onCountsChange={handleCountsChange}
            refreshSignal={refreshSignal}
            onLastSynced={setLastSynced}
          />
        </main>
      </div>
    </div>
  );
}
