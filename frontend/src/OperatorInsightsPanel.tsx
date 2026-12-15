import { useCallback, useEffect, useState } from 'react';
import {
  decideOperatorLeave,
  fetchAnalyticsSummary,
  fetchFeedbackSummary,
  fetchOperatorFeedback,
  fetchOperatorGrievances,
  fetchOperatorLeaves,
  fetchOperatorLostItems,
  fetchOperatorTripAlerts,
  fetchRouteAnalytics,
  resolveTripAlert,
  updateLostItemStatus,
  updateOperatorGrievanceStatus,
  type AnalyticsSummary,
  type DriverGrievance,
  type DriverLeave,
  type Feedback,
  type FeedbackSummary,
  type LostItem,
  type RouteAnalytics,
  type TripAlert,
} from './api';
import {
  analyticsDateBounds,
  formatDate,
  formatDateTime,
  isIsoDateInBounds,
  localDateInput,
} from './dates';

type InsightsTab = 'analytics' | 'alerts' | 'feedback' | 'lost' | 'drivers';

const tabs: Array<{ id: InsightsTab; label: string }> = [
  { id: 'analytics', label: 'Analytics' },
  { id: 'alerts', label: 'Alerts' },
  { id: 'feedback', label: 'Feedback' },
  { id: 'lost', label: 'Lost items' },
  { id: 'drivers', label: 'Driver requests' },
];

function formatMoney(amount: number | null): string {
  if (amount === null || amount === undefined) {
    return '—';
  }
  return amount.toFixed(2);
}

export default function OperatorInsightsPanel() {
  const [tab, setTab] = useState<InsightsTab>('analytics');
  const [from, setFrom] = useState(localDateInput(-29));
  const [to, setTo] = useState(localDateInput());
  const [summary, setSummary] = useState<AnalyticsSummary | null>(null);
  const [routes, setRoutes] = useState<RouteAnalytics[]>([]);
  const [feedbackSummary, setFeedbackSummary] = useState<FeedbackSummary | null>(null);
  const [feedback, setFeedback] = useState<Feedback[]>([]);
  const [lostItems, setLostItems] = useState<LostItem[]>([]);
  const [alerts, setAlerts] = useState<TripAlert[]>([]);
  const [driverLeaves, setDriverLeaves] = useState<DriverLeave[]>([]);
  const [driverGrievances, setDriverGrievances] = useState<DriverGrievance[]>([]);
  const [leaveNotes, setLeaveNotes] = useState<Record<string, string>>({});
  const [grievanceNotes, setGrievanceNotes] = useState<Record<string, string>>({});
  const [alertStatus, setAlertStatus] = useState('OPEN');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const dateBounds = analyticsDateBounds();

  const load = useCallback(async () => {
    if (!isIsoDateInBounds(from, dateBounds.min, dateBounds.max)
      || !isIsoDateInBounds(to, dateBounds.min, dateBounds.max)) {
      setLoading(false);
      setError('Analytics dates must be between 01/01/2020 and 1 year ahead');
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const [
        summaryData,
        routeData,
        feedbackSummaryData,
        feedbackData,
        lostData,
        alertData,
        leavesData,
        grievancesData,
      ] = await Promise.all([
        fetchAnalyticsSummary(from, to),
        fetchRouteAnalytics(from, to),
        fetchFeedbackSummary(),
        fetchOperatorFeedback(),
        fetchOperatorLostItems(),
        fetchOperatorTripAlerts(alertStatus || undefined),
        fetchOperatorLeaves(),
        fetchOperatorGrievances(),
      ]);
      setSummary(summaryData);
      setRoutes(routeData);
      setFeedbackSummary(feedbackSummaryData);
      setFeedback(feedbackData);
      setLostItems(lostData);
      setAlerts(alertData);
      setDriverLeaves(leavesData);
      setDriverGrievances(grievancesData);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load operator insights');
    } finally {
      setLoading(false);
    }
  }, [from, to, alertStatus, dateBounds.min, dateBounds.max]);

  useEffect(() => {
    void load();
  }, [load]);

  async function handleResolve(alertId: string) {
    setBusy(true);
    setError(null);
    try {
      await resolveTripAlert(alertId);
      setNotice('Alert resolved.');
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not resolve alert');
    } finally {
      setBusy(false);
    }
  }

  async function handleLostStatus(itemId: string, status: string) {
    setBusy(true);
    setError(null);
    try {
      await updateLostItemStatus(itemId, status);
      setNotice(`Lost item marked ${status.toLowerCase()}.`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not update lost item');
    } finally {
      setBusy(false);
    }
  }

  async function handleLeaveDecision(leaveId: string, status: 'APPROVED' | 'REJECTED') {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await decideOperatorLeave(leaveId, {
        status,
        note: leaveNotes[leaveId]?.trim() || undefined,
      });
      setNotice(`Leave request ${status.toLowerCase()}.`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not update leave request');
    } finally {
      setBusy(false);
    }
  }

  async function handleGrievanceStatus(grievanceId: string, status: 'IN_REVIEW' | 'RESOLVED') {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await updateOperatorGrievanceStatus(grievanceId, {
        status,
        note: grievanceNotes[grievanceId]?.trim() || undefined,
      });
      setNotice(`Grievance marked ${status.toLowerCase().replace('_', ' ')}.`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not update grievance');
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel operator-insights">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Analytics & operations</p>
          <h2>Operator insights</h2>
          <p className="panel-subtitle">
            Revenue, occupancy, ratings, fleet alerts and lost-and-found reports for your routes.
          </p>
        </div>
        <button className="secondary-button" type="button" onClick={() => void load()} disabled={loading}>
          {loading ? 'Loading' : 'Reload'}
        </button>
      </div>

      <div className="fleet-tabs" role="tablist" aria-label="Operator insights">
        {tabs.map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={tab === item.id}
            className={tab === item.id ? 'active' : ''}
            onClick={() => setTab(item.id)}
          >
            {item.label}
            <span>
              {item.id === 'analytics' && routes.length}
              {item.id === 'alerts' && alerts.length}
              {item.id === 'feedback' && feedback.length}
              {item.id === 'lost' && lostItems.length}
              {item.id === 'drivers' && driverLeaves.length + driverGrievances.length}
            </span>
          </button>
        ))}
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}

      {tab === 'analytics' && (
        <>
          <div className="insights-range">
            <label>
              From
              <input
                type="date"
                min={dateBounds.min}
                max={dateBounds.max}
                value={from}
                onChange={(event) => setFrom(event.target.value)}
              />
            </label>
            <label>
              To
              <input
                type="date"
                min={dateBounds.min}
                max={dateBounds.max}
                value={to}
                onChange={(event) => setTo(event.target.value)}
              />
            </label>
          </div>

          {summary && (
            <div className="stat-grid insights-stats">
              <article className="stat-card"><span>Trips</span><strong>{summary.tripCount}</strong></article>
              <article className="stat-card"><span>Completed</span><strong>{summary.completedTrips}</strong></article>
              <article className="stat-card"><span>Cancelled</span><strong>{summary.cancelledTrips}</strong></article>
              <article className="stat-card"><span>Bookings</span><strong>{summary.confirmedBookings}</strong></article>
              <article className="stat-card"><span>Passengers</span><strong>{summary.passengers}</strong></article>
              <article className="stat-card"><span>Gross revenue</span><strong>{formatMoney(summary.grossRevenue)}</strong></article>
              <article className="stat-card"><span>Refunded</span><strong>{formatMoney(summary.refundedAmount)}</strong></article>
              <article className="stat-card"><span>Net revenue</span><strong>{formatMoney(summary.netRevenue)}</strong></article>
              <article className="stat-card"><span>Avg rating</span><strong>{summary.averageRating}</strong></article>
              <article className="stat-card"><span>Avg occupancy</span><strong>{summary.averageOccupancy}</strong></article>
              <article className="stat-card"><span>On-time rate</span><strong>{summary.onTimeRate}%</strong></article>
              <article className="stat-card"><span>Feedback</span><strong>{summary.feedbackCount}</strong></article>
            </div>
          )}

          <div className="fleet-list">
            {routes.length === 0 && <p className="empty-state">No route activity in this range.</p>}
            {routes.map((route) => (
              <article className="fleet-item" key={route.routeId}>
                <div>
                  <strong>{route.routeCode ?? 'Route'} · {route.routeName ?? 'Unnamed route'}</strong>
                  <span>{route.trips} trips · {route.confirmedBookings} bookings · {route.passengers} passengers</span>
                </div>
                <div className="fleet-meta">
                  <span>Revenue {formatMoney(route.revenue)}</span>
                  <span>Rating {route.averageRating}</span>
                  <span>Occupancy {route.averageOccupancy}</span>
                </div>
              </article>
            ))}
          </div>
        </>
      )}

      {tab === 'alerts' && (
        <>
          <div className="insights-range">
            <label>
              Status
              <select value={alertStatus} onChange={(event) => setAlertStatus(event.target.value)}>
                <option value="OPEN">Open</option>
                <option value="RESOLVED">Resolved</option>
                <option value="">All</option>
              </select>
            </label>
          </div>

          <div className="fleet-list">
            {alerts.length === 0 && <p className="empty-state">No fleet alerts for this filter.</p>}
            {alerts.map((alert) => (
              <article className="fleet-item" key={alert.id}>
                <div>
                  <strong>
                    {alert.type} · {alert.severity}
                    <span className={`chip alert-${alert.severity.toLowerCase()}`}>{alert.status}</span>
                  </strong>
                  <span>{alert.detail ?? 'No detail'}</span>
                  <span>
                    Trip {alert.tripId.slice(0, 8)} · detected {formatDateTime(alert.detectedAt)} · last seen{' '}
                    {formatDateTime(alert.lastSeenAt)}
                  </span>
                </div>
                <div className="fleet-meta">
                  {alert.status === 'OPEN' && (
                    <button
                      type="button"
                      className="secondary-button small"
                      disabled={busy}
                      onClick={() => void handleResolve(alert.id)}
                    >
                      Resolve
                    </button>
                  )}
                </div>
              </article>
            ))}
          </div>
        </>
      )}

      {tab === 'feedback' && (
        <>
          {feedbackSummary && (
            <div className="feedback-summary">
              <div className="stat-card">
                <span>Average rating</span>
                <strong>{feedbackSummary.averageRating}</strong>
              </div>
              <div className="rating-bars">
                {[5, 4, 3, 2, 1].map((rating) => {
                  const count = feedbackSummary.distribution[String(rating)] ?? 0;
                  const ratio = feedbackSummary.count === 0 ? 0 : (count / feedbackSummary.count) * 100;
                  return (
                    <div className="rating-bar" key={rating}>
                      <span>{rating}★</span>
                      <div className="rating-bar-track">
                        <div className="rating-bar-fill" style={{ width: `${ratio}%` }} />
                      </div>
                      <span>{count}</span>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          <div className="fleet-list">
            {feedback.length === 0 && <p className="empty-state">No feedback for your trips yet.</p>}
            {feedback.map((item) => (
              <article className="fleet-item" key={item.id}>
                <div>
                  <strong>{'★'.repeat(item.rating)}{'☆'.repeat(5 - item.rating)}</strong>
                  <span>{item.comment ?? 'No comment'}</span>
                  <span>{item.tripId ? `Trip ${item.tripId.slice(0, 8)}` : 'General feedback'}</span>
                </div>
                <div className="fleet-meta">
                  <span className="chip chip-on">{item.status}</span>
                  <span>{formatDateTime(item.createdAt)}</span>
                </div>
              </article>
            ))}
          </div>
        </>
      )}

      {tab === 'lost' && (
        <div className="fleet-list">
          {lostItems.length === 0 && <p className="empty-state">No lost items reported for your trips.</p>}
          {lostItems.map((item) => {
            const resolved = item.status === 'CLOSED' || item.status === 'CLAIMED';
            return (
              <article className="fleet-item" key={item.id}>
                <div>
                  <strong>{item.itemName}</strong>
                  <span>{item.description ?? 'No description'}</span>
                  <span>
                    {item.tripId ? `Trip ${item.tripId.slice(0, 8)}` : 'Not trip specific'}
                    {item.contactPhone ? ` · ${item.contactPhone}` : ''}
                  </span>
                </div>
                <div className="fleet-meta">
                  <span className={resolved ? 'chip chip-on' : 'chip'}>{item.status}</span>
                  <span>{formatDateTime(item.reportedAt)}</span>
                  {!resolved && (
                    <>
                      <button
                        type="button"
                        className="secondary-button small"
                        disabled={busy}
                        onClick={() => void handleLostStatus(item.id, 'FOUND')}
                      >
                        Found
                      </button>
                      <button
                        type="button"
                        className="secondary-button small"
                        disabled={busy}
                        onClick={() => void handleLostStatus(item.id, 'CLAIMED')}
                      >
                        Claimed
                      </button>
                      <button
                        type="button"
                        className="secondary-button small"
                        disabled={busy}
                        onClick={() => void handleLostStatus(item.id, 'CLOSED')}
                      >
                        Close
                      </button>
                    </>
                  )}
                </div>
              </article>
            );
          })}
        </div>
      )}

      {tab === 'drivers' && (
        <div className="fleet-list">
          <h3>Driver leave requests</h3>
          {driverLeaves.length === 0 && <p className="empty-state">No leave requests from your drivers.</p>}
          {driverLeaves.map((leave) => (
            <article className="fleet-item" key={leave.id}>
              <div>
                <strong>
                  {leave.driverName ?? 'Driver'} · {formatDate(leave.startDate)} – {formatDate(leave.endDate)}
                </strong>
                <span>{leave.reason}</span>
                <span>
                  {leave.driverEmail ?? 'No email'}
                  {leave.licenseNumber ? ` · License ${leave.licenseNumber}` : ''}
                  {leave.operatorNote ? ` · Note: ${leave.operatorNote}` : ''}
                </span>
              </div>
              <div className="fleet-meta">
                <span className={leave.status === 'APPROVED' ? 'chip chip-on' : 'chip'}>
                  {leave.status}
                </span>
                <span>{formatDateTime(leave.createdAt)}</span>
                {leave.status === 'PENDING' && (
                  <>
                    <input
                      type="text"
                      placeholder="Optional note"
                      aria-label={`Decision note for ${leave.driverName ?? 'driver'}`}
                      value={leaveNotes[leave.id] ?? ''}
                      onChange={(event) => setLeaveNotes((current) => ({
                        ...current,
                        [leave.id]: event.target.value,
                      }))}
                    />
                    <button
                      type="button"
                      className="secondary-button small"
                      disabled={busy}
                      onClick={() => void handleLeaveDecision(leave.id, 'APPROVED')}
                    >
                      Approve
                    </button>
                    <button
                      type="button"
                      className="secondary-button small"
                      disabled={busy}
                      onClick={() => void handleLeaveDecision(leave.id, 'REJECTED')}
                    >
                      Reject
                    </button>
                  </>
                )}
              </div>
            </article>
          ))}

          <h3>Trip grievances</h3>
          {driverGrievances.length === 0 && <p className="empty-state">No trip grievances reported by your drivers.</p>}
          {driverGrievances.map((item) => {
            const resolved = item.status === 'RESOLVED';
            return (
              <article className="fleet-item" key={item.id}>
                <div>
                  <strong>
                    {item.subject} · {item.driverName ?? 'Driver'}
                  </strong>
                  <span>{item.description}</span>
                  <span>
                    {item.routeCode ?? 'Route'} {item.routeName ?? ''}
                    {item.serviceDate ? ` · ${formatDate(item.serviceDate)}` : ''}
                    {` · ${item.category}`}
                    {item.resolutionNote ? ` · Resolution: ${item.resolutionNote}` : ''}
                  </span>
                </div>
                <div className="fleet-meta">
                  <span className={resolved ? 'chip chip-on' : 'chip'}>{item.status}</span>
                  <span>{formatDateTime(item.createdAt)}</span>
                  {!resolved && (
                    <>
                      <input
                        type="text"
                        placeholder="Resolution note"
                        aria-label={`Resolution note for ${item.subject}`}
                        value={grievanceNotes[item.id] ?? ''}
                        onChange={(event) => setGrievanceNotes((current) => ({
                          ...current,
                          [item.id]: event.target.value,
                        }))}
                      />
                      {item.status === 'OPEN' && (
                        <button
                          type="button"
                          className="secondary-button small"
                          disabled={busy}
                          onClick={() => void handleGrievanceStatus(item.id, 'IN_REVIEW')}
                        >
                          Mark in review
                        </button>
                      )}
                      <button
                        type="button"
                        className="secondary-button small"
                        disabled={busy}
                        onClick={() => void handleGrievanceStatus(item.id, 'RESOLVED')}
                      >
                        Resolve
                      </button>
                    </>
                  )}
                </div>
              </article>
            );
          })}
        </div>
      )}
    </section>
  );
}
