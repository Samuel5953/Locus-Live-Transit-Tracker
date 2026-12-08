import { useCallback, useEffect, useState } from 'react';
import {
  completeDriverTrip,
  fetchDriverProfile,
  fetchDriverTrips,
  reportTripOccupancy,
  sendDriverLocation,
  startDriverTrip,
  syncOfflineTickets,
  verifyTicket,
  type DriverProfile,
  type DriverTrip,
  type OfflineSyncResult,
  type OfflineValidation,
  type VerifyTicketResult,
} from './api';

const OFFLINE_QUEUE_KEY = 'smartbus.offlineTickets';

function formatTime(value: string | null): string {
  if (!value) {
    return '—';
  }
  return new Date(value).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
}

function loadOfflineQueue(): OfflineValidation[] {
  const raw = localStorage.getItem(OFFLINE_QUEUE_KEY);
  if (!raw) {
    return [];
  }
  try {
    const parsed = JSON.parse(raw) as OfflineValidation[];
    return Array.isArray(parsed) ? parsed.filter((item) => item.qrCode && item.tripId) : [];
  } catch {
    localStorage.removeItem(OFFLINE_QUEUE_KEY);
    return [];
  }
}

export default function DriverPanel() {
  const [profile, setProfile] = useState<DriverProfile | null>(null);
  const [trips, setTrips] = useState<DriverTrip[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [trackingTripId, setTrackingTripId] = useState<string | null>(null);
  const [lastFix, setLastFix] = useState<string | null>(null);
  const [trackingError, setTrackingError] = useState<string | null>(null);
  const [verifyTripId, setVerifyTripId] = useState('');
  const [qrCode, setQrCode] = useState('');
  const [deviceId, setDeviceId] = useState('driver-browser');
  const [verifying, setVerifying] = useState(false);
  const [verifyResult, setVerifyResult] = useState<VerifyTicketResult | null>(null);
  const [offlineQueue, setOfflineQueue] = useState<OfflineValidation[]>(loadOfflineQueue);
  const [syncing, setSyncing] = useState(false);
  const [syncResult, setSyncResult] = useState<OfflineSyncResult | null>(null);
  const [occupancyInputs, setOccupancyInputs] = useState<Record<string, string>>({});
  const [occupancyBusyId, setOccupancyBusyId] = useState<string | null>(null);
  const [occupancyNotice, setOccupancyNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [driverProfile, driverTrips] = await Promise.all([
        fetchDriverProfile(),
        fetchDriverTrips(),
      ]);
      setProfile(driverProfile);
      setTrips(driverTrips);
      setError(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load driver data');
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (!verifyTripId && trips.length > 0) {
      setVerifyTripId(trips[0].id);
    }
  }, [trips, verifyTripId]);

  useEffect(() => {
    localStorage.setItem(OFFLINE_QUEUE_KEY, JSON.stringify(offlineQueue));
  }, [offlineQueue]);

  useEffect(() => {
    if (!trackingTripId) {
      return;
    }
    if (!('geolocation' in navigator)) {
      setTrackingError('Browser geolocation is not available');
      return;
    }

    let lastSent = 0;
    let inFlight = false;
    const watchId = navigator.geolocation.watchPosition(
      (position) => {
        const now = Date.now();
        if (inFlight || now - lastSent < 4000) {
          return;
        }
        lastSent = now;
        inFlight = true;
        void sendDriverLocation(trackingTripId, {
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          speedKmh: position.coords.speed === null ? null : position.coords.speed * 3.6,
          headingDeg: position.coords.heading === null ? null : position.coords.heading,
          accuracyM: position.coords.accuracy,
          recordedAt: new Date(position.timestamp).toISOString(),
        })
          .then(() => {
            setLastFix(new Date(position.timestamp).toLocaleTimeString());
            setTrackingError(null);
          })
          .catch((caught: unknown) => {
            setTrackingError(caught instanceof Error ? caught.message : 'Could not send GPS update');
          })
          .finally(() => {
            inFlight = false;
          });
      },
      (geoError) => {
        setTrackingError(geoError.message);
      },
      { enableHighAccuracy: true, maximumAge: 2000, timeout: 10000 },
    );

    return () => navigator.geolocation.clearWatch(watchId);
  }, [trackingTripId]);

  async function changeTrip(trip: DriverTrip, action: 'start' | 'complete') {
    setBusyId(trip.id);
    setError(null);
    setNotice(null);
    try {
      if (action === 'start') {
        await startDriverTrip(trip.id);
        setNotice(`Trip ${trip.routeCode ?? trip.id.slice(0, 8)} started`);
      } else {
        await completeDriverTrip(trip.id);
        if (trackingTripId === trip.id) {
          setTrackingTripId(null);
        }
        setNotice(`Trip ${trip.routeCode ?? trip.id.slice(0, 8)} completed`);
      }
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not update trip');
    } finally {
      setBusyId(null);
    }
  }

  async function beginTracking(trip: DriverTrip) {
    setError(null);
    setNotice(null);
    if (trip.status !== 'IN_PROGRESS') {
      setBusyId(trip.id);
      try {
        await startDriverTrip(trip.id);
        await load();
      } catch (caught) {
        setError(caught instanceof Error ? caught.message : 'Could not start trip');
        setBusyId(null);
        return;
      }
      setBusyId(null);
    }
    setLastFix(null);
    setTrackingError(null);
    setTrackingTripId(trip.id);
    setNotice('Browser GPS is active. Keep this tab open while the trip runs.');
  }

  async function handleReportOccupancy(trip: DriverTrip) {
    const raw = occupancyInputs[trip.id] ?? '';
    const count = Number(raw);
    if (raw.trim() === '' || !Number.isInteger(count) || count < 0) {
      setError('Enter a passenger count of zero or more before reporting occupancy');
      return;
    }
    setOccupancyBusyId(trip.id);
    setError(null);
    setOccupancyNotice(null);
    try {
      const occupancy = await reportTripOccupancy(trip.id, count);
      setOccupancyNotice(
        `Occupancy for ${trip.routeCode ?? trip.id.slice(0, 8)}: ${occupancy.predictedPassengers}/${occupancy.capacity} (${occupancy.level})`,
      );
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not report occupancy');
    } finally {
      setOccupancyBusyId(null);
    }
  }

  async function handleVerify() {
    if (!verifyTripId) {
      setError('Choose a trip before verifying a ticket');
      return;
    }
    if (!qrCode.trim()) {
      setError('Paste the ticket QR payload first');
      return;
    }
    setVerifying(true);
    setError(null);
    setNotice(null);
    setVerifyResult(null);
    try {
      const result = await verifyTicket({
        qrCode: qrCode.trim(),
        tripId: verifyTripId,
        deviceId: deviceId.trim() || 'driver-browser',
      });
      setVerifyResult(result);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not verify ticket');
    } finally {
      setVerifying(false);
    }
  }

  function queueOffline() {
    if (!verifyTripId || !qrCode.trim()) {
      setError('Choose a trip and paste a ticket QR payload before queueing');
      return;
    }
    setOfflineQueue((current) => [
      ...current,
      {
        qrCode: qrCode.trim(),
        tripId: verifyTripId,
        verifiedAt: new Date().toISOString(),
        deviceId: deviceId.trim() || 'driver-browser',
      },
    ]);
    setQrCode('');
    setNotice('Ticket saved to the offline queue. Sync when the connection returns.');
  }

  async function handleSyncOffline() {
    if (offlineQueue.length === 0) {
      return;
    }
    setSyncing(true);
    setError(null);
    setNotice(null);
    try {
      const result = await syncOfflineTickets(offlineQueue);
      setSyncResult(result);
      setOfflineQueue([]);
      setNotice(`Synced ${result.accepted + result.rejected} offline ticket(s).`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not sync offline tickets');
    } finally {
      setSyncing(false);
    }
  }

  return (
    <article className="panel driver-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Phase 4 · driver dashboard</p>
          <h2>{profile ? profile.fullName : 'Driver dashboard'}</h2>
          {profile && (
            <p className="panel-subtitle">
              {profile.operatorName} · License {profile.licenseNumber}
            </p>
          )}
        </div>
        <button type="button" className="secondary-button" onClick={() => void load()}>
          Refresh
        </button>
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}
      {occupancyNotice && <div className="notice notice-success inline">{occupancyNotice}</div>}
      {trackingError && <div className="notice notice-error inline">{trackingError}</div>}

      {trackingTripId && (
        <div className="tracking-live-banner">
          <div>
            <strong>Browser GPS active</strong>
            <span>
              Sending position every few seconds
              {lastFix ? ` · last fix ${lastFix}` : ''}
            </span>
          </div>
          <button type="button" className="secondary-button small" onClick={() => setTrackingTripId(null)}>
            Stop GPS
          </button>
        </div>
      )}

      <div className="driver-trip-list">
        {trips.length === 0 && <p className="empty-state">No trips are assigned to this driver.</p>}
        {trips.map((trip) => (
          <article className="driver-trip" key={trip.id}>
            <div className="driver-trip-head">
              <div>
                <strong>{trip.routeCode ?? 'Route'} · {trip.routeName ?? 'Unnamed route'}</strong>
                <span>
                  {trip.serviceDate} · {formatTime(trip.plannedDeparture)}–{formatTime(trip.plannedArrival)}
                  {' · '}{trip.busRegistration ?? 'Bus'}
                </span>
              </div>
              <div className="fleet-meta">
                <span className={`chip ${trip.status === 'IN_PROGRESS' ? 'chip-on' : ''}`}>{trip.status}</span>
                <span className={`chip ${trip.gpsStatus === 'LIVE' ? 'chip-on' : ''}`}>{trip.gpsStatus}</span>
              </div>
            </div>

            <div className="driver-trip-body">
              <span>
                {trip.currentLatitude !== null && trip.currentLongitude !== null
                  ? `${trip.currentLatitude.toFixed(5)}, ${trip.currentLongitude.toFixed(5)}`
                  : 'No GPS fix yet'}
              </span>
              <span>{trip.seatCount} seats · last seen {formatTime(trip.lastLocationAt)}</span>
            </div>

            <div className="driver-actions">
              {trip.status === 'SCHEDULED' && (
                <button
                  type="button"
                  className="primary-button small"
                  disabled={busyId === trip.id}
                  onClick={() => void changeTrip(trip, 'start')}
                >
                  Start trip
                </button>
              )}
              {trip.status === 'IN_PROGRESS' && (
                <>
                  <button
                    type="button"
                    className="primary-button small"
                    disabled={trackingTripId === trip.id}
                    onClick={() => void beginTracking(trip)}
                  >
                    {trackingTripId === trip.id ? 'GPS active' : 'Share browser GPS'}
                  </button>
                  <button
                    type="button"
                    className="secondary-button small"
                    disabled={busyId === trip.id}
                    onClick={() => void changeTrip(trip, 'complete')}
                  >
                    Complete trip
                  </button>
                  <span className="occupancy-report">
                    <input
                      type="number"
                      min={0}
                      max={200}
                      placeholder="Passengers"
                      value={occupancyInputs[trip.id] ?? ''}
                      onChange={(event) => setOccupancyInputs((current) => ({
                        ...current,
                        [trip.id]: event.target.value,
                      }))}
                    />
                    <button
                      type="button"
                      className="secondary-button small"
                      disabled={occupancyBusyId === trip.id}
                      onClick={() => void handleReportOccupancy(trip)}
                    >
                      {occupancyBusyId === trip.id ? 'Saving' : 'Report occupancy'}
                    </button>
                  </span>
                </>
              )}
            </div>
          </article>
        ))}
      </div>

      <section className="ticket-verify">
        <div>
          <h3>Verify tickets</h3>
          <p className="panel-footnote">
            Paste the QR payload from a passenger ticket. The backend checks the Ed25519
            signature, trip assignment, status and expiry before marking the ticket used.
          </p>
        </div>

        <div className="ticket-verify-form">
          <label>
            Trip
            <select value={verifyTripId} onChange={(event) => setVerifyTripId(event.target.value)}>
              <option value="" disabled>Select trip</option>
              {trips.map((trip) => (
                <option key={trip.id} value={trip.id}>
                  {trip.routeCode ?? 'Route'} · {trip.serviceDate} · {trip.status}
                </option>
              ))}
            </select>
          </label>
          <label>
            Device
            <input value={deviceId} onChange={(event) => setDeviceId(event.target.value)} />
          </label>
          <div className="ticket-verify-actions">
            <button
              type="button"
              className="primary-button"
              disabled={verifying}
              onClick={() => void handleVerify()}
            >
              {verifying ? 'Verifying' : 'Verify online'}
            </button>
            <button type="button" className="secondary-button" onClick={queueOffline}>
              Queue offline
            </button>
          </div>
          <label className="ticket-verify-wide">
            Ticket QR payload
            <textarea
              value={qrCode}
              onChange={(event) => setQrCode(event.target.value)}
              placeholder="base64url-payload.signature"
            />
          </label>
        </div>

        {verifyResult && (
          <div className={`verify-result ${verifyResult.result === 'ACCEPTED' ? 'accepted' : 'rejected'}`}>
            <strong>{verifyResult.result} · {verifyResult.message}</strong>
            <span>
              {verifyResult.passengerName ?? 'Unknown passenger'}
              {verifyResult.seatNumber ? ` · Seat ${verifyResult.seatNumber}` : ''}
              {' · '}{new Date(verifyResult.verifiedAt).toLocaleTimeString()}
            </span>
          </div>
        )}

        <div className="offline-queue">
          <div className="ticket-verify-actions">
            <button
              type="button"
              className="primary-button"
              disabled={syncing || offlineQueue.length === 0}
              onClick={() => void handleSyncOffline()}
            >
              {syncing ? 'Syncing' : `Sync offline (${offlineQueue.length})`}
            </button>
            {offlineQueue.length > 0 && (
              <button
                type="button"
                className="secondary-button"
                onClick={() => setOfflineQueue([])}
              >
                Clear queue
              </button>
            )}
          </div>

          {offlineQueue.length === 0 && (
            <span className="empty-state">No offline tickets queued.</span>
          )}
          {offlineQueue.map((item, index) => (
            <div className="offline-queue-item" key={`${item.tripId}-${index}`}>
              <span>
                <code>{item.qrCode.slice(0, 18)}…</code> · trip {item.tripId.slice(0, 8)}
              </span>
              <button
                type="button"
                className="secondary-button small"
                onClick={() => setOfflineQueue((current) => current.filter((_, i) => i !== index))}
              >
                Remove
              </button>
            </div>
          ))}

          {syncResult && (
            <div className={`verify-result ${syncResult.rejected === 0 ? 'accepted' : 'rejected'}`}>
              <strong>
                Offline sync: {syncResult.accepted} accepted · {syncResult.rejected} rejected
              </strong>
              {syncResult.results.map((result, index) => (
                <span key={`${result.ticketId ?? 'unknown'}-${index}`}>
                  {result.result} · {result.message}
                </span>
              ))}
            </div>
          )}
        </div>
      </section>

      <p className="panel-footnote">
        Browser geolocation requires localhost or HTTPS and the driver's permission.
      </p>
    </article>
  );
}
