import { useCallback, useEffect, useMemo, useState } from 'react';
import { fetchLiveTrips, getAccessToken, type LiveTrip } from './api';
import RouteMap, { type MapVehicle } from './RouteMap';

function formatAge(value: string | null): string {
  if (!value) {
    return 'never';
  }
  const seconds = Math.max(0, Math.floor((Date.now() - new Date(value).getTime()) / 1000));
  if (seconds < 60) {
    return `${seconds}s ago`;
  }
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) {
    return `${minutes}m ago`;
  }
  return `${Math.floor(minutes / 60)}h ago`;
}

function upsertTrip(current: LiveTrip[], update: LiveTrip): LiveTrip[] {
  if (update.status !== 'IN_PROGRESS') {
    return current.filter((trip) => trip.tripId !== update.tripId);
  }
  const next = current.filter((trip) => trip.tripId !== update.tripId);
  next.push(update);
  return next.sort((left, right) => (left.busRegistration ?? '').localeCompare(right.busRegistration ?? ''));
}

export default function TrackingPanel() {
  const [trips, setTrips] = useState<LiveTrip[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [connected, setConnected] = useState(false);
  const [lastUpdate, setLastUpdate] = useState<string | null>(null);

  const refresh = useCallback(async () => {
    try {
      const live = await fetchLiveTrips();
      setTrips(live);
      setError(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load live tracking');
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  useEffect(() => {
    let cancelled = false;
    let socket: WebSocket | null = null;
    let reconnectTimer: number | undefined;

    function connect() {
      const token = getAccessToken();
      if (!token || cancelled) {
        return;
      }
      const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
      const url = `${protocol}//${window.location.host}/ws/tracking?token=${encodeURIComponent(token)}`;
      socket = new WebSocket(url);
      socket.onopen = () => {
        if (!cancelled) {
          setConnected(true);
        }
      };
      socket.onmessage = (event) => {
        try {
          const message = JSON.parse(event.data as string) as { type: string; data: LiveTrip };
          if (message.type === 'tracking.update') {
            setTrips((current) => upsertTrip(current, message.data));
            setLastUpdate(new Date().toLocaleTimeString());
          }
        } catch {
          setError('Received an invalid tracking message');
        }
      };
      socket.onclose = () => {
        if (!cancelled) {
          setConnected(false);
          reconnectTimer = window.setTimeout(connect, 5000);
        }
      };
      socket.onerror = () => {
        socket?.close();
      };
    }

    connect();
    const poll = window.setInterval(() => {
      void refresh();
    }, 10000);

    return () => {
      cancelled = true;
      window.clearInterval(poll);
      window.clearTimeout(reconnectTimer);
      socket?.close();
    };
  }, [refresh]);

  const mapVehicles = useMemo<MapVehicle[]>(
    () =>
      trips.map((trip) => ({
        id: trip.tripId,
        label: trip.routeCode
          ? `${trip.busRegistration ?? 'Bus'} · ${trip.routeCode}`
          : (trip.busRegistration ?? 'Bus'),
        latitude: trip.latitude,
        longitude: trip.longitude,
        stale: trip.gpsStatus !== 'LIVE',
      })),
    [trips],
  );

  const liveCount = trips.filter((trip) => trip.gpsStatus === 'LIVE').length;
  const staleCount = trips.filter((trip) => trip.gpsStatus === 'STALE').length;

  return (
    <section className="panel tracking-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Live map</p>
          <h2>Buses on the road</h2>
          <p className="panel-subtitle">
            {trips.length} active {trips.length === 1 ? 'trip' : 'trips'} · {liveCount} live · {staleCount} delayed signal
            {lastUpdate ? ` · updated ${lastUpdate}` : ''}
          </p>
        </div>
        <div className="fleet-meta">
          <span className={`chip ${connected ? 'chip-on' : ''}`}>
            {connected ? 'Live stream' : 'Auto-refresh'}
          </span>
          <button type="button" className="secondary-button small" onClick={() => void refresh()}>
            Refresh
          </button>
        </div>
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}

      <div className="tracking-map-shell">
        <RouteMap vehicles={mapVehicles} ariaLabel="Live fleet map" />
        {mapVehicles.length === 0 && (
          <div className="tracking-map-empty">No buses are sharing live locations right now.</div>
        )}
      </div>

      <div className="tracking-list">
        {trips.length === 0 && <p className="empty-state">No trips are currently in progress.</p>}
        {trips.map((trip) => (
          <article className="tracking-item" key={trip.tripId}>
            <div>
              <strong>{trip.busRegistration ?? 'Bus'}</strong>
              <span>{trip.routeCode ?? 'Route'} · {trip.routeName ?? 'Unnamed route'}</span>
              <span>{trip.driverName ?? 'Assigned driver'}</span>
            </div>
            <div className="tracking-stats">
              <span className={`chip ${trip.gpsStatus === 'LIVE' ? 'chip-on' : ''}`}>
                {trip.gpsStatus === 'LIVE' ? 'Live' : 'Signal delayed'}
              </span>
              <span>{trip.speedKmh === null ? 'Stopped' : `${Number(trip.speedKmh).toFixed(0)} km/h`}</span>
              <span>Updated {formatAge(trip.lastLocationAt)}</span>
            </div>
          </article>
        ))}
      </div>
    </section>
  );
}
