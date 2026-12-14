import { useCallback, useEffect, useMemo, useState } from 'react';
import AdminPanel from './AdminPanel';
import AuthPanel from './AuthPanel';
import DriverPanel from './DriverPanel';
import FleetPanel from './FleetPanel';
import Navbar, { type NavItem } from './Navbar';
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
  fetchUnreadNotificationCount,
  hasTokens,
  logoutUser,
  type AuthResponse,
  type Health,
  type OperatorProfile,
  type PlatformInfo,
  type Role,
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

const roleLabels: Record<Role, string> = {
  ADMIN: 'Administrator',
  OPERATOR: 'Operator',
  DRIVER: 'Driver',
  PASSENGER: 'Passenger',
};

const riderHighlights = [
  {
    eyebrow: 'Real-time arrivals',
    title: 'Know when your bus arrives',
    description: 'Follow buses on a live map with arrival estimates and instant delay alerts.',
  },
  {
    eyebrow: 'Easy booking',
    title: 'Pick your seat in seconds',
    description: 'Reserve seats for solo or group trips and board with an instant digital pass.',
  },
  {
    eyebrow: 'Smart routes',
    title: 'Plan multi-bus journeys',
    description: 'Find direct buses or smooth stop-to-stop transfers with clear fares and schedules.',
  },
];

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <article className="stat-card">
      <span>{label}</span>
      <strong>{value}</strong>
    </article>
  );
}

function defaultTabForRole(role: Role): string {
  switch (role) {
    case 'PASSENGER':
      return 'find-a-bus';
    case 'DRIVER':
      return 'driver-dashboard';
    case 'OPERATOR':
      return 'fleet-management';
    case 'ADMIN':
      return 'admin-tools';
  }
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
  const [unreadCount, setUnreadCount] = useState(0);
  const [activeTab, setActiveTab] = useState<string>('sign-in');

  const loadPublic = useCallback(async () => {
    setState('loading');
    setError(null);

    try {
      const [platformResponse, healthResponse] = await Promise.all([
        fetchPlatformInfo(),
        fetchHealth(),
      ]);

      if (!platformResponse.success) {
        throw new Error(platformResponse.message ?? 'Could not connect to Smart Bus');
      }

      setPlatform(platformResponse.data);
      setHealth(healthResponse);
      setState('ready');
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Service temporarily unreachable');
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
      .then((me) => {
        setUser(me);
        setActiveTab(defaultTabForRole(me.role));
      })
      .catch(() => clearTokens())
      .finally(() => setCheckingSession(false));
  }, [loadPublic]);

  useEffect(() => {
    setProfile(null);
    setProfileError(null);
    setUnreadCount(0);

    if (!user) {
      return;
    }

    fetchUnreadNotificationCount()
      .then((result) => setUnreadCount(result.count))
      .catch(() => setUnreadCount(0));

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
  }, [user?.id, activeTab]);

  function handleAuthenticated(auth: AuthResponse) {
    setUser({
      id: auth.userId,
      email: auth.email,
      fullName: auth.email,
      role: auth.role,
      status: auth.status,
      emailVerified: false,
    });
    setActiveTab(defaultTabForRole(auth.role));
    fetchMe()
      .then((me) => setUser(me))
      .catch(() => {});
  }

  async function handleLogout() {
    await logoutUser();
    setUser(null);
    setProfile(null);
    setUnreadCount(0);
    setActiveTab('sign-in');
  }

  const isUp = health?.status === 'UP';
  const statusState: 'up' | 'down' | 'loading' = state === 'loading' ? 'loading' : isUp ? 'up' : 'down';

  const navItems: NavItem[] = useMemo(() => {
    if (!user) {
      return [
        { id: 'sign-in', label: 'Sign in' },
        { id: 'features', label: 'How it works' },
      ];
    }

    switch (user.role) {
      case 'PASSENGER':
        return [
          { id: 'find-a-bus', label: 'Find & book' },
          { id: 'journey-planner', label: 'Plan journey' },
          { id: 'live-fleet', label: 'Live map' },
          { id: 'trip-feedback', label: 'Feedback' },
          { id: 'notifications', label: 'Alerts', badge: unreadCount },
        ];
      case 'DRIVER':
        return [
          { id: 'driver-dashboard', label: 'My trips' },
          { id: 'live-fleet', label: 'Live map' },
          { id: 'notifications', label: 'Alerts', badge: unreadCount },
        ];
      case 'OPERATOR':
        return [
          { id: 'fleet-management', label: 'Fleet' },
          { id: 'operator-insights', label: 'Insights' },
          { id: 'live-fleet', label: 'Live map' },
          { id: 'notifications', label: 'Alerts', badge: unreadCount },
        ];
      case 'ADMIN':
        return [
          { id: 'admin-tools', label: 'Approvals & setup' },
          { id: 'live-fleet', label: 'Live map' },
          { id: 'notifications', label: 'Alerts', badge: unreadCount },
          { id: 'system-api', label: 'System & API' },
        ];
    }
  }, [user, unreadCount]);

  function handleNavSelect(id: string) {
    if (!user) {
      document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      return;
    }
    setActiveTab(id);
  }

  const displayName = profile && 'companyName' in profile
    ? profile.companyName
    : user?.fullName || user?.email || '';

  return (
    <div className="app-shell">
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>
      <Navbar
        items={navItems}
        activeId={user ? activeTab : undefined}
        onSelect={user ? handleNavSelect : undefined}
        subtitle={user ? `${roleLabels[user.role]} workspace` : 'Live transit & booking'}
        statusLabel={state === 'loading' ? 'Connecting…' : 'Service offline'}
        statusState={statusState}
        signedIn={Boolean(user)}
        userLabel={displayName}
        roleLabel={user ? roleLabels[user.role] : undefined}
        checkingSession={checkingSession}
        onLogout={() => void handleLogout()}
      />

      <main id="main-content">
        {state === 'error' && (
          <div className="notice notice-error connection-banner" role="alert">
            <div>
              <strong>Unable to connect to Smart Bus right now.</strong>
              <span>{error ?? 'Please check that the service is running and try again.'}</span>
            </div>
            <button type="button" onClick={() => void loadPublic()}>
              Retry
            </button>
          </div>
        )}

        {!user && (
          <>
            <section className="hero hero-compact">
              <div>
                <p className="eyebrow">Smart city transit</p>
                <h1>Plan your trip, book a seat, and track your bus live.</h1>
                <p className="lede">
                  Check real-time arrivals, reserve seats with instant digital passes, and stay
                  updated on route changes from one clean dashboard.
                </p>
              </div>
              <div className="hero-actions">
                <a className="primary-button hero-cta" href="#sign-in">
                  Get started
                </a>
                <a className="secondary-button hero-cta" href="#features">
                  See features
                </a>
              </div>
            </section>

            {!checkingSession && (
              <div id="sign-in">
                <AuthPanel onAuthenticated={handleAuthenticated} />
              </div>
            )}

            <section className="section" id="features">
              <div className="section-heading">
                <div>
                  <p className="eyebrow">Built for everyday travel</p>
                  <h2>Everything you need for a smoother ride</h2>
                </div>
              </div>
              <div className="feature-grid">
                {riderHighlights.map((item) => (
                  <article className="panel feature-card" key={item.title}>
                    <p className="eyebrow">{item.eyebrow}</p>
                    <h3>{item.title}</h3>
                    <p>{item.description}</p>
                  </article>
                ))}
              </div>
            </section>
          </>
        )}

        {user && (
          <section className="session-section" id="session">
            <div className="session-banner">
              <div>
                <p className="eyebrow">{roleLabels[user.role]}</p>
                <h1>{displayName}</h1>
                <p>
                  {user.email}
                  {profile && 'companyName' in profile
                    ? ` · Reg ${profile.registrationNumber} · ${profile.status}`
                    : ''}
                </p>
              </div>
              <div className="session-actions">
                <button
                  type="button"
                  className="secondary-button small"
                  onClick={() => setActiveTab('notifications')}
                >
                  {unreadCount > 0 ? `${unreadCount} unread alert${unreadCount === 1 ? '' : 's'}` : 'All caught up'}
                </button>
              </div>
            </div>

            <div className="workspace-tabs" role="tablist" aria-label="Workspace sections">
              {navItems.map((item) => {
                const isActive = activeTab === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    role="tab"
                    aria-selected={isActive}
                    className={`workspace-tab ${isActive ? 'active' : ''}`}
                    onClick={() => setActiveTab(item.id)}
                  >
                    <span>{item.label}</span>
                    {item.badge !== undefined && item.badge > 0 && (
                      <span className="nav-badge">{item.badge > 99 ? '99+' : item.badge}</span>
                    )}
                  </button>
                );
              })}
            </div>

            {profileError && <div className="notice notice-error inline">{profileError}</div>}

            <div className="workspace-body">
              {activeTab === 'notifications' && (
                <div id="notifications">
                  <NotificationPanel onUnreadChange={setUnreadCount} />
                </div>
              )}

              {user.role === 'PASSENGER' && activeTab === 'find-a-bus' && (
                <div id="find-a-bus">
                  <PassengerPanel />
                </div>
              )}

              {user.role === 'PASSENGER' && activeTab === 'journey-planner' && (
                <div id="journey-planner">
                  <PlannerPanel />
                </div>
              )}

              {user.role === 'PASSENGER' && activeTab === 'trip-feedback' && (
                <div id="trip-feedback">
                  <PassengerEngagementPanel />
                </div>
              )}

              {user.role === 'DRIVER' && activeTab === 'driver-dashboard' && (
                <div id="driver-dashboard">
                  <DriverPanel />
                </div>
              )}

              {user.role === 'OPERATOR' && activeTab === 'fleet-management' && (
                <div id="fleet-management">
                  <FleetPanel />
                </div>
              )}

              {user.role === 'OPERATOR' && activeTab === 'operator-insights' && (
                <div id="operator-insights">
                  <OperatorInsightsPanel />
                </div>
              )}

              {user.role === 'ADMIN' && activeTab === 'admin-tools' && (
                <div id="admin-tools">
                  <AdminPanel />
                </div>
              )}

              {activeTab === 'live-fleet' && (
                <div id="live-fleet">
                  <TrackingPanel />
                </div>
              )}

              {user.role === 'ADMIN' && activeTab === 'system-api' && (
                <div id="system-api" className="system-api-stack">
                  <section className="stat-grid" aria-label="Platform summary">
                    <Stat label="API health" value={health?.status ?? '—'} />
                    <Stat label="Version" value={platform?.version ?? '—'} />
                    <Stat label="Environment" value={platform?.environment ?? '—'} />
                    <Stat label="Modules" value={platform ? String(platform.modules.length) : '—'} />
                  </section>

                  <section className="section">
                    <div className="section-heading">
                      <div>
                        <p className="eyebrow">Platform services</p>
                        <h2>Active backend modules</h2>
                      </div>
                      <button className="secondary-button small" type="button" onClick={() => void loadPublic()}>
                        Refresh status
                      </button>
                    </div>
                    {platform && (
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
                    )}
                  </section>

                  <article className="panel">
                    <p className="eyebrow">Developer links</p>
                    <h2>API endpoints</h2>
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
                </div>
              )}
            </div>
          </section>
        )}
      </main>

      <ScrollToTop />

      <footer>Smart Bus · {user ? roleLabels[user.role] : 'Real-time transit & booking'}</footer>
    </div>
  );
}
