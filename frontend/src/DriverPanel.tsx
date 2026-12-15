import { useCallback, useEffect, useState } from 'react';
import {
  cancelDriverLeave,
  completeDriverTrip,
  fetchDriverGrievances,
  fetchDriverLeaves,
  fetchDriverProfile,
  fetchDriverTrips,
  reportTripOccupancy,
  requestDriverLeave,
  sendDriverLocation,
  startDriverTrip,
  submitDriverGrievance,
  syncOfflineTickets,
  verifyTicket,
  type DriverGrievance,
  type DriverLeave,
  type DriverProfile,
  type DriverTrip,
  type GrievanceCategory,
  type OfflineSyncResult,
  type OfflineValidation,
  type VerifyTicketResult,
} from './api';
import {
  formatDate,
  formatDateTime,
  formatTime,
  isIsoDateInBounds,
  leaveDateBounds,
  localDateInput,
} from './dates';

type DriverTab = 'trips' | 'leaves' | 'grievances';

const GRIEVANCE_CATEGORIES: Array<{ value: GrievanceCategory; label: string }> = [
  { value: 'SCHEDULE_ISSUE', label: 'Schedule issue' },
  { value: 'VEHICLE_CONDITION', label: 'Vehicle condition' },
  { value: 'ROUTE_HAZARD', label: 'Route hazard' },
  { value: 'PASSENGER_ISSUE', label: 'Passenger issue' },
  { value: 'OTHER', label: 'Other' },
];

const OFFLINE_QUEUE_KEY = 'smartbus.offlineTickets';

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
  const [tab, setTab] = useState<DriverTab>('trips');
  const [profile, setProfile] = useState<DriverProfile | null>(null);
  const [trips, setTrips] = useState<DriverTrip[]>([]);
  const [leaves, setLeaves] = useState<DriverLeave[]>([]);
  const [grievances, setGrievances] = useState<DriverGrievance[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [trackingTripId, setTrackingTripId] = useState<string | null>(null);
  const [lastFix, setLastFix] = useState<string | null>(null);
  const [trackingError, setTrackingError] = useState<string | null>(null);
  const [gpsInputs, setGpsInputs] = useState<Record<string, { lat: string; lng: string; speed: string }>>({});
  const [gpsBusyId, setGpsBusyId] = useState<string | null>(null);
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

  const leaveBounds = leaveDateBounds();
  const [leaveStart, setLeaveStart] = useState(() => localDateInput());
  const [leaveEnd, setLeaveEnd] = useState(() => localDateInput());
  const [leaveReason, setLeaveReason] = useState('');
  const [leaveBusy, setLeaveBusy] = useState(false);

  const [grievanceTripId, setGrievanceTripId] = useState('');
  const [grievanceCategory, setGrievanceCategory] = useState<GrievanceCategory>('SCHEDULE_ISSUE');
  const [grievanceSubject, setGrievanceSubject] = useState('');
  const [grievanceDescription, setGrievanceDescription] = useState('');
  const [grievanceBusy, setGrievanceBusy] = useState(false);

  const load = useCallback(async () => {
    try {
      const [driverProfile, driverTrips, driverLeaves, driverGrievances] = await Promise.all([
        fetchDriverProfile(),
        fetchDriverTrips(),
        fetchDriverLeaves(),
        fetchDriverGrievances(),
      ]);
      setProfile(driverProfile);
      setTrips(driverTrips);
      setLeaves(driverLeaves);
      setGrievances(driverGrievances);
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
    if (!grievanceTripId && trips.length > 0) {
      setGrievanceTripId(trips[0].id);
    }
  }, [trips, verifyTripId, grievanceTripId]);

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

  async function handleManualGps(trip: DriverTrip) {
    const entry = gpsInputs[trip.id] ?? { lat: '', lng: '', speed: '' };
    const latitude = Number(entry.lat);
    const longitude = Number(entry.lng);
    if (
      entry.lat.trim() === ''
      || entry.lng.trim() === ''
      || !Number.isFinite(latitude)
      || !Number.isFinite(longitude)
      || latitude < -90
      || latitude > 90
      || longitude < -180
      || longitude > 180
    ) {
      setError('Enter valid GPS latitude (-90 to 90) and longitude (-180 to 180)');
      return;
    }
    const speedKmh = entry.speed.trim() === '' ? null : Number(entry.speed);
    if (speedKmh !== null && (!Number.isFinite(speedKmh) || speedKmh < 0 || speedKmh > 180)) {
      setError('Speed must be between 0 and 180 km/h');
      return;
    }

    setGpsBusyId(trip.id);
    setError(null);
    setNotice(null);
    try {
      await sendDriverLocation(trip.id, {
        latitude,
        longitude,
        speedKmh,
        recordedAt: new Date().toISOString(),
      });
      setLastFix(new Date().toLocaleTimeString());
      setNotice(`GPS location updated for ${trip.routeCode ?? trip.id.slice(0, 8)}`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not send GPS update');
    } finally {
      setGpsBusyId(null);
    }
  }

  async function handleSubmitLeave(event: React.FormEvent) {
    event.preventDefault();
    if (
      !isIsoDateInBounds(leaveStart, leaveBounds.min, leaveBounds.max)
      || !isIsoDateInBounds(leaveEnd, leaveBounds.min, leaveBounds.max)
    ) {
      setError('Leave dates must be today or up to 1 year ahead');
      return;
    }
    if (leaveStart > leaveEnd) {
      setError('Leave end date must be on or after the start date');
      return;
    }
    if (leaveReason.trim().length < 5) {
      setError('Please enter a leave reason (at least 5 characters)');
      return;
    }
    setLeaveBusy(true);
    setError(null);
    setNotice(null);
    try {
      await requestDriverLeave({
        startDate: leaveStart,
        endDate: leaveEnd,
        reason: leaveReason.trim(),
      });
      setLeaveReason('');
      setNotice('Leave request submitted to your operator.');
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not submit leave request');
    } finally {
      setLeaveBusy(false);
    }
  }

  async function handleCancelLeave(leaveId: string) {
    setLeaveBusy(true);
    setError(null);
    setNotice(null);
    try {
      await cancelDriverLeave(leaveId);
      setNotice('Leave request cancelled.');
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not cancel leave request');
    } finally {
      setLeaveBusy(false);
    }
  }

  async function handleSubmitGrievance(event: React.FormEvent) {
    event.preventDefault();
    if (!grievanceTripId) {
      setError('Select a scheduled trip for the grievance');
      return;
    }
    if (grievanceSubject.trim().length < 3 || grievanceDescription.trim().length < 10) {
      setError('Enter a short subject and at least 10 characters explaining the issue');
      return;
    }
    setGrievanceBusy(true);
    setError(null);
    setNotice(null);
    try {
      await submitDriverGrievance({
        tripId: grievanceTripId,
        category: grievanceCategory,
        subject: grievanceSubject.trim(),
        description: grievanceDescription.trim(),
      });
      setGrievanceSubject('');
      setGrievanceDescription('');
      setNotice('Trip grievance submitted to your operator.');
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not submit trip grievance');
    } finally {
      setGrievanceBusy(false);
    }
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
      setError('Enter the passenger ticket code first');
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
      setError('Choose a trip and enter a ticket code before queueing');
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
          <p className="eyebrow">Driver dashboard</p>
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

      <div className="fleet-tabs" role="tablist" aria-label="Driver sections">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'trips'}
          className={tab === 'trips' ? 'active' : ''}
          onClick={() => setTab('trips')}
        >
          Scheduled trips <span>{trips.length}</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'leaves'}
          className={tab === 'leaves' ? 'active' : ''}
          onClick={() => setTab('leaves')}
        >
          Leave requests <span>{leaves.length}</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'grievances'}
          className={tab === 'grievances' ? 'active' : ''}
          onClick={() => setTab('grievances')}
        >
          Trip grievances <span>{grievances.length}</span>
        </button>
      </div>

      {tab === 'trips' && (
        <>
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
            {trips.map((trip) => {
              const manual = gpsInputs[trip.id] ?? { lat: '', lng: '', speed: '' };
              return (
                <article className="driver-trip" key={trip.id}>
                  <div className="driver-trip-head">
                    <div>
                      <strong>{trip.routeCode ?? 'Route'} · {trip.routeName ?? 'Unnamed route'}</strong>
                      <span>
                        {formatDate(trip.serviceDate)} · {formatTime(trip.plannedDeparture)}–{formatTime(trip.plannedArrival)}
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
                      <>
                        <button
                          type="button"
                          className="primary-button small"
                          disabled={busyId === trip.id}
                          onClick={() => void beginTracking(trip)}
                        >
                          Start & share GPS
                        </button>
                        <button
                          type="button"
                          className="secondary-button small"
                          disabled={busyId === trip.id}
                          onClick={() => void changeTrip(trip, 'start')}
                        >
                          Start trip
                        </button>
                      </>
                    )}
                    {trip.status === 'IN_PROGRESS' && (
                      <>
                        <button
                          type="button"
                          className="primary-button small"
                          disabled={trackingTripId === trip.id}
                          onClick={() => void beginTracking(trip)}
                        >
                          {trackingTripId === trip.id ? 'Live GPS active' : 'Start live GPS'}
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

                  {trip.status === 'IN_PROGRESS' && (
                    <div className="driver-actions">
                      <span className="occupancy-report">
                        <input
                          type="number"
                          step="any"
                          min={-90}
                          max={90}
                          placeholder="Latitude"
                          aria-label={`Latitude for ${trip.routeCode ?? trip.id}`}
                          value={manual.lat}
                          onChange={(event) => setGpsInputs((current) => ({
                            ...current,
                            [trip.id]: { ...manual, lat: event.target.value },
                          }))}
                        />
                        <input
                          type="number"
                          step="any"
                          min={-180}
                          max={180}
                          placeholder="Longitude"
                          aria-label={`Longitude for ${trip.routeCode ?? trip.id}`}
                          value={manual.lng}
                          onChange={(event) => setGpsInputs((current) => ({
                            ...current,
                            [trip.id]: { ...manual, lng: event.target.value },
                          }))}
                        />
                        <input
                          type="number"
                          step="any"
                          min={0}
                          max={180}
                          placeholder="Speed km/h"
                          aria-label={`Speed for ${trip.routeCode ?? trip.id}`}
                          value={manual.speed}
                          onChange={(event) => setGpsInputs((current) => ({
                            ...current,
                            [trip.id]: { ...manual, speed: event.target.value },
                          }))}
                        />
                        <button
                          type="button"
                          className="secondary-button small"
                          disabled={gpsBusyId === trip.id}
                          onClick={() => void handleManualGps(trip)}
                        >
                          {gpsBusyId === trip.id ? 'Sending…' : 'Send GPS fix'}
                        </button>
                      </span>
                    </div>
                  )}
                </article>
              );
            })}
          </div>

      <section className="ticket-verify">
        <div>
          <h3>Check in passengers</h3>
          <p className="panel-footnote">
            Enter or scan a passenger ticket code to verify boarding for the selected trip.
          </p>
        </div>

        <div className="ticket-verify-form">
          <label>
            Trip
            <select value={verifyTripId} onChange={(event) => setVerifyTripId(event.target.value)}>
              <option value="" disabled>Select trip</option>
              {trips.map((trip) => (
                <option key={trip.id} value={trip.id}>
                  {trip.routeCode ?? 'Route'} · {formatDate(trip.serviceDate)} · {trip.status}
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
            Ticket code
            <textarea
              value={qrCode}
              onChange={(event) => setQrCode(event.target.value)}
              placeholder="Paste passenger ticket code"
            />
          </label>
        </div>

        {verifyResult && (
          <div className={`verify-result ${verifyResult.result === 'ACCEPTED' ? 'accepted' : 'rejected'}`}>
            <strong>{verifyResult.result} · {verifyResult.message}</strong>
            <span>
              {verifyResult.passengerName ?? 'Unknown passenger'}
              {verifyResult.seatNumber
                ? ` · Seat${verifyResult.seatNumber.includes(',') ? 's' : ''} ${verifyResult.seatNumber}`
                : ''}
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
        </>
      )}

      {tab === 'leaves' && (
        <div className="fleet-section">
          <form className="fleet-form" onSubmit={handleSubmitLeave}>
            <label>
              Start date
              <input
                type="date"
                min={leaveBounds.min}
                max={leaveBounds.max}
                value={leaveStart}
                onChange={(event) => setLeaveStart(event.target.value)}
                required
              />
            </label>
            <label>
              End date
              <input
                type="date"
                min={leaveBounds.min}
                max={leaveBounds.max}
                value={leaveEnd}
                onChange={(event) => setLeaveEnd(event.target.value)}
                required
              />
            </label>
            <label>
              Reason for leave
              <input
                type="text"
                value={leaveReason}
                onChange={(event) => setLeaveReason(event.target.value)}
                placeholder="Medical appointment, family emergency..."
                minLength={5}
                maxLength={500}
                required
              />
            </label>
            <div className="inline-actions">
              <button type="submit" className="primary-button small" disabled={leaveBusy}>
                {leaveBusy ? 'Submitting…' : 'Request leave'}
              </button>
            </div>
          </form>

          <div className="fleet-list">
            {leaves.length === 0 && <p className="empty-state">No leave requests submitted yet.</p>}
            {leaves.map((leave) => (
              <article className="fleet-item" key={leave.id}>
                <div>
                  <strong>
                    {formatDate(leave.startDate)} – {formatDate(leave.endDate)}
                  </strong>
                  <span>{leave.reason}</span>
                  {leave.operatorNote && <span>Operator note: {leave.operatorNote}</span>}
                </div>
                <div className="fleet-meta">
                  <span className={`chip ${leave.status === 'APPROVED' ? 'chip-on' : ''}`}>
                    {leave.status}
                  </span>
                  <span>Requested {formatDateTime(leave.createdAt)}</span>
                  {leave.status === 'PENDING' && (
                    <button
                      type="button"
                      className="secondary-button small"
                      disabled={leaveBusy}
                      onClick={() => void handleCancelLeave(leave.id)}
                    >
                      Cancel
                    </button>
                  )}
                </div>
              </article>
            ))}
          </div>
        </div>
      )}

      {tab === 'grievances' && (
        <div className="fleet-section">
          {trips.length === 0 ? (
            <p className="empty-state">You need at least one assigned trip before filing a trip grievance.</p>
          ) : (
            <form className="fleet-form" onSubmit={handleSubmitGrievance}>
              <label>
                Scheduled trip
                <select
                  value={grievanceTripId}
                  onChange={(event) => setGrievanceTripId(event.target.value)}
                  required
                >
                  {trips.map((trip) => (
                    <option key={trip.id} value={trip.id}>
                      {trip.routeCode ?? 'Route'} · {trip.routeName ?? 'Trip'} ({formatDate(trip.serviceDate)})
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Category
                <select
                  value={grievanceCategory}
                  onChange={(event) => setGrievanceCategory(event.target.value as GrievanceCategory)}
                >
                  {GRIEVANCE_CATEGORIES.map((item) => (
                    <option key={item.value} value={item.value}>
                      {item.label}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Subject
                <input
                  type="text"
                  value={grievanceSubject}
                  onChange={(event) => setGrievanceSubject(event.target.value)}
                  placeholder="Short summary of the trip issue"
                  minLength={3}
                  maxLength={140}
                  required
                />
              </label>
              <label>
                Details
                <input
                  type="text"
                  value={grievanceDescription}
                  onChange={(event) => setGrievanceDescription(event.target.value)}
                  placeholder="Describe the timing, vehicle, route, or passenger issue"
                  minLength={10}
                  maxLength={1000}
                  required
                />
              </label>
              <div className="inline-actions">
                <button type="submit" className="primary-button small" disabled={grievanceBusy}>
                  {grievanceBusy ? 'Submitting…' : 'Submit grievance'}
                </button>
              </div>
            </form>
          )}

          <div className="fleet-list">
            {grievances.length === 0 && <p className="empty-state">No trip grievances submitted yet.</p>}
            {grievances.map((item) => (
              <article className="fleet-item" key={item.id}>
                <div>
                  <strong>
                    {item.subject} · {item.routeCode ?? 'Trip'}
                  </strong>
                  <span>{item.description}</span>
                  <span>
                    {item.category} · {item.serviceDate ? formatDate(item.serviceDate) : 'Trip'}
                    {item.resolutionNote ? ` · Operator response: ${item.resolutionNote}` : ''}
                  </span>
                </div>
                <div className="fleet-meta">
                  <span className={`chip ${item.status === 'RESOLVED' ? 'chip-on' : ''}`}>
                    {item.status}
                  </span>
                  <span>Filed {formatDateTime(item.createdAt)}</span>
                </div>
              </article>
            ))}
          </div>
        </div>
      )}
    </article>
  );
}
