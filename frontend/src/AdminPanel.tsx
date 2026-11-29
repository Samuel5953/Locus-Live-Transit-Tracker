import { useCallback, useEffect, useState } from 'react';
import {
  approveOperator,
  fetchPendingOperators,
  startDemoTracking,
  type DemoStart,
  type PendingOperator,
} from './api';

export default function AdminPanel() {
  const [operators, setOperators] = useState<PendingOperator[]>([]);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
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

  async function approve(id: string) {
    setBusyId(id);
    try {
      await approveOperator(id);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not approve operator');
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

      {operators.length === 0 ? (
        <p className="empty-state">No operators are waiting for approval.</p>
      ) : (
        <ul className="approval-list">
          {operators.map((operator) => (
            <li key={operator.id}>
              <div>
                <strong>{operator.companyName}</strong>
                <span>{operator.email} · {operator.registrationNumber}</span>
              </div>
              <button
                type="button"
                className="primary-button small"
                disabled={busyId === operator.id}
                onClick={() => void approve(operator.id)}
              >
                {busyId === operator.id ? 'Approving…' : 'Approve'}
              </button>
            </li>
          ))}
        </ul>
      )}

      <div className="demo-block">
        <div className="panel-title">
          <div>
            <p className="eyebrow">Phase 4 demo</p>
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
