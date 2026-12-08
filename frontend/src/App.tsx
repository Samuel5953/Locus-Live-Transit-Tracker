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

  return (
    <div className="app-shell">
      <header className="topbar">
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
      </header>

      <main>
        <section className="hero">
          <div>
            <p className="eyebrow">Phase 8 · journey planning, analytics and feedback</p>
            <h1>One view of the platform.</h1>
            <p className="lede">
              This dashboard reads real responses from the running Spring Boot service. Tokens,
              roles, operator isolation, fleet records, seat inventory, live GPS streams, stop
              search, ETA estimates, seat locks, signed QR tickets, sandbox payments, signed
              webhooks, reminders, disruptions, multi-bus journeys, occupancy prediction, fleet
              alerts, feedback and lost-and-found are enforced by the backend, not by the UI.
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
          <section className="session-section">
            <div className="session-banner">
              <div>
                <p className="eyebrow">Active session</p>
                <h2>{user.email}</h2>
                <p>Role {user.role} · Status {user.status}</p>
              </div>
              <span className="phase-badge">{user.role}</span>
            </div>

            {profileError && <div className="notice notice-error inline">{profileError}</div>}

            <NotificationPanel />

            <div className="role-grid">
              {user.role === 'ADMIN' && <AdminPanel />}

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
                <PassengerPanel />
                <PlannerPanel />
                <PassengerEngagementPanel />
              </>
            )}
            {user.role === 'DRIVER' && <DriverPanel />}
            {user.role === 'OPERATOR' && (
              <>
                <FleetPanel />
                <OperatorInsightsPanel />
              </>
            )}
            <TrackingPanel />
          </section>
        )}

        <section className="section">
          <div className="section-heading">
            <div>
              <p className="eyebrow">From /api/v1/platform/info</p>
              <h2>Platform modules</h2>
            </div>
            <p>Capabilities reported by the backend, with the phase that activates each one.</p>
          </div>

          {platform ? (
            <div className="module-grid">
              {platform.modules.map((module) => {
                const detail = moduleDetails[module] ?? {
                  description: 'Planned capability',
                  phase: 0,
                };

                return (
                  <article className="module-card" key={module}>
                    <div className="module-card-top">
                      <h3>{module}</h3>
                      <span className="phase-badge">
                        {detail.phase > 0 ? `Phase ${detail.phase}` : 'Planned'}
                      </span>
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
            <p className="eyebrow">Available now</p>
            <h2>What this build proves</h2>
            <ul className="check-list">
              <li>JWT access tokens are validated on every protected request.</li>
              <li>Refresh tokens rotate and reuse revokes the whole token family.</li>
              <li>RBAC returns 403 across passenger, operator and admin routes.</li>
              <li>Operator approval, audit events and admin bootstrap are database-backed.</li>
              <li>Fleet, routes, schedules and trips are isolated per verified operator.</li>
              <li>Trip creation generates seat inventory from the assigned bus.</li>
              <li>Drivers start trips and stream browser GPS positions into PostGIS.</li>
              <li>Live trips broadcast over WebSocket with stale detection after 30 seconds.</li>
              <li>Passengers search ordered stop pairs and see scheduled times with live ETA estimates.</li>
              <li>Route detail combines a Leaflet map, stop sequence and live vehicles.</li>
              <li>Seat locks allow exactly one concurrent booking per seat and expire automatically.</li>
              <li>Confirmed bookings issue Ed25519-signed QR tickets for offline-capable scanning.</li>
              <li>Drivers verify tickets online or sync queued scans after reconnecting.</li>
              <li>Sandbox checkout confirms bookings and signed webhooks settle payments idempotently.</li>
              <li>Passengers receive payment, reminder and disruption notifications in one inbox.</li>
              <li>Operators report disruptions that fan out to affected passengers and drivers.</li>
              <li>Journey planning connects multiple buses and operators across transfer windows.</li>
              <li>Occupancy predictions blend live driver reports, bookings and route history.</li>
              <li>Fleet alerts flag route deviations and unexpected stoppages automatically.</li>
              <li>Passengers rate confirmed trips and report lost items; operators resolve both.</li>
            </ul>
            <p className="panel-footnote">
              All eight feature phases are now represented in the console. Phase 9 adds hardening,
              full test coverage and the deployment profile.
            </p>
          </article>
        </section>
      </main>

      <footer>{platform?.name ?? 'Smart Bus Platform'} · {platform?.version ?? '0.1.0'}</footer>
    </div>
  );
}
