import { useCallback, useEffect, useState } from 'react';
import {
  approveOperator,
  fetchPendingOperators,
  rejectOperator,
  startDemoTracking,
  type DemoStart,
  type PendingOperator,
} from './api';

export default function AdminPanel() {
  const [operators, setOperators] = useState<PendingOperator[]>([]);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [decliningId, setDecliningId] = useState<string | null>(null);
  const [declineReason, setDeclineReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [demo, setDemo] = useState<DemoStart | null>(null);
  const [demoBusy, setDemoBusy] = useState(false);

  const load = useCallback(async () => {
    try {
      setOperators(await fetchPendingOperators());
      setError(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load operators');
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function approve(operator: PendingOperator) {
    setBusyId(operator.id);
    setError(null);
    setNotice(null);
    try {
      await approveOperator(operator.id);
      if (decliningId === operator.id) {
        setDecliningId(null);
        setDeclineReason('');
      }
      setNotice(`Approved ${operator.companyName}`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not approve operator');
    } finally {
      setBusyId(null);
    }
  }

  async function decline(operator: PendingOperator) {
    setBusyId(operator.id);
    setError(null);
    setNotice(null);
    try {
      await rejectOperator(operator.id, declineReason);
      setDecliningId(null);
      setDeclineReason('');
      setNotice(`Declined ${operator.companyName}`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not decline operator');
    } finally {
      setBusyId(null);
    }
  }

  async function runDemo() {
    setDemoBusy(true);
    setError(null);
    try {
      setDemo(await startDemoTracking());
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not start demo tracking');
    } finally {
      setDemoBusy(false);
    }
  }

  return (
    <article className="panel role-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Administrator</p>
          <h2>Operator approvals</h2>
        </div>
        <button type="button" className="secondary-button" onClick={() => void load()}>
          Refresh
        </button>
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}

      {operators.length === 0 ? (
        <p className="empty-state">No operators are waiting for approval.</p>
      ) : (
        <ul className="approval-list">
          {operators.map((operator) => {
            const isBusy = busyId === operator.id;
            const isDeclining = decliningId === operator.id;
            return (
              <li key={operator.id} className="approval-item">
                <div className="approval-row">
                  <div className="approval-info">
                    <strong>{operator.companyName}</strong>
                    <span>
                      {operator.fullName} · {operator.email} · {operator.registrationNumber}
                    </span>
                  </div>
                  <div className="approval-actions">
                    <button
                      type="button"
                      className="primary-button small"
                      disabled={isBusy}
                      onClick={() => void approve(operator)}
                    >
                      {isBusy && !isDeclining ? 'Approving…' : 'Approve'}
                    </button>
                    <button
                      type="button"
                      className="danger-button small"
                      disabled={isBusy}
                      onClick={() => {
                        if (isDeclining) {
                          setDecliningId(null);
                          setDeclineReason('');
                        } else {
                          setDecliningId(operator.id);
                          setDeclineReason('');
                        }
                      }}
                    >
                      {isDeclining ? 'Cancel' : 'Decline'}
                    </button>
                  </div>
                </div>

                {isDeclining && (
                  <div className="decline-box">
                    <input
                      value={declineReason}
                      onChange={(event) => setDeclineReason(event.target.value)}
                      placeholder="Reason for declining (optional)"
                      maxLength={500}
                      aria-label={`Reason for declining ${operator.companyName}`}
                    />
                    <button
                      type="button"
                      className="danger-button small"
                      disabled={isBusy}
                      onClick={() => void decline(operator)}
                    >
                      {isBusy ? 'Declining…' : 'Confirm decline'}
                    </button>
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}

      <div className="demo-block">
        <div className="panel-title">
          <div>
            <p className="eyebrow">Demo tools</p>
            <h3>Tracking fixture</h3>
          </div>
          <button
            type="button"
            className="primary-button small"
            disabled={demoBusy}
            onClick={() => void runDemo()}
          >
            {demoBusy ? 'Seeding…' : 'Seed demo tracking'}
          </button>
        </div>
        <p className="panel-subtitle">
          Creates a verified operator, driver, three trips, two live GPS streams and one stale trip.
        </p>
        {demo && (
          <div className="demo-result">
            <span><strong>Operator</strong> {demo.operatorEmail}</span>
            <span><strong>Driver</strong> {demo.driverEmail}</span>
            <span><strong>Password</strong> {demo.password}</span>
            <span><strong>Trips</strong> {demo.tripIds.length} ({demo.liveTrips} live, {demo.staleTrips} stale)</span>
          </div>
        )}
      </div>
    </article>
  );
}
