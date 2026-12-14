import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  deleteAdminBus,
  deleteAdminOperator,
  deleteAdminUser,
  fetchAdminUsers,
  type AdminBusSummary,
  type AdminUserSummary,
  type AdminUsersOverview,
} from './api';

type RemovalSection = 'USERS' | 'OPERATORS' | 'BUSES';

export default function AdminManagePanel() {
  const [overview, setOverview] = useState<AdminUsersOverview | null>(null);
  const [section, setSection] = useState<RemovalSection>('USERS');
  const [query, setQuery] = useState('');
  const [confirmKey, setConfirmKey] = useState<string | null>(null);
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setOverview(await fetchAdminUsers());
      setError(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load records');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const normalizedQuery = query.trim().toLowerCase();

  const removableUsers = useMemo<AdminUserSummary[]>(() => {
    if (!overview) {
      return [];
    }
    const customers = overview.users.filter((item) => item.role === 'PASSENGER');
    const all = [...customers, ...overview.drivers];
    if (!normalizedQuery) {
      return all;
    }
    return all.filter((item) =>
      [item.fullName, item.email, item.phone ?? '', item.role]
        .some((value) => value.toLowerCase().includes(normalizedQuery)),
    );
  }, [overview, normalizedQuery]);

  const removableOperators = useMemo<AdminUserSummary[]>(() => {
    if (!overview) {
      return [];
    }
    const activeOps = overview.users.filter((item) => item.role === 'OPERATOR');
    const all = [...activeOps, ...overview.declinedOperators];
    if (!normalizedQuery) {
      return all;
    }
    return all.filter((item) =>
      [item.companyName ?? '', item.fullName, item.email, item.registrationNumber ?? '']
        .some((value) => value.toLowerCase().includes(normalizedQuery)),
    );
  }, [overview, normalizedQuery]);

  const removableBuses = useMemo<AdminBusSummary[]>(() => {
    if (!overview) {
      return [];
    }
    if (!normalizedQuery) {
      return overview.buses;
    }
    return overview.buses.filter((bus) =>
      [bus.registrationNumber, bus.companyName, bus.model ?? '', bus.busType]
        .some((value) => value.toLowerCase().includes(normalizedQuery)),
    );
  }, [overview, normalizedQuery]);

  async function removeUser(user: AdminUserSummary) {
    const key = `user:${user.id}`;
    setBusyKey(key);
    setError(null);
    setNotice(null);
    try {
      await deleteAdminUser(user.id);
      setConfirmKey(null);
      setNotice(`Removed user ${user.fullName}`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not remove user');
    } finally {
      setBusyKey(null);
    }
  }

  async function removeOperator(operator: AdminUserSummary) {
    if (!operator.operatorId) {
      await removeUser(operator);
      return;
    }
    const key = `operator:${operator.operatorId}`;
    setBusyKey(key);
    setError(null);
    setNotice(null);
    try {
      await deleteAdminOperator(operator.operatorId);
      setConfirmKey(null);
      setNotice(`Removed operator ${operator.companyName ?? operator.fullName}`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not remove operator');
    } finally {
      setBusyKey(null);
    }
  }

  async function removeBus(bus: AdminBusSummary) {
    const key = `bus:${bus.id}`;
    setBusyKey(key);
    setError(null);
    setNotice(null);
    try {
      await deleteAdminBus(bus.id);
      setConfirmKey(null);
      setNotice(`Removed bus ${bus.registrationNumber}`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not remove bus');
    } finally {
      setBusyKey(null);
    }
  }

  return (
    <article className="panel role-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Administration</p>
          <h2>Remove users, operators & buses</h2>
          <p className="panel-subtitle">
            Permanently remove customer or driver accounts, bus operators, or registered buses.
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
      {notice && <div className="notice notice-success inline">{notice}</div>}

      <div className="admin-users-section">
        <div className="admin-users-toolbar">
          <div className="mode-switch" role="tablist" aria-label="Choose record type to remove">
            <button
              type="button"
              role="tab"
              aria-selected={section === 'USERS'}
              className={section === 'USERS' ? 'active' : ''}
              onClick={() => { setSection('USERS'); setConfirmKey(null); }}
            >
              Users ({removableUsers.length})
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={section === 'OPERATORS'}
              className={section === 'OPERATORS' ? 'active' : ''}
              onClick={() => { setSection('OPERATORS'); setConfirmKey(null); }}
            >
              Operators ({removableOperators.length})
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={section === 'BUSES'}
              className={section === 'BUSES' ? 'active' : ''}
              onClick={() => { setSection('BUSES'); setConfirmKey(null); }}
            >
              Buses ({removableBuses.length})
            </button>
          </div>
          <input
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search by name, email, company or registration"
            aria-label="Search records to remove"
          />
        </div>

        {section === 'USERS' && (
          removableUsers.length === 0 ? (
            <p className="empty-state">No customers or drivers found.</p>
          ) : (
            <div className="fleet-list">
              {removableUsers.map((entry) => {
                const key = `user:${entry.id}`;
                const confirming = confirmKey === key;
                const busy = busyKey === key;
                return (
                  <article className="admin-user-card" key={entry.id}>
                    <div className="approval-row">
                      <div className="approval-info">
                        <strong>{entry.fullName}</strong>
                        <span>
                          {entry.email} · {entry.role === 'DRIVER' ? 'Driver' : 'Customer'}
                          {entry.phone ? ` · ${entry.phone}` : ''}
                        </span>
                      </div>
                      <div className="approval-actions">
                        <span className={`chip ${entry.status === 'ACTIVE' ? 'chip-on' : 'alert-high'}`}>
                          {entry.status}
                        </span>
                        <button
                          type="button"
                          className="danger-button small"
                          disabled={busy}
                          onClick={() => setConfirmKey(confirming ? null : key)}
                        >
                          {confirming ? 'Cancel' : 'Remove'}
                        </button>
                      </div>
                    </div>

                    {confirming && (
                      <div className="decline-box">
                        <span className="panel-subtitle">
                          Permanently remove {entry.fullName} and all associated bookings/records?
                        </span>
                        <button
                          type="button"
                          className="danger-button small"
                          disabled={busy}
                          onClick={() => void removeUser(entry)}
                        >
                          {busy ? 'Removing…' : 'Confirm remove'}
                        </button>
                      </div>
                    )}
                  </article>
                );
              })}
            </div>
          )
        )}

        {section === 'OPERATORS' && (
          removableOperators.length === 0 ? (
            <p className="empty-state">No bus operators found.</p>
          ) : (
            <div className="fleet-list">
              {removableOperators.map((entry) => {
                const key = entry.operatorId ? `operator:${entry.operatorId}` : `user:${entry.id}`;
                const confirming = confirmKey === key;
                const busy = busyKey === key;
                return (
                  <article className="admin-user-card" key={entry.id}>
                    <div className="approval-row">
                      <div className="approval-info">
                        <strong>{entry.companyName ?? entry.fullName}</strong>
                        <span>
                          {entry.fullName} · {entry.email} · {entry.registrationNumber ?? '—'} ·{' '}
                          {entry.busCount} {entry.busCount === 1 ? 'bus' : 'buses'}
                        </span>
                      </div>
                      <div className="approval-actions">
                        <span
                          className={`chip ${
                            entry.operatorStatus === 'VERIFIED'
                              ? 'chip-on'
                              : entry.operatorStatus === 'PENDING'
                                ? 'alert-medium'
                                : 'alert-high'
                          }`}
                        >
                          {entry.operatorStatus ?? entry.status}
                        </span>
                        <button
                          type="button"
                          className="danger-button small"
                          disabled={busy}
                          onClick={() => setConfirmKey(confirming ? null : key)}
                        >
                          {confirming ? 'Cancel' : 'Remove'}
                        </button>
                      </div>
                    </div>

                    {confirming && (
                      <div className="decline-box">
                        <span className="panel-subtitle">
                          Permanently remove {entry.companyName ?? entry.fullName}, its buses, routes, drivers, and trips?
                        </span>
                        <button
                          type="button"
                          className="danger-button small"
                          disabled={busy}
                          onClick={() => void removeOperator(entry)}
                        >
                          {busy ? 'Removing…' : 'Confirm remove'}
                        </button>
                      </div>
                    )}
                  </article>
                );
              })}
            </div>
          )
        )}

        {section === 'BUSES' && (
          removableBuses.length === 0 ? (
            <p className="empty-state">No buses found.</p>
          ) : (
            <div className="fleet-list">
              {removableBuses.map((bus) => {
                const key = `bus:${bus.id}`;
                const confirming = confirmKey === key;
                const busy = busyKey === key;
                return (
                  <article className="admin-user-card" key={bus.id}>
                    <div className="approval-row">
                      <div className="approval-info">
                        <strong>{bus.registrationNumber}</strong>
                        <span>
                          {bus.companyName}
                          {bus.model ? ` · ${bus.model}` : ''} · {bus.capacity} seats
                        </span>
                      </div>
                      <div className="approval-actions">
                        <span className={`chip ${bus.active ? 'chip-on' : 'alert-high'}`}>
                          {bus.active ? 'Available' : 'Inactive'}
                        </span>
                        <button
                          type="button"
                          className="danger-button small"
                          disabled={busy}
                          onClick={() => setConfirmKey(confirming ? null : key)}
                        >
                          {confirming ? 'Cancel' : 'Remove'}
                        </button>
                      </div>
                    </div>

                    {confirming && (
                      <div className="decline-box">
                        <span className="panel-subtitle">
                          Permanently remove bus {bus.registrationNumber} and its schedules/trips?
                        </span>
                        <button
                          type="button"
                          className="danger-button small"
                          disabled={busy}
                          onClick={() => void removeBus(bus)}
                        >
                          {busy ? 'Removing…' : 'Confirm remove'}
                        </button>
                      </div>
                    )}
                  </article>
                );
              })}
            </div>
          )
        )}
      </div>
    </article>
  );
}
