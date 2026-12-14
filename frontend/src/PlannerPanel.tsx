import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  fetchTripAlerts,
  fetchTripOccupancy,
  planJourney,
  searchStops,
  type JourneyLeg,
  type JourneyPlan,
  type StopSummary,
  type TripAlert,
  type TripOccupancy,
} from './api';

function localDateInput(): string {
  const now = new Date();
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 10);
}

function formatTime(value: string | null): string {
  if (!value) {
    return '—';
  }
  return new Date(value).toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
}

function formatDateTime(value: string | null): string {
  if (!value) {
    return '—';
  }
  return new Date(value).toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

function formatDuration(seconds: number): string {
  const minutes = Math.round(seconds / 60);
  if (minutes < 60) {
    return `${minutes} min`;
  }
  return `${Math.floor(minutes / 60)}h ${minutes % 60}m`;
}

function formatMoney(amount: number | null, currency: string | null): string {
  if (amount === null) {
    return 'Fare TBA';
  }
  return `${amount.toFixed(2)} ${currency ?? ''}`.trim();
}

function legLabel(leg: JourneyLeg): string {
  return `${leg.routeCode ?? 'Route'} · ${leg.routeName ?? 'Unnamed route'}`;
}

export default function PlannerPanel() {
  const [stops, setStops] = useState<StopSummary[]>([]);
  const [originId, setOriginId] = useState('');
  const [destinationId, setDestinationId] = useState('');
  const [date, setDate] = useState(localDateInput());
  const [maxTransfers, setMaxTransfers] = useState(1);
  const [plans, setPlans] = useState<JourneyPlan[]>([]);
  const [loadingStops, setLoadingStops] = useState(true);
  const [searching, setSearching] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [expanded, setExpanded] = useState<number | null>(null);
  const [occupancy, setOccupancy] = useState<Record<string, TripOccupancy>>({});
  const [alerts, setAlerts] = useState<Record<string, TripAlert[]>>({});
  const [detailLoading, setDetailLoading] = useState(false);

  const loadStops = useCallback(async () => {
    setLoadingStops(true);
    setError(null);
    try {
      setStops(await searchStops(''));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load stops');
    } finally {
      setLoadingStops(false);
    }
  }, []);

  useEffect(() => {
    void loadStops();
  }, [loadStops]);

  async function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!originId || !destinationId) {
      setError('Choose an origin and a destination stop');
      return;
    }
    if (originId === destinationId) {
      setError('Origin and destination must differ');
      return;
    }

    setSearching(true);
    setError(null);
    setNotice(null);
    setExpanded(null);
    setOccupancy({});
    setAlerts({});
    try {
      const journeys = await planJourney(originId, destinationId, date, maxTransfers);
      setPlans(journeys);
      if (journeys.length === 0) {
        setNotice('No journeys found. Try allowing a transfer or a different date.');
      }
    } catch (caught) {
      setPlans([]);
      setError(caught instanceof Error ? caught.message : 'Journey planning failed');
    } finally {
      setSearching(false);
    }
  }

  async function expandPlan(index: number, plan: JourneyPlan) {
    if (expanded === index) {
      setExpanded(null);
      return;
    }
    setExpanded(index);
    const missing = plan.legs.filter((leg) => !occupancy[leg.tripId] || !alerts[leg.tripId]);
    if (missing.length === 0) {
      return;
    }
    setDetailLoading(true);
    try {
      const entries = await Promise.all(missing.map(async (leg) => {
        const [load, tripAlerts] = await Promise.all([
          fetchTripOccupancy(leg.tripId).catch(() => null),
          fetchTripAlerts(leg.tripId).catch(() => [] as TripAlert[]),
        ]);
        return { tripId: leg.tripId, load, tripAlerts };
      }));
      setOccupancy((current) => {
        const next = { ...current };
        entries.forEach((entry) => {
          if (entry.load) {
            next[entry.tripId] = entry.load;
          }
        });
        return next;
      });
      setAlerts((current) => {
        const next = { ...current };
        entries.forEach((entry) => {
          next[entry.tripId] = entry.tripAlerts;
        });
        return next;
      });
    } finally {
      setDetailLoading(false);
    }
  }

  return (
    <section className="panel planner-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Journey planning</p>
          <h2>Multi-bus journey planner</h2>
          <p className="panel-subtitle">
            Find direct routes or seamless bus transfers ranked by total travel and arrival time.
          </p>
        </div>
        <button
          type="button"
          className="secondary-button small"
          onClick={() => void loadStops()}
          disabled={loadingStops}
        >
          {loadingStops ? 'Loading stops' : 'Reload stops'}
        </button>
      </div>

      <form className="search-form search-form-swap search-form-planner" onSubmit={(event) => void handleSearch(event)}>
        <label>
          From
          <select value={originId} onChange={(event) => setOriginId(event.target.value)} required>
            <option value="" disabled>Select origin</option>
            {stops.map((stop) => (
              <option key={stop.id} value={stop.id}>{stop.code} · {stop.name}</option>
            ))}
          </select>
        </label>
        <button
          type="button"
          className="swap-button"
          aria-label="Swap origin and destination"
          title="Swap origin and destination"
          onClick={() => {
            setOriginId(destinationId);
            setDestinationId(originId);
          }}
        >
          ⇄
        </button>
        <label>
          To
          <select value={destinationId} onChange={(event) => setDestinationId(event.target.value)} required>
            <option value="" disabled>Select destination</option>
            {stops.map((stop) => (
              <option key={stop.id} value={stop.id}>{stop.code} · {stop.name}</option>
            ))}
          </select>
        </label>
        <label>
          Travel date
          <input type="date" value={date} onChange={(event) => setDate(event.target.value)} required />
        </label>
        <label>
          Max transfers
          <select value={maxTransfers} onChange={(event) => setMaxTransfers(Number(event.target.value))}>
            <option value={0}>Direct only</option>
            <option value={1}>1 transfer</option>
          </select>
        </label>
        <button type="submit" className="primary-button" disabled={searching || loadingStops}>
          {searching ? 'Planning' : 'Plan journey'}
        </button>
      </form>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}

      {plans.length > 0 && (
        <div className="planner-results">
          {plans.map((plan, index) => (
            <article
              key={`${plan.departureAt}-${index}`}
              className={`planner-card ${expanded === index ? 'active' : ''}`}
            >
              <div className="planner-card-head">
                <div>
                  <strong>
                    {formatTime(plan.departureAt)} → {formatTime(plan.arrivalAt)}
                    <span className="chip chip-on">
                      {plan.transfers === 0 ? 'Direct' : `${plan.transfers} transfer`}
                    </span>
                  </strong>
                  <span>
                    {formatDuration(plan.durationSeconds)} · {plan.legs.length} leg
                    {plan.legs.length === 1 ? '' : 's'} · {plan.legs[0]?.originStopCode ?? '—'} →{' '}
                    {plan.legs[plan.legs.length - 1]?.destinationStopCode ?? '—'}
                  </span>
                </div>
                <div className="planner-card-actions">
                  <span>{formatMoney(plan.totalFare, plan.currency)}</span>
                  <button
                    type="button"
                    className="secondary-button small"
                    onClick={() => void expandPlan(index, plan)}
                  >
                    {expanded === index ? 'Hide load' : 'Load & alerts'}
                  </button>
                </div>
              </div>

              <ol className="planner-leg-list">
                {plan.legs.map((leg, legIndex) => (
                  <li key={`${leg.tripId}-${legIndex}`} className="planner-leg">
                    <div>
                      <strong>{legLabel(leg)}</strong>
                      <span>
                        {leg.originStopCode} {formatTime(leg.departureAt)} → {leg.destinationStopCode}{' '}
                        {formatTime(leg.arrivalAt)}
                      </span>
                      <span>
                        {leg.operatorName ?? 'Operator'} · {leg.busRegistration ?? 'Bus'} ·{' '}
                        {leg.availableSeats} seats · {formatMoney(leg.fareAmount, leg.currency)}
                      </span>
                    </div>
                    {expanded === index && (
                      <div className="planner-leg-detail">
                        {occupancy[leg.tripId] ? (
                          <span className={`chip occupancy-${occupancy[leg.tripId].level.toLowerCase()}`}>
                            Load {occupancy[leg.tripId].occupancyPercent}% · {occupancy[leg.tripId].level}
                            {' · '}{occupancy[leg.tripId].basis.toLowerCase()}
                          </span>
                        ) : (
                          <span className="chip">{detailLoading ? 'Loading load…' : 'No load data'}</span>
                        )}
                        {(alerts[leg.tripId] ?? []).map((alert) => (
                          <span key={alert.id} className={`chip alert-${alert.severity.toLowerCase()}`}>
                            {alert.type} · {alert.severity}
                          </span>
                        ))}
                        {(alerts[leg.tripId] ?? []).length === 0 && !detailLoading && (
                          <span className="chip chip-on">No active alerts</span>
                        )}
                      </div>
                    )}
                  </li>
                ))}
              </ol>

              {expanded === index && plan.legs.length > 1 && (
                <p className="panel-footnote">
                  Transfer at {plan.legs[0]?.destinationStopCode ?? 'the connection stop'} · departing{' '}
                  {formatDateTime(plan.legs[1]?.departureAt ?? null)}
                </p>
              )}
            </article>
          ))}
        </div>
      )}
    </section>
  );
}
