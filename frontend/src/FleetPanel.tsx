import { useCallback, useState, useEffect, type ReactNode } from 'react';
import {
  createBus,
  createDisruption,
  createDriver,
  createRoute,
  createSchedule,
  createStop,
  createTrip,
  deleteBus,
  deleteDisruption,
  deleteDriver,
  deleteRoute,
  deleteSchedule,
  deleteStop,
  deleteTrip,
  fetchBuses,
  fetchDrivers,
  fetchOperatorDisruptions,
  fetchRoutes,
  fetchSchedules,
  fetchStops,
  fetchTripSeats,
  fetchTrips,
  resolveDisruption,
  type Bus,
  type BusStop,
  type BusType,
  type Disruption,
  type DisruptionSeverity,
  type DisruptionType,
  type Driver,
  type Route,
  type Schedule,
  type Seat,
  type Trip,
} from './api';

type FleetTab = 'buses' | 'stops' | 'routes' | 'drivers' | 'schedules' | 'trips' | 'disruptions';

const tabs: Array<{ id: FleetTab; label: string }> = [
  { id: 'buses', label: 'Buses' },
  { id: 'stops', label: 'Stops' },
  { id: 'routes', label: 'Routes' },
  { id: 'drivers', label: 'Drivers' },
  { id: 'schedules', label: 'Schedules' },
  { id: 'trips', label: 'Trips' },
  { id: 'disruptions', label: 'Disruptions' },
];

const disruptionTypes: DisruptionType[] = [
  'DELAY',
  'BREAKDOWN',
  'ROUTE_CHANGE',
  'SKIPPED_STOP',
  'CANCELLATION',
];
const disruptionSeverities: DisruptionSeverity[] = ['LOW', 'MEDIUM', 'HIGH'];

const busTypes: BusType[] = ['AC_SEATER', 'NON_AC_SEATER', 'AC_SLEEPER', 'NON_AC_SLEEPER'];

function field(form: FormData, name: string): string {
  return String(form.get(name) ?? '').trim();
}

function routeLabel(route: Route): string {
  return `${route.code} · ${route.name}`;
}

function scheduleLabel(schedule: Schedule, routes: Route[]): string {
  const route = routes.find((item) => item.id === schedule.routeId);
  return `${schedule.departureTime.slice(0, 5)} · ${route ? routeLabel(route) : schedule.routeId}`;
}

interface FleetCardProps {
  itemKey: string;
  confirmKey: string | null;
  busyKey: string | null;
  saving: boolean;
  confirmText: string;
  onToggleConfirm: (key: string | null) => void;
  onConfirmDelete: () => void;
  meta: ReactNode;
  children: ReactNode;
}

function FleetCard({
  itemKey,
  confirmKey,
  busyKey,
  saving,
  confirmText,
  onToggleConfirm,
  onConfirmDelete,
  meta,
  children,
}: FleetCardProps) {
  const confirming = confirmKey === itemKey;
  const deleting = busyKey === itemKey;
  return (
    <article className="fleet-item fleet-item-stack">
      <div className="fleet-item-row">
        <div>{children}</div>
        <div className="fleet-meta">
          {meta}
          <button
            type="button"
            className="danger-button small"
            disabled={saving || deleting}
            onClick={() => onToggleConfirm(confirming ? null : itemKey)}
          >
            {confirming ? 'Cancel' : 'Delete'}
          </button>
        </div>
      </div>
      {confirming && (
        <div className="decline-box">
          <span className="panel-subtitle">{confirmText}</span>
          <button
            type="button"
            className="danger-button small"
            disabled={saving || deleting}
            onClick={onConfirmDelete}
          >
            {deleting ? 'Deleting…' : 'Confirm delete'}
          </button>
        </div>
      )}
    </article>
  );
}

export default function FleetPanel() {
  const [tab, setTab] = useState<FleetTab>('buses');
  const [buses, setBuses] = useState<Bus[]>([]);
  const [stops, setStops] = useState<BusStop[]>([]);
  const [routes, setRoutes] = useState<Route[]>([]);
  const [drivers, setDrivers] = useState<Driver[]>([]);
  const [schedules, setSchedules] = useState<Schedule[]>([]);
  const [trips, setTrips] = useState<Trip[]>([]);
  const [disruptions, setDisruptions] = useState<Disruption[]>([]);
  const [disruptionScope, setDisruptionScope] = useState<'trip' | 'route'>('trip');
  const [seats, setSeats] = useState<Seat[] | null>(null);
  const [seatTripId, setSeatTripId] = useState<string | null>(null);
  const [confirmKey, setConfirmKey] = useState<string | null>(null);
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [busData, stopData, routeData, driverData, scheduleData, tripData, disruptionData] = await Promise.all([
        fetchBuses(),
        fetchStops(),
        fetchRoutes(),
        fetchDrivers(),
        fetchSchedules(),
        fetchTrips(),
        fetchOperatorDisruptions(),
      ]);
      setBuses(busData);
      setStops(stopData);
      setRoutes(routeData);
      setDrivers(driverData);
      setSchedules(scheduleData);
      setTrips(tripData);
      setDisruptions(disruptionData);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load fleet data');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  async function submit(
    form: HTMLFormElement,
    action: () => Promise<unknown>,
    message: string,
  ) {
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      form.reset();
      setNotice(message);
      await loadAll();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Request failed');
    } finally {
      setSaving(false);
    }
  }

  async function showSeats(tripId: string) {
    setSeatTripId(tripId);
    setSeats(null);
    setError(null);
    try {
      setSeats(await fetchTripSeats(tripId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load seats');
    }
  }

  async function resolveActiveDisruption(disruptionId: string) {
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      await resolveDisruption(disruptionId);
      setNotice('Disruption resolved');
      await loadAll();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not resolve disruption');
    } finally {
      setSaving(false);
    }
  }

  async function removeItem(
    key: string,
    action: () => Promise<void>,
    message: string,
    after?: () => void,
  ) {
    setBusyKey(key);
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setConfirmKey(null);
      after?.();
      setNotice(message);
      await loadAll();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not delete record');
    } finally {
      setBusyKey(null);
      setSaving(false);
    }
  }

  return (
    <section className="panel fleet-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Fleet operations</p>
          <h2>Fleet management</h2>
        </div>
        <button className="secondary-button" type="button" onClick={() => void loadAll()} disabled={loading}>
          {loading ? 'Loading' : 'Reload'}
        </button>
      </div>

      <div className="fleet-tabs" role="tablist" aria-label="Fleet resources">
        {tabs.map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={tab === item.id}
            className={tab === item.id ? 'active' : ''}
            onClick={() => {
              setTab(item.id);
              setSeats(null);
              setSeatTripId(null);
              setConfirmKey(null);
            }}
          >
            {item.label}
            <span>
              {item.id === 'buses' && buses.length}
              {item.id === 'stops' && stops.length}
              {item.id === 'routes' && routes.length}
              {item.id === 'drivers' && drivers.length}
              {item.id === 'schedules' && schedules.length}
              {item.id === 'trips' && trips.length}
              {item.id === 'disruptions' && disruptions.filter((disruption) => disruption.active).length}
            </span>
          </button>
        ))}
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}

      {tab === 'buses' && (
        <div className="fleet-layout">
          <form
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              void submit(form, () => createBus({
                registrationNumber: field(data, 'registrationNumber'),
                model: field(data, 'model'),
                busType: field(data, 'busType') as BusType,
                capacity: Number(field(data, 'capacity')),
                hasReservedSeats: data.get('hasReservedSeats') === 'on',
                gpsDeviceId: field(data, 'gpsDeviceId'),
                active: data.get('active') === 'on',
              }), 'Bus added to the fleet');
            }}
          >
            <h3>Add a bus</h3>
            <label>Registration<input name="registrationNumber" required maxLength={40} placeholder="DL-01-AB-1234" /></label>
            <label>Model<input name="model" maxLength={120} placeholder="Volvo 9600" /></label>
            <label>
              Type
              <select name="busType" defaultValue="AC_SEATER">
                {busTypes.map((type) => <option key={type} value={type}>{type.replaceAll('_', ' ')}</option>)}
              </select>
            </label>
            <label>Capacity<input name="capacity" type="number" min={1} max={100} defaultValue={40} required /></label>
            <label>GPS device<input name="gpsDeviceId" maxLength={80} placeholder="Optional" /></label>
            <label className="checkbox-field"><input name="hasReservedSeats" type="checkbox" /> Reserved seats</label>
            <label className="checkbox-field"><input name="active" type="checkbox" defaultChecked /> Active</label>
            <button className="primary-button" type="submit" disabled={saving}>Add bus</button>
          </form>

          <div className="fleet-list">
            {buses.length === 0 && <p className="empty-state">No buses yet.</p>}
            {buses.map((bus) => (
              <FleetCard
                key={bus.id}
                itemKey={`bus:${bus.id}`}
                confirmKey={confirmKey}
                busyKey={busyKey}
                saving={saving}
                confirmText={`Delete bus ${bus.registrationNumber} and any schedules or trips using it?`}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(`bus:${bus.id}`, () => deleteBus(bus.id), 'Bus deleted')}
                meta={(
                  <>
                    <span>{bus.capacity} seats</span>
                    <span className={bus.active ? 'chip chip-on' : 'chip'}>{bus.active ? 'Active' : 'Inactive'}</span>
                  </>
                )}
              >
                <strong>{bus.registrationNumber}</strong>
                <span>{bus.model ?? 'No model'} · {bus.busType.replaceAll('_', ' ')}</span>
              </FleetCard>
            ))}
          </div>
        </div>
      )}

      {tab === 'stops' && (
        <div className="fleet-layout">
          <form
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              void submit(form, () => createStop({
                code: field(data, 'code'),
                name: field(data, 'name'),
                address: field(data, 'address'),
                latitude: Number(field(data, 'latitude')),
                longitude: Number(field(data, 'longitude')),
                active: data.get('active') === 'on',
              }), 'Stop created');
            }}
          >
            <h3>Add a stop</h3>
            <label>Code<input name="code" required maxLength={40} placeholder="STP-001" /></label>
            <label>Name<input name="name" required maxLength={200} placeholder="Central Station" /></label>
            <label>Address<input name="address" maxLength={300} placeholder="Optional" /></label>
            <label>Latitude<input name="latitude" type="number" step="0.0000001" min={-90} max={90} required placeholder="28.6139" /></label>
            <label>Longitude<input name="longitude" type="number" step="0.0000001" min={-180} max={180} required placeholder="77.2090" /></label>
            <label className="checkbox-field"><input name="active" type="checkbox" defaultChecked /> Active</label>
            <button className="primary-button" type="submit" disabled={saving}>Add stop</button>
          </form>

          <div className="fleet-list">
            {stops.length === 0 && <p className="empty-state">No stops yet.</p>}
            {stops.map((stop) => (
              <FleetCard
                key={stop.id}
                itemKey={`stop:${stop.id}`}
                confirmKey={confirmKey}
                busyKey={busyKey}
                saving={saving}
                confirmText={`Delete stop ${stop.code} · ${stop.name} and any routes using it as origin or destination?`}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(`stop:${stop.id}`, () => deleteStop(stop.id), 'Stop deleted')}
                meta={(
                  <>
                    <span>{stop.latitude.toFixed(4)}, {stop.longitude.toFixed(4)}</span>
                    <span className={stop.active ? 'chip chip-on' : 'chip'}>{stop.active ? 'Active' : 'Inactive'}</span>
                  </>
                )}
              >
                <strong>{stop.code} · {stop.name}</strong>
                <span>{stop.address ?? 'No address'}</span>
              </FleetCard>
            ))}
          </div>
        </div>
      )}

      {tab === 'routes' && (
        <div className="fleet-layout">
          <form
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const distance = Number(field(data, 'distanceKm'));
              void submit(form, () => createRoute({
                code: field(data, 'code'),
                name: field(data, 'name'),
                distanceKm: distance,
                active: data.get('active') === 'on',
                stops: [
                  { stopId: field(data, 'originStopId'), distanceFromOriginKm: 0, dwellSeconds: 60 },
                  { stopId: field(data, 'destinationStopId'), distanceFromOriginKm: distance, dwellSeconds: 60 },
                ],
              }), 'Route created');
            }}
          >
            <h3>Add a route</h3>
            {stops.length < 2 && <p className="form-hint">Create at least two stops first.</p>}
            <label>Code<input name="code" required maxLength={40} placeholder="RT-001" /></label>
            <label>Name<input name="name" required maxLength={200} placeholder="Central to Airport" /></label>
            <label>Distance (km)<input name="distanceKm" type="number" step="0.1" min={0} required placeholder="12.5" /></label>
            <label>
              Origin
              <select name="originStopId" required defaultValue="">
                <option value="" disabled>Select origin</option>
                {stops.map((stop) => <option key={stop.id} value={stop.id}>{stop.code} · {stop.name}</option>)}
              </select>
            </label>
            <label>
              Destination
              <select name="destinationStopId" required defaultValue="">
                <option value="" disabled>Select destination</option>
                {stops.map((stop) => <option key={stop.id} value={stop.id}>{stop.code} · {stop.name}</option>)}
              </select>
            </label>
            <label className="checkbox-field"><input name="active" type="checkbox" defaultChecked /> Active</label>
            <button className="primary-button" type="submit" disabled={saving || stops.length < 2}>Add route</button>
          </form>

          <div className="fleet-list">
            {routes.length === 0 && <p className="empty-state">No routes yet.</p>}
            {routes.map((route) => (
              <FleetCard
                key={route.id}
                itemKey={`route:${route.id}`}
                confirmKey={confirmKey}
                busyKey={busyKey}
                saving={saving}
                confirmText={`Delete route ${routeLabel(route)} and its schedules and trips?`}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(`route:${route.id}`, () => deleteRoute(route.id), 'Route deleted')}
                meta={(
                  <>
                    <span>{route.stops.map((stop) => stop.code).join(' → ')}</span>
                    <span className={route.active ? 'chip chip-on' : 'chip'}>{route.active ? 'Active' : 'Inactive'}</span>
                  </>
                )}
              >
                <strong>{routeLabel(route)}</strong>
                <span>{route.distanceKm} km · {route.stops.length} stops</span>
              </FleetCard>
            ))}
          </div>
        </div>
      )}

      {tab === 'drivers' && (
        <div className="fleet-layout">
          <form
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              void submit(form, () => createDriver({
                email: field(data, 'email'),
                password: field(data, 'password'),
                fullName: field(data, 'fullName'),
                phone: field(data, 'phone'),
                licenseNumber: field(data, 'licenseNumber'),
                joiningDate: field(data, 'joiningDate'),
              }), 'Driver account created');
            }}
          >
            <h3>Add a driver</h3>
            <label>Email<input name="email" type="email" required maxLength={320} /></label>
            <label>Password<input name="password" type="password" required minLength={10} maxLength={100} /></label>
            <label>Full name<input name="fullName" required maxLength={150} /></label>
            <label>Phone<input name="phone" maxLength={20} /></label>
            <label>License<input name="licenseNumber" required maxLength={80} /></label>
            <label>Joining date<input name="joiningDate" type="date" required /></label>
            <button className="primary-button" type="submit" disabled={saving}>Add driver</button>
          </form>

          <div className="fleet-list">
            {drivers.length === 0 && <p className="empty-state">No drivers yet.</p>}
            {drivers.map((driver) => (
              <FleetCard
                key={driver.id}
                itemKey={`driver:${driver.id}`}
                confirmKey={confirmKey}
                busyKey={busyKey}
                saving={saving}
                confirmText={`Delete driver ${driver.fullName} and unassign them from any trips?`}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(`driver:${driver.id}`, () => deleteDriver(driver.id), 'Driver deleted')}
                meta={(
                  <>
                    <span>{driver.joiningDate ?? 'No joining date'}</span>
                    <span className="chip chip-on">{driver.status}</span>
                  </>
                )}
              >
                <strong>{driver.fullName}</strong>
                <span>{driver.email} · {driver.licenseNumber}</span>
              </FleetCard>
            ))}
          </div>
        </div>
      )}

      {tab === 'schedules' && (
        <div className="fleet-layout">
          <form
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              void submit(form, () => createSchedule({
                routeId: field(data, 'routeId'),
                busId: field(data, 'busId'),
                departureTime: `${field(data, 'departureTime')}:00`,
                durationMinutes: Number(field(data, 'durationMinutes')),
                daysOfWeek: [0, 1, 2, 3, 4, 5, 6],
                fareAmount: Number(field(data, 'fareAmount')),
                currency: field(data, 'currency'),
                seatLayoutCode: field(data, 'seatLayoutCode'),
                active: data.get('active') === 'on',
              }), 'Schedule created');
            }}
          >
            <h3>Add a schedule</h3>
            <label>
              Route
              <select name="routeId" required defaultValue="">
                <option value="" disabled>Select route</option>
                {routes.map((route) => <option key={route.id} value={route.id}>{routeLabel(route)}</option>)}
              </select>
            </label>
            <label>
              Bus
              <select name="busId" required defaultValue="">
                <option value="" disabled>Select bus</option>
                {buses.map((bus) => <option key={bus.id} value={bus.id}>{bus.registrationNumber}</option>)}
              </select>
            </label>
            <label>Departure<input name="departureTime" type="time" required defaultValue="08:30" /></label>
            <label>Duration (min)<input name="durationMinutes" type="number" min={1} defaultValue={90} required /></label>
            <label>Fare<input name="fareAmount" type="number" step="0.01" min={0} defaultValue={25} required /></label>
            <label>Currency<input name="currency" defaultValue="INR" minLength={3} maxLength={3} required /></label>
            <label>Seat layout<input name="seatLayoutCode" maxLength={40} defaultValue="STANDARD" /></label>
            <label className="checkbox-field"><input name="active" type="checkbox" defaultChecked /> Active</label>
            <button className="primary-button" type="submit" disabled={saving || routes.length === 0 || buses.length === 0}>Add schedule</button>
          </form>

          <div className="fleet-list">
            {schedules.length === 0 && <p className="empty-state">No schedules yet.</p>}
            {schedules.map((schedule) => (
              <FleetCard
                key={schedule.id}
                itemKey={`schedule:${schedule.id}`}
                confirmKey={confirmKey}
                busyKey={busyKey}
                saving={saving}
                confirmText={`Delete schedule ${scheduleLabel(schedule, routes)}? Existing trips will remain unlinked.`}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(`schedule:${schedule.id}`, () => deleteSchedule(schedule.id), 'Schedule deleted')}
                meta={(
                  <>
                    <span>{schedule.daysOfWeek.length} days/week</span>
                    <span className={schedule.active ? 'chip chip-on' : 'chip'}>{schedule.active ? 'Active' : 'Inactive'}</span>
                  </>
                )}
              >
                <strong>{scheduleLabel(schedule, routes)}</strong>
                <span>{schedule.durationMinutes} min · {schedule.fareAmount} {schedule.currency}</span>
              </FleetCard>
            ))}
          </div>
        </div>
      )}

      {tab === 'trips' && (
        <div className="fleet-layout">
          <form
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              void submit(form, () => createTrip({
                scheduleId: field(data, 'scheduleId'),
                serviceDate: field(data, 'serviceDate'),
                driverId: field(data, 'driverId') || null,
              }), 'Trip created with seat inventory');
            }}
          >
            <h3>Create a trip</h3>
            <label>
              Schedule
              <select name="scheduleId" required defaultValue="">
                <option value="" disabled>Select schedule</option>
                {schedules.map((schedule) => (
                  <option key={schedule.id} value={schedule.id}>{scheduleLabel(schedule, routes)}</option>
                ))}
              </select>
            </label>
            <label>Service date<input name="serviceDate" type="date" required /></label>
            <label>
              Driver
              <select name="driverId" defaultValue="">
                <option value="">Unassigned</option>
                {drivers.map((driver) => <option key={driver.id} value={driver.id}>{driver.fullName}</option>)}
              </select>
            </label>
            <button className="primary-button" type="submit" disabled={saving || schedules.length === 0}>Create trip</button>
          </form>

          <div className="fleet-list">
            {trips.length === 0 && <p className="empty-state">No trips yet.</p>}
            {trips.map((trip) => (
              <FleetCard
                key={trip.id}
                itemKey={`trip:${trip.id}`}
                confirmKey={confirmKey}
                busyKey={busyKey}
                saving={saving}
                confirmText={`Delete trip on ${trip.serviceDate} and all its seats, bookings, and tracking data?`}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(
                  `trip:${trip.id}`,
                  () => deleteTrip(trip.id),
                  'Trip deleted',
                  () => {
                    if (seatTripId === trip.id) {
                      setSeats(null);
                      setSeatTripId(null);
                    }
                  },
                )}
                meta={(
                  <button
                    type="button"
                    className="secondary-button small"
                    onClick={() => void showSeats(trip.id)}
                  >
                    Seats
                  </button>
                )}
              >
                <strong>{trip.serviceDate} · {trip.status}</strong>
                <span>{trip.seatCount} seats · GPS {trip.gpsStatus}</span>
              </FleetCard>
            ))}

            {seats && (
              <div className="seat-panel">
                <div className="seat-panel-head">
                  <strong>Seat inventory</strong>
                  <span>{seatTripId?.slice(0, 8)}</span>
                </div>
                <div className="seat-grid">
                  {seats.map((seat) => (
                    <span key={seat.seatNumber} className={`seat ${seat.status.toLowerCase()}`}>
                      {seat.seatNumber}
                    </span>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {tab === 'disruptions' && (
        <div className="fleet-layout">
          <form
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const tripId = disruptionScope === 'trip' ? field(data, 'tripId') : null;
              const routeId = disruptionScope === 'route' ? field(data, 'routeId') : null;
              void submit(form, () => createDisruption({
                tripId,
                routeId,
                type: field(data, 'type') as DisruptionType,
                severity: field(data, 'severity') as DisruptionSeverity,
                description: field(data, 'description') || undefined,
              }), 'Disruption reported and notifications sent');
            }}
          >
            <h3>Report a disruption</h3>
            <label>
              Scope
              <select
                value={disruptionScope}
                onChange={(event) => setDisruptionScope(event.target.value as 'trip' | 'route')}
              >
                <option value="trip">Trip</option>
                <option value="route">Route</option>
              </select>
            </label>
            {disruptionScope === 'trip' ? (
              <label>
                Trip
                <select name="tripId" required defaultValue="">
                  <option value="" disabled>Select trip</option>
                  {trips.map((trip) => (
                    <option key={trip.id} value={trip.id}>
                      {trip.serviceDate} · {trip.status} · {trip.id.slice(0, 8)}
                    </option>
                  ))}
                </select>
              </label>
            ) : (
              <label>
                Route
                <select name="routeId" required defaultValue="">
                  <option value="" disabled>Select route</option>
                  {routes.map((route) => (
                    <option key={route.id} value={route.id}>{routeLabel(route)}</option>
                  ))}
                </select>
              </label>
            )}
            <label>
              Type
              <select name="type" defaultValue="DELAY">
                {disruptionTypes.map((type) => (
                  <option key={type} value={type}>{type.replaceAll('_', ' ')}</option>
                ))}
              </select>
            </label>
            <label>
              Severity
              <select name="severity" defaultValue="MEDIUM">
                {disruptionSeverities.map((severity) => (
                  <option key={severity} value={severity}>{severity}</option>
                ))}
              </select>
            </label>
            <label>
              Description
              <textarea name="description" rows={3} maxLength={2000} placeholder="What should passengers know?" />
            </label>
            <button
              className="primary-button"
              type="submit"
              disabled={saving || (disruptionScope === 'trip' ? trips.length === 0 : routes.length === 0)}
            >
              Report disruption
            </button>
          </form>

          <div className="fleet-list">
            {disruptions.length === 0 && <p className="empty-state">No disruptions reported.</p>}
            {disruptions.map((disruption) => (
              <FleetCard
                key={disruption.id}
                itemKey={`disruption:${disruption.id}`}
                confirmKey={confirmKey}
                busyKey={busyKey}
                saving={saving}
                confirmText={`Permanently delete this ${disruption.type.replaceAll('_', ' ')} disruption?`}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(`disruption:${disruption.id}`, () => deleteDisruption(disruption.id), 'Disruption deleted')}
                meta={(
                  <>
                    <span className={disruption.active ? 'chip chip-on' : 'chip'}>
                      {disruption.active ? 'Active' : 'Resolved'}
                    </span>
                    {disruption.active && (
                      <button
                        type="button"
                        className="secondary-button small"
                        disabled={saving}
                        onClick={() => void resolveActiveDisruption(disruption.id)}
                      >
                        Resolve
                      </button>
                    )}
                  </>
                )}
              >
                <strong>
                  {disruption.type.replaceAll('_', ' ')} · {disruption.severity}
                </strong>
                <span>{disruption.description ?? 'No description'}</span>
                <span>
                  {disruption.tripId
                    ? `Trip ${disruption.tripId.slice(0, 8)}`
                    : `Route ${disruption.routeId?.slice(0, 8) ?? '—'}`}
                </span>
              </FleetCard>
            ))}
          </div>
        </div>
      )}
    </section>
  );
}
