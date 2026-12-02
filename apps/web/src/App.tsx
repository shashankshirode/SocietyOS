import { useState, type FormEvent } from 'react';
import { setAuthToken, webApi } from './api';
import { ProductOwnerConsole } from './components/ProductOwnerConsole';
import { PublicSocietyPortal } from './components/PublicSocietyPortal';
import type { AuthSession } from './types';

type AppView = 'console' | 'public';

export function App() {
  const [view, setView] = useState<AppView>('console');
  const [session, setSession] = useState<AuthSession | null>(null);

  const [mobile, setMobile] = useState('9876543299');
  const [challengeId, setChallengeId] = useState<string | null>(null);
  const [demoOtp, setDemoOtp] = useState<string | null>(null);
  const [otp, setOtp] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);
  const [authBusy, setAuthBusy] = useState(false);

  const handleRequestOtp = async (event: FormEvent) => {
    event.preventDefault();
    setAuthError(null);
    setAuthBusy(true);
    try {
      const res = await webApi.requestOtp(mobile);
      setChallengeId(res.challengeId);
      setDemoOtp(res.demoOtp ?? null);
      if (res.demoOtp) {
        setOtp(res.demoOtp);
      }
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Unable to send OTP');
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
      const res = await webApi.verifyOtp(challengeId, mobile, otp);
      if (!res.session) {
        throw new Error('No account found for this mobile number');
      }
      if (!res.session.isPlatformAdmin) {
        throw new Error(
          'This web portal is restricted to Product Owners (SUPER_ADMIN). Residents and Society Admins use the SocietyOS mobile app.',
        );
      }
      setAuthToken(res.session.token);
      setSession(res.session);
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'OTP verification failed');
    } finally {
      setAuthBusy(false);
    }
  };

  const handleLogout = () => {
    setAuthToken(null);
    setSession(null);
    setChallengeId(null);
    setOtp('');
    setDemoOtp(null);
  };

  const initials = (session?.name ?? 'PO')
    .split(/\s+/)
    .map((p) => p[0])
    .join('')
    .slice(0, 2)
    .toUpperCase();

  return (
    <>
      <header className="topbar">
        <div className="brand">
          <div className="brand-mark" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none">
              <path
                d="M4 20V9.5L12 4l8 5.5V20h-5.5v-5.5h-5V20H4z"
                fill="currentColor"
              />
            </svg>
          </div>
          <div className="brand-text">
            <h1>
              Society OS
              <span className="brand-pill">4-Layer Shield</span>
            </h1>
            <span>Multi-Tenant Platform Governance &amp; Society Onboarding</span>
          </div>
        </div>

        <div className="topbar-controls">
          <nav className="segmented-nav" aria-label="Workspace Switcher">
            <button
              type="button"
              className={`seg-btn ${view === 'console' ? 'active' : ''}`}
              onClick={() => setView('console')}
            >
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <rect x="3" y="3" width="7" height="9" rx="1.5" />
                <rect x="14" y="3" width="7" height="5" rx="1.5" />
                <rect x="14" y="12" width="7" height="9" rx="1.5" />
                <rect x="3" y="16" width="7" height="5" rx="1.5" />
              </svg>
              Product Owner Console
            </button>
            <button
              type="button"
              className={`seg-btn ${view === 'public' ? 'active' : ''}`}
              onClick={() => setView('public')}
            >
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M12 5v14M5 12h14" />
              </svg>
              Society Onboarding Portal
            </button>
          </nav>

          {session && (
            <div className="user-chip">
              <div className="user-avatar">{initials}</div>
              <span>{session.name}</span>
              <button type="button" className="btn-signout" onClick={handleLogout}>
                Sign Out
              </button>
            </div>
          )}
        </div>
      </header>

      <main className="container">
        {view === 'public' ? (
          <PublicSocietyPortal />
        ) : !session ? (
          <section className="auth-showcase">
            <div className="auth-hero">
              <div>
                <span className="hero-eyebrow">Enterprise Platform Control</span>
                <h2>Provision &amp; Govern Multi-Society Communities</h2>
                <p>
                  Central control plane for Product Owners to launch societies, generate Society Admin credentials,
                  and curate package entitlements across India.
                </p>
              </div>

              <ul className="hero-feature-list">
                <li>
                  <span className="hero-check">✓</span>
                  <span>Zero-touch provisioning of towers, chart of accounts &amp; initial Society Admin</span>
                </li>
                <li>
                  <span className="hero-check">✓</span>
                  <span>Granular package &amp; module entitlements synced live to customer mobile apps</span>
                </li>
                <li>
                  <span className="hero-check">✓</span>
                  <span>PBKDF2-SHA512 + ChaCha20 + AES-256-GCM encrypted vault &amp; automated verification</span>
                </li>
              </ul>
            </div>

            <div className="auth-form-pane">
              <h3>Product Owner Sign In</h3>
              <p className="muted" style={{ marginTop: 0, marginBottom: 18 }}>
                Authenticate with your <code>SUPER_ADMIN</code> mobile number via one-time passcode.
              </p>

              {authError && <div className="alert alert-error">{authError}</div>}

              {!challengeId ? (
                <form onSubmit={handleRequestOtp} className="stack">
                  <div className="field">
                    <label htmlFor="login-mobile">Platform Admin Mobile Number</label>
                    <input
                      id="login-mobile"
                      required
                      value={mobile}
                      onChange={(e) => setMobile(e.target.value)}
                      placeholder="9876543299"
                    />
                  </div>
                  <button className="btn btn-primary" type="submit" disabled={authBusy}>
                    {authBusy ? 'Dispatching OTP...' : 'Request Login OTP'}
                  </button>
                  <button
                    type="button"
                    className="btn btn-ghost"
                    onClick={() => setView('public')}
                  >
                    New Society? Submit Onboarding Request →
                  </button>
                </form>
              ) : (
                <form onSubmit={handleVerifyOtp} className="stack">
                  {demoOtp && (
                    <div className="alert alert-success">
                      <span>
                        Dev verification OTP: <strong>{demoOtp}</strong>
                      </span>
                    </div>
                  )}
                  <div className="field">
                    <label htmlFor="login-otp">Enter 6-digit OTP sent to {mobile}</label>
                    <input
                      id="login-otp"
                      required
                      value={otp}
                      onChange={(e) => setOtp(e.target.value)}
                      placeholder="6-digit OTP"
                    />
                  </div>
                  <div className="row-actions">
                    <button className="btn btn-primary" style={{ flex: 1 }} type="submit" disabled={authBusy}>
                      {authBusy ? 'Verifying...' : 'Verify & Open Console'}
                    </button>
                    <button
                      className="btn btn-ghost"
                      type="button"
                      onClick={() => {
                        setChallengeId(null);
                        setOtp('');
                      }}
                    >
                      Change Number
                    </button>
                  </div>
                </form>
              )}
            </div>
          </section>
        ) : (
          <ProductOwnerConsole />
        )}
      </main>
    </>
  );
}
