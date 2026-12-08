import { useCallback, useEffect, useState } from 'react';
import AdminPanel from './AdminPanel';
import AuthPanel from './AuthPanel';
import DriverPanel from './DriverPanel';
import FleetPanel from './FleetPanel';
import NotificationPanel from './NotificationPanel';
import OperatorInsightsPanel from './OperatorInsightsPanel';
import PassengerEngagementPanel from './PassengerEngagementPanel';
import PassengerPanel from './PassengerPanel';
import PlannerPanel from './PlannerPanel';
import ScrollToTop from './ScrollToTop';
import TrackingPanel from './TrackingPanel';
import {
  clearTokens,
  fetchHealth,
  fetchMe,
  fetchOperatorProfile,
  fetchPassengerProfile,
  fetchPlatformInfo,
  hasTokens,
  logoutUser,
  type AuthResponse,
  type Health,
  type OperatorProfile,
  type PlatformInfo,
  type UserResponse,
} from './api';
import { moduleDetails } from './modules';

type LoadState = 'loading' | 'ready' | 'error';

const endpoints: Array<{ label: string; path: string; hint: string }> = [
  { label: 'Swagger UI', path: '/swagger-ui/index.html', hint: 'Interactive API console' },
  { label: 'OpenAPI JSON', path: '/v3/api-docs', hint: 'Machine-readable contract' },
  { label: 'Health', path: '/actuator/health', hint: 'Liveness response' },
  { label: 'Platform info', path: '/api/v1/platform/info', hint: 'Live metadata envelope' },
];

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <article className="stat-card">
      <span>{label}</span>
      <strong>{value}</strong>
    </article>
  );
}

const roleLabels: Record<string, string> = {
  ADMIN: 'Administrator',
  OPERATOR: 'Operator',
  DRIVER: 'Driver',
  PASSENGER: 'Passenger',
};

export default function App() {
  const [platform, setPlatform] = useState<PlatformInfo | null>(null);
  const [health, setHealth] = useState<Health | null>(null);
  const [state, setState] = useState<LoadState>('loading');
  const [error, setError] = useState<string | null>(null);
  const [user, setUser] = useState<UserResponse | null>(null);
  const [checkingSession, setCheckingSession] = useState(hasTokens());
  const [profile, setProfile] = useState<OperatorProfile | UserResponse | null>(null);
  const [profileError, setProfileError] = useState<string | null>(null);

  const loadPublic = useCallback(async () => {
    setState('loading');
    setError(null);

    try {
      const [platformResponse, healthResponse] = await Promise.all([
        fetchPlatformInfo(),
        fetchHealth(),
      ]);

      if (!platformResponse.success) {
        throw new Error(platformResponse.message ?? 'Platform info request failed');
      }

      setPlatform(platformResponse.data);
      setHealth(healthResponse);
      setState('ready');
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Unable to reach the backend');
      setState('error');
    }
  }, []);

  useEffect(() => {
    void loadPublic();

    if (!hasTokens()) {
      setCheckingSession(false);
      return;
    }

    fetchMe()
      .then(setUser)
      .catch(() => clearTokens())
      .finally(() => setCheckingSession(false));
  }, [loadPublic]);

  useEffect(() => {
    setProfile(null);
    setProfileError(null);

    if (!user) {
      return;
    }

    const request = user.role === 'OPERATOR'
      ? fetchOperatorProfile()
      : user.role === 'PASSENGER'
        ? fetchPassengerProfile()
        : Promise.resolve(null);

    request
      .then((result) => setProfile(result))
      .catch((caught: unknown) => {
        setProfileError(caught instanceof Error ? caught.message : 'Could not load profile');
      });
  }, [user]);

  useEffect(() => {
    const frame = window.requestAnimationFrame(() => {
      window.scrollTo({ top: 0, left: 0, behavior: 'instant' });
    });
    return () => window.cancelAnimationFrame(frame);
  }, [user?.id]);

  function handleAuthenticated(auth: AuthResponse) {
    setUser({
      id: auth.userId,
      email: auth.email,
      fullName: auth.email,
      role: auth.role,
      status: auth.status,
      emailVerified: false,
    });
  }

  async function handleLogout() {
    await logoutUser();
    setUser(null);
    setProfile(null);
  }

  const isUp = health?.status === 'UP';
  const quickNavItems = user
    ? [
        { id: 'session', label: 'Overview' },
        { id: 'notifications', label: 'Notifications' },
        ...(user.role === 'ADMIN' ? [{ id: 'admin-tools', label: 'Admin tools' }] : []),
        ...(user.role === 'PASSENGER'
          ? [
              { id: 'find-a-bus', label: 'Find a bus' },
              { id: 'journey-planner', label: 'Journey planner' },
              { id: 'trip-feedback', label: 'Feedback' },
            ]
          : []),
        ...(user.role === 'DRIVER' ? [{ id: 'driver-dashboard', label: 'My trips' }] : []),
        ...(user.role === 'OPERATOR'
          ? [
              { id: 'fleet-management', label: 'Fleet' },
              { id: 'operator-insights', label: 'Insights' },
            ]
          : []),
        { id: 'live-fleet', label: 'Live fleet' },
      ]
    : [];

  return (
    <div className="app-shell">
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>
      <header className="topbar">
        <div className="topbar-inner">
          <div className="brand">
            <span className="brand-mark">SB</span>
            <div>
              <strong>Smart Bus</strong>
              <span>Operations console</span>
            </div>
          </div>
          <div className="header-status">
            <div className={`status-pill ${isUp ? 'up' : 'down'}`} aria-live="polite">
              <span className="status-dot" />
              {state === 'loading' ? 'Connecting' : isUp ? 'Backend online' : 'Backend offline'}
            </div>
            {user ? (
              <button type="button" className="secondary-button" onClick={() => void handleLogout()}>
                Sign out
              </button>
            ) : (
              <span className="status-pill">{checkingSession ? 'Checking session' : 'Not signed in'}</span>
            )}
          </div>
        </div>
      </header>

      <main id="main-content">
        <section className="hero">
          <div>
            <p className="eyebrow">Smart Bus operations</p>
            <h1>Your whole bus network, in one place.</h1>
            <p className="lede">
              Track vehicles live, plan journeys, book seats and keep your fleet moving. Everything
              here is connected to the live service, so your data is always up to date.
            </p>
          </div>
          <button className="refresh-button" type="button" onClick={() => void loadPublic()}>
            Refresh data
          </button>
        </section>

        {state === 'error' && (
          <div className="notice notice-error" role="alert">
            <div>
              <strong>Cannot reach the backend.</strong>
              <span>{error}</span>
            </div>
            <button type="button" onClick={() => void loadPublic()}>
              Retry
            </button>
          </div>
        )}

        <section className="stat-grid" aria-label="Platform summary">
          <Stat label="API health" value={health?.status ?? '—'} />
          <Stat label="Version" value={platform?.version ?? '—'} />
          <Stat label="Environment" value={platform?.environment ?? '—'} />
          <Stat label="Modules" value={platform ? String(platform.modules.length) : '—'} />
        </section>

        {!checkingSession && !user && <AuthPanel onAuthenticated={handleAuthenticated} />}

        {user && (
          <section className="session-section" id="session">
            <div className="session-banner">
              <div>
                <p className="eyebrow">Signed in</p>
                <h2>{user.email}</h2>
                <p>
                  {roleLabels[user.role] ?? user.role} ·{' '}
                  {user.status === 'ACTIVE' ? 'Active' : user.status}
                </p>
              </div>
              <span className="tag-badge">{roleLabels[user.role] ?? user.role}</span>
            </div>

            <nav className="quick-nav" aria-label="Page sections">
              {quickNavItems.map((item) => (
                <a key={item.id} href={`#${item.id}`}>
                  {item.label}
                </a>
              ))}
            </nav>

            {profileError && <div className="notice notice-error inline">{profileError}</div>}

            <div id="notifications">
              <NotificationPanel />
            </div>

            <div className="role-grid">
              {user.role === 'ADMIN' && (
                <div id="admin-tools">
                  <AdminPanel />
                </div>
              )}

              {profile && 'companyName' in profile && (
                <article className="panel role-panel">
                  <p className="eyebrow">Operator portal</p>
                  <h2>{profile.companyName}</h2>
                  <dl className="detail-list">
                    <div><dt>Registration</dt><dd>{profile.registrationNumber}</dd></div>
                    <div><dt>Status</dt><dd>{profile.status}</dd></div>
                  </dl>
                </article>
              )}

              {profile && !('companyName' in profile) && (
                <article className="panel role-panel">
                  <p className="eyebrow">Passenger profile</p>
                  <h2>{profile.fullName}</h2>
                  <dl className="detail-list">
                    <div><dt>Email</dt><dd>{profile.email}</dd></div>
                    <div><dt>Verified</dt><dd>{profile.emailVerified ? 'Yes' : 'No'}</dd></div>
                  </dl>
                </article>
              )}
            </div>

            {user.role === 'PASSENGER' && (
              <>
                <div id="find-a-bus">
                  <PassengerPanel />
                </div>
                <div id="journey-planner">
                  <PlannerPanel />
                </div>
                <div id="trip-feedback">
                  <PassengerEngagementPanel />
                </div>
              </>
            )}
            {user.role === 'DRIVER' && (
              <div id="driver-dashboard">
                <DriverPanel />
              </div>
            )}
            {user.role === 'OPERATOR' && (
              <>
                <div id="fleet-management">
                  <FleetPanel />
                </div>
                <div id="operator-insights">
                  <OperatorInsightsPanel />
                </div>
              </>
            )}
            <div id="live-fleet">
              <TrackingPanel />
            </div>
          </section>
        )}

        <section className="section">
          <div className="section-heading">
            <div>
              <p className="eyebrow">Platform services</p>
              <h2>What powers the console</h2>
            </div>
            <p>Every module below is active in the running service.</p>
          </div>

          {platform ? (
            <div className="module-grid">
              {platform.modules.map((module) => {
                const detail = moduleDetails[module] ?? {
                  description: 'Additional platform capability',
                };

                return (
                  <article className="module-card" key={module}>
                    <div className="module-card-top">
                      <h3>{module}</h3>
                      <span className="tag-badge">Live</span>
                    </div>
                    <p>{detail.description}</p>
                  </article>
                );
              })}
            </div>
          ) : (
            <div className="module-grid">
              {Array.from({ length: 12 }, (_, index) => (
                <div className="module-card skeleton" key={index} />
              ))}
            </div>
          )}
        </section>

        <section className="split-section">
          <article className="panel">
            <p className="eyebrow">Live links</p>
            <h2>Explore the API</h2>
            <ul className="endpoint-list">
              {endpoints.map((endpoint) => (
                <li key={endpoint.path}>
                  <a href={endpoint.path} target="_blank" rel="noreferrer">
                    <span>
                      <strong>{endpoint.label}</strong>
                      <small>{endpoint.hint}</small>
                    </span>
                    <span aria-hidden="true">↗</span>
                  </a>
                </li>
              ))}
            </ul>
          </article>

          <article className="panel">
            <p className="eyebrow">Highlights</p>
            <h2>What's included</h2>
            <ul className="check-list">
              <li>Secure sign-in with rotating sessions and role-based access.</li>
              <li>Operators manage their own fleet, routes, schedules and trips.</li>
              <li>Seats are locked during checkout so double bookings cannot happen.</li>
              <li>Confirmed bookings issue signed QR tickets for fast boarding.</li>
              <li>Drivers verify tickets online or sync scans when back online.</li>
              <li>Live GPS tracking with automatic stale-vehicle detection.</li>
              <li>Passengers search stops and see live arrival estimates.</li>
              <li>Route maps show stops and vehicles in real time.</li>
              <li>Sandbox checkout confirms bookings; signed webhooks settle payments safely.</li>
              <li>Payment, reminder and disruption alerts arrive in one inbox.</li>
              <li>Operators publish disruptions to affected passengers and drivers.</li>
              <li>Journey planning connects multiple buses and transfers.</li>
              <li>Occupancy predictions blend driver reports, bookings and history.</li>
              <li>Automatic alerts flag route deviations and long stoppages.</li>
              <li>Passengers rate trips and report lost items; operators resolve both.</li>
            </ul>
            <p className="panel-footnote">
              Every capability above is enforced by the live backend, not simulated in the browser.
            </p>
          </article>
        </section>
      </main>

      <ScrollToTop />

      <footer>{platform?.name ?? 'Smart Bus Platform'} · {platform?.version ?? '0.1.0'}</footer>
    </div>
  );
}
