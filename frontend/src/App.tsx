import { useCallback, useEffect, useMemo, useState } from 'react';
import AccountPanel from './AccountPanel';
import AdminManagePanel from './AdminManagePanel';
import AdminPanel from './AdminPanel';
import AdminUsersPanel from './AdminUsersPanel';
import AuthPanel from './AuthPanel';
import DriverPanel from './DriverPanel';
import FleetPanel from './FleetPanel';
import HomePanel from './HomePanel';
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
type ThemeMode = 'dark' | 'light';

const THEME_KEY = 'smartbus.theme';

function readInitialTheme(): ThemeMode {
  try {
    return localStorage.getItem(THEME_KEY) === 'light' ? 'light' : 'dark';
  } catch {
    return 'dark';
  }
}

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

const journeySteps = [
  {
    step: '01',
    title: 'Search stops & live ETAs',
    description: 'Browse routes, compare departure times, and inspect seat availability before signing in.',
  },
  {
    step: '02',
    title: 'Sign in when ready to book',
    description: 'Pick your exact seats on the cabin map and sign in seamlessly to lock and pay.',
  },
  {
    step: '03',
    title: 'Board with your QR pass',
    description: 'Receive instant digital boarding passes and track your bus live to your stop.',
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

function defaultTabForRole(): string {
  return 'home';
}

function scrollToTopInstant() {
  window.scrollTo({ top: 0, left: 0, behavior: 'instant' });
}

export default function App() {
  const [platform, setPlatform] = useState<PlatformInfo | null>(null);
  const [health, setHealth] = useState<Health | null>(null);
  const [state, setState] = useState<LoadState>('loading');
  const [error, setError] = useState<string | null>(null);
  const [user, setUser] = useState<UserResponse | null>(null);
  const [checkingSession, setCheckingSession] = useState(hasTokens());
  const [profile, setProfile] = useState<OperatorProfile | UserResponse | null>(null);
  const [profileLoading, setProfileLoading] = useState(false);
  const [profileError, setProfileError] = useState<string | null>(null);
  const [unreadCount, setUnreadCount] = useState(0);
  const [activeTab, setActiveTab] = useState<string>('find-a-bus');
  const [authModalOpen, setAuthModalOpen] = useState(false);
  const [authPromptNote, setAuthPromptNote] = useState<string | null>(null);
  const [theme, setTheme] = useState<ThemeMode>(readInitialTheme);

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    try {
      localStorage.setItem(THEME_KEY, theme);
    } catch {
      // Ignore storage errors in restricted contexts.
    }
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      metaTheme.setAttribute('content', theme === 'dark' ? '#050911' : '#e6ecf4');
    }
  }, [theme]);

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
        setActiveTab(defaultTabForRole());
      })
      .catch(() => clearTokens())
      .finally(() => setCheckingSession(false));
  }, [loadPublic]);

  const loadUserProfile = useCallback((currentUser: UserResponse | null) => {
    setProfile(null);
    setProfileError(null);
    setUnreadCount(0);

    if (!currentUser) {
      setProfileLoading(false);
      return;
    }

    fetchUnreadNotificationCount()
      .then((result) => setUnreadCount(result.count))
      .catch(() => setUnreadCount(0));

    if (currentUser.role !== 'OPERATOR' && currentUser.role !== 'PASSENGER') {
      setProfileLoading(false);
      return;
    }

    setProfileLoading(true);
    const request = currentUser.role === 'OPERATOR'
      ? fetchOperatorProfile()
      : fetchPassengerProfile();

    request
      .then((result) => setProfile(result))
      .catch((caught: unknown) => {
        setProfileError(caught instanceof Error ? caught.message : 'Could not load profile');
      })
      .finally(() => setProfileLoading(false));
  }, []);

  useEffect(() => {
    loadUserProfile(user);
  }, [loadUserProfile, user?.id, user?.role]);

  const refreshOperatorStatus = useCallback(async () => {
    if (!user || user.role !== 'OPERATOR') {
      return;
    }
    setProfileLoading(true);
    setProfileError(null);
    try {
      const [me, operatorProfileData] = await Promise.all([
        fetchMe(),
        fetchOperatorProfile(),
      ]);
      setUser(me);
      setProfile(operatorProfileData);
    } catch (caught: unknown) {
      setProfileError(caught instanceof Error ? caught.message : 'Could not load operator status');
    } finally {
      setProfileLoading(false);
    }
  }, [user]);

  useEffect(() => {
    if (!authModalOpen) {
      return;
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setAuthModalOpen(false);
        setAuthPromptNote(null);
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [authModalOpen]);

  useEffect(() => {
    const frame = window.requestAnimationFrame(scrollToTopInstant);
    return () => window.cancelAnimationFrame(frame);
  }, [user?.id, activeTab]);

  function handleAuthenticated(auth: AuthResponse) {
    const resumeBooking = Boolean(authPromptNote) && auth.role === 'PASSENGER';
    setUser({
      id: auth.userId,
      email: auth.email,
      fullName: auth.email,
      role: auth.role,
      status: auth.status,
      emailVerified: false,
    });
    setActiveTab(resumeBooking ? 'find-a-bus' : defaultTabForRole());
    setAuthModalOpen(false);
    setAuthPromptNote(null);
    fetchMe()
      .then((me) => setUser(me))
      .catch(() => {});
  }

  async function handleLogout() {
    await logoutUser();
    setUser(null);
    setProfile(null);
    setUnreadCount(0);
    setActiveTab('find-a-bus');
  }

  function openAuthPrompt(reason?: string) {
    setAuthPromptNote(reason ?? null);
    setAuthModalOpen(true);
  }

  const isUp = health?.status === 'UP';
  const statusState: 'up' | 'down' | 'loading' = state === 'loading' ? 'loading' : isUp ? 'up' : 'down';
  const canOpenAccount = Boolean(user && user.role !== 'ADMIN');
  const operatorProfile = user?.role === 'OPERATOR' && profile && 'companyName' in profile ? profile : null;
  const isOperatorVerified = user?.role === 'OPERATOR' && operatorProfile?.status === 'VERIFIED';

  useEffect(() => {
    if (
      user?.role === 'OPERATOR'
      && !isOperatorVerified
      && activeTab !== 'home'
      && activeTab !== 'account'
      && activeTab !== 'notifications'
    ) {
      setActiveTab('home');
    }
  }, [user?.role, isOperatorVerified, activeTab]);

  const navItems: NavItem[] = useMemo(() => {
    if (!user) {
      return [
        { id: 'find-a-bus', label: 'Find & book' },
        { id: 'features', label: 'How it works' },
      ];
    }

    switch (user.role) {
      case 'PASSENGER':
        return [
          { id: 'home', label: 'Home' },
          { id: 'find-a-bus', label: 'Find & book' },
          { id: 'journey-planner', label: 'Journey planner' },
          { id: 'live-fleet', label: 'Live map' },
          { id: 'trip-feedback', label: 'Feedback' },
          { id: 'account', label: 'Account' },
        ];
      case 'DRIVER':
        return [
          { id: 'home', label: 'Home' },
          { id: 'driver-dashboard', label: 'My trips' },
          { id: 'live-fleet', label: 'Live map' },
          { id: 'account', label: 'Account' },
        ];
      case 'OPERATOR':
        return isOperatorVerified
          ? [
              { id: 'home', label: 'Home' },
              { id: 'fleet-management', label: 'Fleet' },
              { id: 'operator-insights', label: 'Insights' },
              { id: 'live-fleet', label: 'Live map' },
              { id: 'account', label: 'Account' },
            ]
          : [
              { id: 'home', label: 'Home' },
              { id: 'account', label: 'Account' },
            ];
      case 'ADMIN':
        return [
          { id: 'home', label: 'Home' },
          { id: 'admin-tools', label: 'Approvals' },
          { id: 'admin-users', label: 'Users & Fleet' },
          { id: 'admin-remove', label: 'Remove' },
          { id: 'live-fleet', label: 'Live map' },
          { id: 'system-api', label: 'System' },
        ];
    }
  }, [user, isOperatorVerified]);

  function handleNavSelect(id: string) {
    if (!user) {
      document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      return;
    }
    if (id === activeTab) {
      scrollToTopInstant();
      return;
    }
    setActiveTab(id);
  }

  const displayName = profile && 'companyName' in profile
    ? profile.companyName
    : user?.fullName || user?.email || '';

  const showPassengerBooker =
    !user || (user.role === 'PASSENGER' && (activeTab === 'home' || activeTab === 'find-a-bus'));

  return (
    <div className="app-shell">
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>
      <Navbar
        items={navItems}
        activeId={user ? activeTab : undefined}
        onSelect={user ? handleNavSelect : undefined}
        subtitle={user ? `${roleLabels[user.role]} portal` : 'Live transit & booking'}
        statusLabel={state === 'loading' ? 'Connecting…' : 'Service offline'}
        statusState={statusState}
        theme={theme}
        onToggleTheme={() => setTheme((current) => (current === 'dark' ? 'light' : 'dark'))}
        signedIn={Boolean(user)}
        userLabel={displayName}
        roleLabel={user ? roleLabels[user.role] : undefined}
        canOpenAccount={canOpenAccount}
        accountActive={activeTab === 'account'}
        onOpenAccount={canOpenAccount ? () => handleNavSelect('account') : undefined}
        onOpenAuth={!user ? () => openAuthPrompt() : undefined}
        unreadCount={unreadCount}
        notificationsActive={activeTab === 'notifications'}
        onOpenNotifications={user ? () => handleNavSelect('notifications') : undefined}
        checkingSession={checkingSession}
        onLogout={() => void handleLogout()}
      />

      <main id="main-content">
        {state === 'error' && (
          <div className="notice notice-error connection-banner" role="alert">
            <div>
              <strong>Unable to reach Smart Bus right now.</strong>
              <span>{error ?? 'Please check that the service is running and try again.'}</span>
            </div>
            <button type="button" onClick={() => void loadPublic()}>
              Retry
            </button>
          </div>
        )}

        {!user && (
          <section className="guest-hero">
            <div className="guest-hero-copy">
              <span className="hero-pill">
                <span className="hero-pill-dot" />
                Live city transit & instant booking
              </span>
              <h1>Find your bus, pick a seat, and ride with confidence.</h1>
              <p className="lede">
                Browse stops, check live arrivals, and choose your seats right away — only sign in
                when you are ready to book.
              </p>
            </div>
            <div className="guest-hero-actions">
              <a className="primary-button hero-cta" href="#find-a-bus">
                Search buses
              </a>
              <button
                type="button"
                className="secondary-button hero-cta"
                onClick={() => openAuthPrompt()}
              >
                Sign in / Register
              </button>
            </div>
          </section>
        )}

        {user && (
          <div className="mobile-tab-bar" role="tablist" aria-label="Workspace sections">
            {navItems.map((item) => {
              const isActive = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  role="tab"
                  aria-selected={isActive}
                  className={`workspace-tab ${isActive ? 'active' : ''}`}
                  onClick={() => handleNavSelect(item.id)}
                >
                  {item.label}
                </button>
              );
            })}
          </div>
        )}

        {user && operatorProfile && operatorProfile.status !== 'VERIFIED' && activeTab !== 'home' && (
          <div className={`notice ${operatorProfile.status === 'REJECTED' ? 'notice-error' : 'notice-info'} inline`}>
            <span>
              Operator application for <strong>{operatorProfile.companyName}</strong> ({operatorProfile.registrationNumber}):{' '}
              <strong>{operatorProfile.status === 'REJECTED' ? 'Declined' : 'Pending approval'}</strong>
              {operatorProfile.status === 'REJECTED' && operatorProfile.rejectionReason
                ? ` — ${operatorProfile.rejectionReason}`
                : ''}
            </span>
          </div>
        )}

        {user && profileError && <div className="notice notice-error inline">{profileError}</div>}

        <div className={user ? 'workspace-shell' : 'guest-booker-shell'}>
          {showPassengerBooker && (
            <div id="find-a-bus">
              <PassengerPanel
                signedIn={Boolean(user)}
                onRequireAuth={(reason) => openAuthPrompt(reason)}
              />
            </div>
          )}

          {user && activeTab === 'home' && (
            <div id="home" className={user.role === 'PASSENGER' ? 'home-below-booker' : undefined}>
              <HomePanel
                user={user}
                profile={profile}
                profileLoading={profileLoading}
                unreadCount={unreadCount}
                onNavigate={setActiveTab}
                onRefreshProfile={user.role === 'OPERATOR' ? () => void refreshOperatorStatus() : undefined}
              />
            </div>
          )}

          {user && activeTab === 'account' && user.role !== 'ADMIN' && (
            <div id="account">
              <AccountPanel
                user={user}
                profile={profile}
                onUserUpdated={(updated) => setUser(updated)}
              />
            </div>
          )}

          {user && activeTab === 'notifications' && (
            <div id="notifications">
              <NotificationPanel onUnreadChange={setUnreadCount} />
            </div>
          )}

          {user?.role === 'PASSENGER' && activeTab === 'journey-planner' && (
            <div id="journey-planner">
              <PlannerPanel />
            </div>
          )}

          {user?.role === 'PASSENGER' && activeTab === 'trip-feedback' && (
            <div id="trip-feedback">
              <PassengerEngagementPanel />
            </div>
          )}

          {user?.role === 'DRIVER' && activeTab === 'driver-dashboard' && (
            <div id="driver-dashboard">
              <DriverPanel />
            </div>
          )}

          {isOperatorVerified && activeTab === 'fleet-management' && (
            <div id="fleet-management">
              <FleetPanel />
            </div>
          )}

          {isOperatorVerified && activeTab === 'operator-insights' && (
            <div id="operator-insights">
              <OperatorInsightsPanel />
            </div>
          )}

          {user?.role === 'ADMIN' && activeTab === 'admin-tools' && (
            <div id="admin-tools">
              <AdminPanel />
            </div>
          )}

          {user?.role === 'ADMIN' && activeTab === 'admin-users' && (
            <div id="admin-users">
              <AdminUsersPanel />
            </div>
          )}

          {user?.role === 'ADMIN' && activeTab === 'admin-remove' && (
            <div id="admin-remove">
              <AdminManagePanel />
            </div>
          )}

          {user && (user.role !== 'OPERATOR' || isOperatorVerified) && activeTab === 'live-fleet' && (
            <div id="live-fleet">
              <TrackingPanel />
            </div>
          )}

          {user?.role === 'ADMIN' && activeTab === 'system-api' && (
            <div id="system-api" className="system-api-stack">
              <section className="stat-grid" aria-label="Platform summary">
                <Stat label="API health" value={health?.status ?? '—'} />
                <Stat label="Version" value={platform?.version ?? '—'} />
                <Stat label="Environment" value={platform?.environment ?? '—'} />
                <Stat label="Modules" value={platform ? String(platform.modules.length) : '—'} />
              </section>

              <section className="panel">
                <div className="panel-title">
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

        {!user && (
          <section className="section" id="features">
            <div className="section-heading">
              <div>
                <p className="eyebrow">How it works</p>
                <h2>From stop search to boarding in three steps</h2>
              </div>
            </div>
            <div className="feature-grid">
              {journeySteps.map((item) => (
                <article className="panel feature-card" key={item.step}>
                  <span className="step-number">{item.step}</span>
                  <h3>{item.title}</h3>
                  <p>{item.description}</p>
                </article>
              ))}
            </div>
          </section>
        )}
      </main>

      {authModalOpen && !user && (
        <div
          className="modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-label="Sign in to Smart Bus"
          onClick={(event) => {
            if (event.target === event.currentTarget) {
              setAuthModalOpen(false);
              setAuthPromptNote(null);
            }
          }}
        >
          <div className="modal-shell">
            <button
              type="button"
              className="icon-button modal-close"
              aria-label="Close sign in dialog"
              onClick={() => {
                setAuthModalOpen(false);
                setAuthPromptNote(null);
              }}
            >
              ✕
            </button>
            <AuthPanel onAuthenticated={handleAuthenticated} promptNote={authPromptNote} />
          </div>
        </div>
      )}

      <ScrollToTop />

      <footer>
        <span>Smart Bus</span>
        <span>{user ? `${roleLabels[user.role]} portal` : 'Live transit & booking'}</span>
      </footer>
    </div>
  );
}
