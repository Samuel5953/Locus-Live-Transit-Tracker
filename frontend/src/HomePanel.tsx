import { useCallback, useEffect, useState } from 'react';
import {
  fetchAdminUsers,
  fetchBookings,
  fetchBuses,
  fetchDriverTrips,
  fetchLiveTrips,
  fetchOperatorDisruptions,
  fetchPendingOperators,
  fetchReminders,
  fetchRoutes,
  fetchTrips,
  type AdminUsersOverview,
  type Booking,
  type Bus,
  type Disruption,
  type DriverTrip,
  type LiveTrip,
  type OperatorProfile,
  type PendingOperator,
  type Reminder,
  type Route,
  type Trip,
  type UserResponse,
} from './api';
import { formatDate } from './dates';

interface HomePanelProps {
  user: UserResponse;
  profile: OperatorProfile | UserResponse | null;
  profileLoading?: boolean;
  unreadCount: number;
  onNavigate: (tabId: string) => void;
  onRefreshProfile?: () => void;
}

interface QuickAction {
  id: string;
  title: string;
  description: string;
}

const roleLabels: Record<UserResponse['role'], string> = {
  ADMIN: 'Administrator',
  OPERATOR: 'Operator',
  DRIVER: 'Driver',
  PASSENGER: 'Passenger',
};

function quickActionsForRole(role: UserResponse['role']): QuickAction[] {
  switch (role) {
    case 'PASSENGER':
      return [
        { id: 'find-a-bus', title: 'Find & book', description: 'Search stops, pick seats, and get QR tickets.' },
        { id: 'journey-planner', title: 'Journey planner', description: 'Plan multi-bus transfers and check occupancy.' },
        { id: 'live-fleet', title: 'Live map', description: 'Track buses moving across the city in real time.' },
        { id: 'account', title: 'Account', description: 'Update your details or change your password.' },
      ];
    case 'DRIVER':
      return [
        { id: 'driver-dashboard', title: 'My trips', description: 'Start trips, share live GPS, and check tickets.' },
        { id: 'live-fleet', title: 'Live map', description: 'View active fleet movement and signal status.' },
        { id: 'account', title: 'Account', description: 'Update your details or change your password.' },
      ];
    case 'OPERATOR':
      return [
        { id: 'fleet-management', title: 'Fleet', description: 'Manage buses, stops, routes, drivers, and schedules.' },
        { id: 'operator-insights', title: 'Insights', description: 'Review ridership, alerts, ratings, and lost items.' },
        { id: 'live-fleet', title: 'Live map', description: 'Monitor live vehicle locations across routes.' },
        { id: 'account', title: 'Account', description: 'Update your details or change your password.' },
      ];
    case 'ADMIN':
      return [
        { id: 'admin-tools', title: 'Approvals', description: 'Approve or decline pending bus operator applications.' },
        { id: 'admin-users', title: 'Users & Fleet', description: 'View customers, active operators, and available buses.' },
        { id: 'admin-remove', title: 'Remove', description: 'Remove any customer, driver, operator, or bus.' },
        { id: 'live-fleet', title: 'Live map', description: 'Inspect active vehicles and live tracking streams.' },
        { id: 'system-api', title: 'System', description: 'Check service health, active modules, and API docs.' },
      ];
  }
}

export default function HomePanel({
  user,
  profile,
  profileLoading = false,
  unreadCount,
  onNavigate,
  onRefreshProfile,
}: HomePanelProps) {
  const [loading, setLoading] = useState(true);
  const [liveTrips, setLiveTrips] = useState<LiveTrip[]>([]);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [driverTrips, setDriverTrips] = useState<DriverTrip[]>([]);
  const [buses, setBuses] = useState<Bus[]>([]);
  const [routes, setRoutes] = useState<Route[]>([]);
  const [trips, setTrips] = useState<Trip[]>([]);
  const [disruptions, setDisruptions] = useState<Disruption[]>([]);
  const [pendingOperators, setPendingOperators] = useState<PendingOperator[]>([]);
  const [adminOverview, setAdminOverview] = useState<AdminUsersOverview | null>(null);

  const operatorProfile = user.role === 'OPERATOR' && profile && 'companyName' in profile ? profile : null;
  const isVerifiedOperator = user.role !== 'OPERATOR' || operatorProfile?.status === 'VERIFIED';

  const load = useCallback(async () => {
    setLoading(true);
    try {
      if (user.role === 'OPERATOR' && !isVerifiedOperator) {
        return;
      }

      const livePromise = fetchLiveTrips().catch(() => [] as LiveTrip[]);

      if (user.role === 'PASSENGER') {
        const [liveData, bookingData, reminderData] = await Promise.all([
          livePromise,
          fetchBookings().catch(() => [] as Booking[]),
          fetchReminders().catch(() => [] as Reminder[]),
        ]);
        setLiveTrips(liveData);
        setBookings(bookingData);
        setReminders(reminderData);
      } else if (user.role === 'DRIVER') {
        const [liveData, tripData] = await Promise.all([
          livePromise,
          fetchDriverTrips().catch(() => [] as DriverTrip[]),
        ]);
        setLiveTrips(liveData);
        setDriverTrips(tripData);
      } else if (user.role === 'OPERATOR') {
        const [liveData, busData, routeData, tripData, disruptionData] = await Promise.all([
          livePromise,
          fetchBuses().catch(() => [] as Bus[]),
          fetchRoutes().catch(() => [] as Route[]),
          fetchTrips().catch(() => [] as Trip[]),
          fetchOperatorDisruptions().catch(() => [] as Disruption[]),
        ]);
        setLiveTrips(liveData);
        setBuses(busData);
        setRoutes(routeData);
        setTrips(tripData);
        setDisruptions(disruptionData);
      } else {
        const [liveData, pendingData, usersData] = await Promise.all([
          livePromise,
          fetchPendingOperators().catch(() => [] as PendingOperator[]),
          fetchAdminUsers().catch(() => null),
        ]);
        setLiveTrips(liveData);
        setPendingOperators(pendingData);
        setAdminOverview(usersData);
      }
    } finally {
      setLoading(false);
    }
  }, [user.role, isVerifiedOperator]);

  useEffect(() => {
    void load();
  }, [load]);

  const displayName = profile && 'companyName' in profile
    ? profile.companyName
    : user.fullName || user.email;

  const confirmedBookings = bookings.filter((b) => b.status === 'CONFIRMED').length;
  const activeReminders = reminders.filter((r) => r.status === 'ACTIVE').length;
  const inProgressDriverTrips = driverTrips.filter((t) => t.status === 'IN_PROGRESS').length;
  const scheduledDriverTrips = driverTrips.filter((t) => t.status === 'SCHEDULED').length;
  const activeDisruptions = disruptions.filter((d) => d.active).length;

  const actions = quickActionsForRole(user.role);

  if (user.role === 'OPERATOR' && !isVerifiedOperator) {
    const isDeclined = operatorProfile?.status === 'REJECTED';
    const statusLabel = profileLoading
      ? 'Checking status…'
      : isDeclined
        ? 'Declined'
        : 'Pending approval';

    return (
      <section className="panel home-panel">
        <div className="panel-title">
          <div>
            <p className="eyebrow">Application status · {roleLabels[user.role]}</p>
            <h2>Welcome, {displayName}</h2>
            <p className="panel-subtitle">
              {profileLoading
                ? 'Checking your operator approval status with Smart Bus.'
                : isDeclined
                  ? 'Your bus operator application was reviewed and declined by an administrator.'
                  : 'Your bus operator application is awaiting administrator review.'}
            </p>
          </div>
          <button
            type="button"
            className="secondary-button small"
            disabled={profileLoading}
            onClick={() => {
              if (onRefreshProfile) {
                onRefreshProfile();
              } else {
                void load();
              }
            }}
          >
            {profileLoading ? 'Checking…' : 'Refresh status'}
          </button>
        </div>

        <article className={`operator-status-card ${isDeclined ? 'is-declined' : 'is-pending'}`}>
          <div className="operator-status-head">
            <div>
              <p className="eyebrow">Request status</p>
              <h3>
                {profileLoading
                  ? 'Loading request details…'
                  : isDeclined
                    ? 'Application declined'
                    : 'Pending admin approval'}
              </h3>
            </div>
            <span className={`chip ${isDeclined ? 'alert-high' : 'alert-medium'}`}>
              {statusLabel}
            </span>
          </div>

          {!profileLoading && operatorProfile && (
            <>
              <p className="operator-status-summary">
                {isDeclined
                  ? `Your application for ${operatorProfile.companyName} (${operatorProfile.registrationNumber}) was not approved.`
                  : `Your application for ${operatorProfile.companyName} (${operatorProfile.registrationNumber}) is currently pending review.`}
              </p>

              {isDeclined && (
                <div className="notice notice-error inline operator-decline-callout" role="alert">
                  <div>
                    <strong>Decline reason</strong>
                    <span>
                      {operatorProfile.rejectionReason?.trim()
                        || 'No specific reason was provided by the administrator.'}
                    </span>
                  </div>
                </div>
              )}

              <dl className="operator-status-details">
                <div>
                  <dt>Company</dt>
                  <dd>{operatorProfile.companyName}</dd>
                </div>
                <div>
                  <dt>Registration no.</dt>
                  <dd>{operatorProfile.registrationNumber}</dd>
                </div>
                <div>
                  <dt>Contact account</dt>
                  <dd>{user.fullName || user.email}</dd>
                </div>
                {operatorProfile.createdAt && (
                  <div>
                    <dt>Submitted</dt>
                    <dd>{formatDate(operatorProfile.createdAt)}</dd>
                  </div>
                )}
              </dl>

              <div className="notice notice-info inline operator-status-note">
                <span>
                  {isDeclined
                    ? 'Fleet features such as adding buses, routes, drivers, and schedules remain unavailable for declined requests.'
                    : 'Fleet management features (adding buses, routes, drivers, and schedules) will unlock once an administrator approves your request.'}
                </span>
              </div>
            </>
          )}
        </article>
      </section>
    );
  }

  return (
    <section className="panel home-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Overview · {roleLabels[user.role]}</p>
          <h2>Welcome back, {displayName}</h2>
          <p className="panel-subtitle">
            {user.role === 'PASSENGER' && 'Your trips, upcoming bookings, and live network activity at a glance.'}
            {user.role === 'DRIVER' && 'Your assigned runs, active trips, and live fleet status.'}
            {user.role === 'OPERATOR' && 'Summary of your fleet, active routes, scheduled trips, and service alerts.'}
            {user.role === 'ADMIN' && 'Platform-wide user overview, pending operator applications, and live transit activity.'}
          </p>
        </div>
        <button
          type="button"
          className="secondary-button small"
          disabled={loading}
          onClick={() => void load()}
        >
          {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      {user.role === 'PASSENGER' && (
        <div className="stat-grid home-stats" aria-label="Passenger overview">
          <article className="stat-card">
            <span>Total bookings</span>
            <strong>{bookings.length}</strong>
            <small>{confirmedBookings} confirmed</small>
          </article>
          <article className="stat-card">
            <span>Arrival reminders</span>
            <strong>{activeReminders}</strong>
            <small>Active alerts</small>
          </article>
          <article className="stat-card">
            <span>Live buses</span>
            <strong>{liveTrips.length}</strong>
            <small>On the road now</small>
          </article>
          <article className="stat-card">
            <span>Unread alerts</span>
            <strong>{unreadCount}</strong>
            <small>In your inbox</small>
          </article>
        </div>
      )}

      {user.role === 'DRIVER' && (
        <div className="stat-grid home-stats" aria-label="Driver overview">
          <article className="stat-card">
            <span>Assigned trips</span>
            <strong>{driverTrips.length}</strong>
            <small>{scheduledDriverTrips} scheduled</small>
          </article>
          <article className="stat-card">
            <span>In progress</span>
            <strong>{inProgressDriverTrips}</strong>
            <small>Active runs</small>
          </article>
          <article className="stat-card">
            <span>Live fleet</span>
            <strong>{liveTrips.length}</strong>
            <small>Tracked buses</small>
          </article>
          <article className="stat-card">
            <span>Unread alerts</span>
            <strong>{unreadCount}</strong>
            <small>In your inbox</small>
          </article>
        </div>
      )}

      {user.role === 'OPERATOR' && (
        <div className="stat-grid home-stats" aria-label="Operator overview">
          <article className="stat-card">
            <span>Fleet buses</span>
            <strong>{buses.length}</strong>
            <small>Registered vehicles</small>
          </article>
          <article className="stat-card">
            <span>Routes</span>
            <strong>{routes.length}</strong>
            <small>Configured lines</small>
          </article>
          <article className="stat-card">
            <span>Trips</span>
            <strong>{trips.length}</strong>
            <small>{liveTrips.length} live now</small>
          </article>
          <article className="stat-card">
            <span>Disruptions</span>
            <strong>{activeDisruptions}</strong>
            <small>Currently active</small>
          </article>
        </div>
      )}

      {user.role === 'ADMIN' && (
        <div className="stat-grid home-stats" aria-label="Administrator overview">
          <article className="stat-card">
            <span>Pending approvals</span>
            <strong>{pendingOperators.length}</strong>
            <small>Awaiting review</small>
          </article>
          <article className="stat-card">
            <span>Network directory</span>
            <strong>{adminOverview ? adminOverview.totalUsers : '—'}</strong>
            <small>
              {adminOverview
                ? `${adminOverview.totalCustomers} customers · ${adminOverview.totalOperators} operators · ${adminOverview.availableBuses} buses`
                : 'Loading directory'}
            </small>
          </article>
          <article className="stat-card">
            <span>Active accounts</span>
            <strong>{adminOverview ? adminOverview.activeAccounts : '—'}</strong>
            <small>
              {adminOverview ? `${adminOverview.verifiedOperators} verified operators` : '—'}
            </small>
          </article>
          <article className="stat-card">
            <span>Live trips</span>
            <strong>{liveTrips.length}</strong>
            <small>Buses active now</small>
          </article>
        </div>
      )}

      {user.role === 'PASSENGER' && bookings.length > 0 && (
        <div className="home-recent">
          <h3>Recent bookings</h3>
          <div className="fleet-list">
            {bookings.slice(0, 3).map((booking) => (
              <article className="fleet-item" key={booking.bookingId}>
                <div>
                  <strong>{booking.reference} · {booking.routeCode ?? 'Route'}</strong>
                  <span>
                    {booking.boardingStopName ?? 'Origin'} → {booking.alightingStopName ?? 'Destination'} ·{' '}
                    {booking.passengerCount} passenger{booking.passengerCount === 1 ? '' : 's'}
                  </span>
                </div>
                <div className="fleet-meta">
                  <span className={`chip ${booking.status === 'CONFIRMED' ? 'chip-on' : ''}`}>
                    {booking.status === 'PENDING_PAYMENT' ? 'Awaiting payment' : booking.status}
                  </span>
                  <span>{booking.fareAmount.toFixed(2)} {booking.currency}</span>
                </div>
              </article>
            ))}
          </div>
        </div>
      )}

      {user.role === 'DRIVER' && driverTrips.length > 0 && (
        <div className="home-recent">
          <h3>Assigned runs</h3>
          <div className="fleet-list">
            {driverTrips.slice(0, 3).map((trip) => (
              <article className="fleet-item" key={trip.id}>
                <div>
                  <strong>{trip.routeCode ?? 'Route'} · {trip.routeName ?? 'Scheduled trip'}</strong>
                  <span>{formatDate(trip.serviceDate)} · {trip.busRegistration ?? 'Bus'}</span>
                </div>
                <div className="fleet-meta">
                  <span className={`chip ${trip.status === 'IN_PROGRESS' ? 'chip-on' : ''}`}>
                    {trip.status.replace('_', ' ')}
                  </span>
                </div>
              </article>
            ))}
          </div>
        </div>
      )}

      <div className="home-actions-section">
        <h3>Quick navigation</h3>
        <div className="home-quick-grid">
          {actions.map((action) => (
            <button
              key={action.id}
              type="button"
              className="home-quick-card"
              onClick={() => onNavigate(action.id)}
            >
              <strong>{action.title}</strong>
              <span>{action.description}</span>
            </button>
          ))}
        </div>
      </div>
    </section>
  );
}
