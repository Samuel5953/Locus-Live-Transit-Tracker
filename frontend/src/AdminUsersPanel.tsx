import { useCallback, useEffect, useMemo, useState } from 'react';
import { fetchAdminUsers, type AdminUsersOverview } from './api';

type DirectoryFilter = 'ALL' | 'PASSENGER' | 'OPERATOR' | 'BUSES';

function formatDate(value: string | null): string {
  if (!value) {
    return 'Never';
  }
  return new Date(value).toLocaleDateString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  });
}

function formatBusType(busType: string): string {
  return busType.replaceAll('_', ' ');
}

export default function AdminUsersPanel() {
  const [overview, setOverview] = useState<AdminUsersOverview | null>(null);
  const [filter, setFilter] = useState<DirectoryFilter>('ALL');
  const [query, setQuery] = useState('');
  const [showDeclined, setShowDeclined] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setOverview(await fetchAdminUsers());
      setError(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load directory');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const normalizedQuery = query.trim().toLowerCase();

  const filteredUsers = useMemo(() => {
    if (!overview || filter === 'BUSES') {
      return [];
    }
    return overview.users.filter((item) => {
      if (filter !== 'ALL' && item.role !== filter) {
        return false;
      }
      if (!normalizedQuery) {
        return true;
      }
      return [
        item.fullName,
        item.email,
        item.phone ?? '',
        item.companyName ?? '',
        item.registrationNumber ?? '',
      ].some((value) => value.toLowerCase().includes(normalizedQuery));
    });
  }, [overview, filter, normalizedQuery]);

  const filteredBuses = useMemo(() => {
    if (!overview || (filter !== 'BUSES' && filter !== 'ALL')) {
      return [];
    }
    return overview.buses.filter((bus) => {
      if (!normalizedQuery) {
        return true;
      }
      return [
        bus.registrationNumber,
        bus.companyName,
        bus.model ?? '',
        bus.busType,
      ].some((value) => value.toLowerCase().includes(normalizedQuery));
    });
  }, [overview, filter, normalizedQuery]);

  return (
    <article className="panel role-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Users & Fleet</p>
          <h2>Customers, operators & buses</h2>
          <p className="panel-subtitle">
            Overview of active customers, bus operators, and available buses across the network.
          </p>
        </div>
        <button
          type="button"
          className="secondary-button"
          disabled={loading}
          onClick={() => void load()}
        >
          {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}

      <div className="admin-users-section">
        {overview && (
          <>
            <div className="stat-grid admin-users-stats" aria-label="Directory overview summary">
              <article className="stat-card">
                <span>Customers</span>
                <strong>{overview.totalCustomers}</strong>
                <small>Registered riders</small>
              </article>
              <article className="stat-card">
                <span>Operators</span>
                <strong>{overview.totalOperators}</strong>
                <small>{overview.verifiedOperators} verified · {overview.pendingOperators} pending</small>
              </article>
              <article className="stat-card">
                <span>Buses available</span>
                <strong>{overview.availableBuses}</strong>
                <small>{overview.totalBuses} registered total</small>
              </article>
              <article className="stat-card">
                <span>Active accounts</span>
                <strong>{overview.activeAccounts}</strong>
                <small>{overview.totalUsers} total in directory</small>
              </article>
            </div>
          </>
        )}

        <div className="admin-users-toolbar">
          <div className="mode-switch" role="group" aria-label="Filter directory">
            <button
              type="button"
              className={filter === 'ALL' ? 'active' : ''}
              onClick={() => setFilter('ALL')}
            >
              All
            </button>
            <button
              type="button"
              className={filter === 'PASSENGER' ? 'active' : ''}
              onClick={() => setFilter('PASSENGER')}
            >
              Customers
            </button>
            <button
              type="button"
              className={filter === 'OPERATOR' ? 'active' : ''}
              onClick={() => setFilter('OPERATOR')}
            >
              Operators
            </button>
            <button
              type="button"
              className={filter === 'BUSES' ? 'active' : ''}
              onClick={() => setFilter('BUSES')}
            >
              Buses
            </button>
          </div>
          <input
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search name, email, company, bus reg or model"
            aria-label="Search directory"
          />
        </div>

        {filter !== 'BUSES' && (
          <>
            {!loading && filteredUsers.length === 0 ? (
              <p className="empty-state">No matching customers or operators found.</p>
            ) : (
              <div className="fleet-list">
                {filteredUsers.map((entry) => (
                  <article className="admin-user-card" key={entry.id}>
                    <div className="admin-user-head">
                      <div>
                        <strong>{entry.fullName}</strong>
                        <span>{entry.email}</span>
                      </div>
                      <div className="admin-user-badges">
                        <span className="tag-badge">
                          {entry.role === 'PASSENGER' ? 'Customer' : 'Operator'}
                        </span>
                        <span className={`chip ${entry.status === 'ACTIVE' ? 'chip-on' : 'alert-high'}`}>
                          {entry.status}
                        </span>
                        {entry.role === 'OPERATOR' && entry.operatorStatus && (
                          <span
                            className={`chip ${
                              entry.operatorStatus === 'VERIFIED' ? 'chip-on' : 'alert-medium'
                            }`}
                          >
                            {entry.operatorStatus}
                          </span>
                        )}
                      </div>
                    </div>

                    <dl className="admin-user-details">
                      <div>
                        <dt>Phone</dt>
                        <dd>{entry.phone || 'Not provided'}</dd>
                      </div>
                      <div>
                        <dt>Joined</dt>
                        <dd>{formatDate(entry.createdAt)}</dd>
                      </div>
                      <div>
                        <dt>Last login</dt>
                        <dd>{formatDate(entry.lastLoginAt)}</dd>
                      </div>
                      {entry.role === 'PASSENGER' ? (
                        <div>
                          <dt>Bookings</dt>
                          <dd>{entry.bookingCount}</dd>
                        </div>
                      ) : (
                        <>
                          <div>
                            <dt>Company</dt>
                            <dd>{entry.companyName ?? '—'}</dd>
                          </div>
                          <div>
                            <dt>Registration</dt>
                            <dd>{entry.registrationNumber ?? '—'}</dd>
                          </div>
                          <div>
                            <dt>Fleet size</dt>
                            <dd>{entry.busCount} {entry.busCount === 1 ? 'bus' : 'buses'}</dd>
                          </div>
                        </>
                      )}
                    </dl>
                  </article>
                ))}
              </div>
            )}
          </>
        )}

        {(filter === 'BUSES' || (filter === 'ALL' && filteredBuses.length > 0)) && (
          <div className="directory-buses-block">
            <h3 className="directory-subheading">
              Buses available ({filteredBuses.filter((bus) => bus.active).length} active · {filteredBuses.length} shown)
            </h3>
            {filteredBuses.length === 0 ? (
              <p className="empty-state">No buses registered yet.</p>
            ) : (
              <div className="fleet-list">
                {filteredBuses.map((bus) => (
                  <article className="admin-user-card" key={bus.id}>
                    <div className="admin-user-head">
                      <div>
                        <strong>{bus.registrationNumber}</strong>
                        <span>{bus.companyName}{bus.model ? ` · ${bus.model}` : ''}</span>
                      </div>
                      <div className="admin-user-badges">
                        <span className="tag-badge">{formatBusType(bus.busType)}</span>
                        <span className={`chip ${bus.active ? 'chip-on' : 'alert-high'}`}>
                          {bus.active ? 'Available' : 'Inactive'}
                        </span>
                      </div>
                    </div>
                    <dl className="admin-user-details">
                      <div>
                        <dt>Operator</dt>
                        <dd>{bus.companyName}</dd>
                      </div>
                      <div>
                        <dt>Capacity</dt>
                        <dd>{bus.capacity} seats</dd>
                      </div>
                      <div>
                        <dt>Seating</dt>
                        <dd>{bus.hasReservedSeats ? 'Reserved seats' : 'General seating'}</dd>
                      </div>
                    </dl>
                  </article>
                ))}
              </div>
            )}
          </div>
        )}

        {overview && overview.declinedOperators.length > 0 && filter === 'OPERATOR' && (
          <div className="declined-toggle-wrap">
            <button
              type="button"
              className="secondary-button small"
              onClick={() => setShowDeclined((current) => !current)}
            >
              {showDeclined
                ? `Hide declined applications (${overview.declinedOperators.length})`
                : `Show declined applications (${overview.declinedOperators.length})`}
            </button>

            {showDeclined && (
              <div className="fleet-list declined-list">
                {overview.declinedOperators.map((entry) => (
                  <article className="admin-user-card" key={entry.id}>
                    <div className="admin-user-head">
                      <div>
                        <strong>{entry.companyName ?? entry.fullName}</strong>
                        <span>{entry.fullName} · {entry.email}</span>
                      </div>
                      <div className="admin-user-badges">
                        <span className="chip alert-high">Declined</span>
                      </div>
                    </div>
                    {entry.rejectionReason && (
                      <p className="admin-user-rejection">
                        <strong>Reason:</strong> {entry.rejectionReason}
                      </p>
                    )}
                  </article>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </article>
  );
}
