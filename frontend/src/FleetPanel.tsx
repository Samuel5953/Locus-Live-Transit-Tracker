import { useCallback, useState, useEffect, type ReactNode } from 'react';
import BusSeatMap from './BusSeatMap';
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
  updateBus,
  updateDisruption,
  updateDriver,
  updateRoute,
  updateSchedule,
  updateStop,
  updateTrip,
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
import {
  driverBirthDateBounds,
  driverJoiningDateBounds,
  formatDate,
  isIsoDateInBounds,
  tripServiceDateBounds,
} from './dates';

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
const driverStatuses = ['ACTIVE', 'SUSPENDED', 'INACTIVE'];
const tripStatuses = ['SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'];
const busTypes: BusType[] = ['AC_SEATER', 'NON_AC_SEATER', 'AC_SLEEPER', 'NON_AC_SLEEPER'];
const MAX_BUS_CAPACITY = 75;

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
  isEditing: boolean;
  confirmText: string;
  onEdit: () => void;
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
  isEditing,
  confirmText,
  onEdit,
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
            className="secondary-button small"
            disabled={saving || deleting}
            onClick={onEdit}
          >
            {isEditing ? 'Editing' : 'Edit'}
          </button>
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

  const [editingBus, setEditingBus] = useState<Bus | null>(null);
  const [editingStop, setEditingStop] = useState<BusStop | null>(null);
  const [editingRoute, setEditingRoute] = useState<Route | null>(null);
  const [editingDriver, setEditingDriver] = useState<Driver | null>(null);
  const [editingSchedule, setEditingSchedule] = useState<Schedule | null>(null);
  const [editingTrip, setEditingTrip] = useState<Trip | null>(null);
  const [editingDisruption, setEditingDisruption] = useState<Disruption | null>(null);

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const clearEditing = useCallback(() => {
    setEditingBus(null);
    setEditingStop(null);
    setEditingRoute(null);
    setEditingDriver(null);
    setEditingSchedule(null);
    setEditingTrip(null);
    setEditingDisruption(null);
  }, []);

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
    after?: () => void,
  ) {
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      form.reset();
      after?.();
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

  const birthBounds = driverBirthDateBounds();
  const joiningBounds = driverJoiningDateBounds();
  const serviceBounds = tripServiceDateBounds();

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
              clearEditing();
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
            key={editingBus?.id ?? 'new-bus'}
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const capacity = Number(field(data, 'capacity'));
              if (!Number.isInteger(capacity) || capacity < 1 || capacity > MAX_BUS_CAPACITY) {
                setError(`Bus capacity must be between 1 and ${MAX_BUS_CAPACITY} seats`);
                return;
              }
              const payload = {
                registrationNumber: field(data, 'registrationNumber'),
                model: field(data, 'model'),
                busType: field(data, 'busType') as BusType,
                capacity,
                hasReservedSeats: data.get('hasReservedSeats') === 'on',
                gpsDeviceId: field(data, 'gpsDeviceId'),
                active: data.get('active') === 'on',
              };
              if (editingBus) {
                void submit(
                  form,
                  () => updateBus(editingBus.id, payload),
                  'Bus updated',
                  () => setEditingBus(null),
                );
                return;
              }
              void submit(form, () => createBus(payload), 'Bus added to the fleet');
            }}
          >
            <h3>{editingBus ? 'Edit bus' : 'Add a bus'}</h3>
            <label>
              Registration
              <input
                name="registrationNumber"
                required
                maxLength={40}
                placeholder="DL-01-AB-1234"
                defaultValue={editingBus?.registrationNumber ?? ''}
              />
            </label>
            <label>
              Model
              <input
                name="model"
                maxLength={120}
                placeholder="Volvo 9600"
                defaultValue={editingBus?.model ?? ''}
              />
            </label>
            <label>
              Type
              <select name="busType" defaultValue={editingBus?.busType ?? 'AC_SEATER'}>
                {busTypes.map((type) => <option key={type} value={type}>{type.replaceAll('_', ' ')}</option>)}
              </select>
            </label>
            <label>
              Capacity (max 75)
              <input
                name="capacity"
                type="number"
                min={1}
                max={MAX_BUS_CAPACITY}
                defaultValue={editingBus?.capacity ?? 40}
                required
              />
            </label>
            <label>
              GPS device
              <input
                name="gpsDeviceId"
                maxLength={80}
                placeholder="Optional"
                defaultValue={editingBus?.gpsDeviceId ?? ''}
              />
            </label>
            <label className="checkbox-field">
              <input name="hasReservedSeats" type="checkbox" defaultChecked={editingBus?.hasReservedSeats ?? false} />
              Reserved seats
            </label>
            <label className="checkbox-field">
              <input name="active" type="checkbox" defaultChecked={editingBus?.active ?? true} />
              Active
            </label>
            <div className="fleet-form-actions">
              <button className="primary-button" type="submit" disabled={saving}>
                {editingBus ? 'Save bus' : 'Add bus'}
              </button>
              {editingBus && (
                <button className="secondary-button" type="button" onClick={() => setEditingBus(null)}>
                  Cancel edit
                </button>
              )}
            </div>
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
                isEditing={editingBus?.id === bus.id}
                confirmText={`Delete bus ${bus.registrationNumber} and any schedules or trips using it?`}
                onEdit={() => {
                  setConfirmKey(null);
                  setEditingBus(bus);
                }}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(
                  `bus:${bus.id}`,
                  () => deleteBus(bus.id),
                  'Bus deleted',
                  () => {
                    if (editingBus?.id === bus.id) {
                      setEditingBus(null);
                    }
                  },
                )}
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
            key={editingStop?.id ?? 'new-stop'}
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const payload = {
                code: field(data, 'code'),
                name: field(data, 'name'),
                address: field(data, 'address'),
                latitude: Number(field(data, 'latitude')),
                longitude: Number(field(data, 'longitude')),
                active: data.get('active') === 'on',
              };
              if (editingStop) {
                void submit(
                  form,
                  () => updateStop(editingStop.id, payload),
                  'Stop updated',
                  () => setEditingStop(null),
                );
                return;
              }
              void submit(form, () => createStop(payload), 'Stop created');
            }}
          >
            <h3>{editingStop ? 'Edit stop' : 'Add a stop'}</h3>
            <label>
              Code
              <input
                name="code"
                required
                maxLength={40}
                placeholder="STP-001"
                defaultValue={editingStop?.code ?? ''}
              />
            </label>
            <label>
              Name
              <input
                name="name"
                required
                maxLength={200}
                placeholder="Central Station"
                defaultValue={editingStop?.name ?? ''}
              />
            </label>
            <label>
              Address
              <input
                name="address"
                maxLength={300}
                placeholder="Optional"
                defaultValue={editingStop?.address ?? ''}
              />
            </label>
            <label>
              Latitude
              <input
                name="latitude"
                type="number"
                step="0.0000001"
                min={-90}
                max={90}
                required
                placeholder="28.6139"
                defaultValue={editingStop?.latitude ?? ''}
              />
            </label>
            <label>
              Longitude
              <input
                name="longitude"
                type="number"
                step="0.0000001"
                min={-180}
                max={180}
                required
                placeholder="77.2090"
                defaultValue={editingStop?.longitude ?? ''}
              />
            </label>
            <label className="checkbox-field">
              <input name="active" type="checkbox" defaultChecked={editingStop?.active ?? true} />
              Active
            </label>
            <div className="fleet-form-actions">
              <button className="primary-button" type="submit" disabled={saving}>
                {editingStop ? 'Save stop' : 'Add stop'}
              </button>
              {editingStop && (
                <button className="secondary-button" type="button" onClick={() => setEditingStop(null)}>
                  Cancel edit
                </button>
              )}
            </div>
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
                isEditing={editingStop?.id === stop.id}
                confirmText={`Delete stop ${stop.code} · ${stop.name} and any routes using it as origin or destination?`}
                onEdit={() => {
                  setConfirmKey(null);
                  setEditingStop(stop);
                }}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(
                  `stop:${stop.id}`,
                  () => deleteStop(stop.id),
                  'Stop deleted',
                  () => {
                    if (editingStop?.id === stop.id) {
                      setEditingStop(null);
                    }
                  },
                )}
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
            key={editingRoute?.id ?? 'new-route'}
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const distance = Number(field(data, 'distanceKm'));
              const originStopId = field(data, 'originStopId');
              const destinationStopId = field(data, 'destinationStopId');

              let routeStops = [
                { stopId: originStopId, distanceFromOriginKm: 0, dwellSeconds: 60 },
                { stopId: destinationStopId, distanceFromOriginKm: distance, dwellSeconds: 60 },
              ];
              if (
                editingRoute
                && editingRoute.stops.length > 2
                && originStopId === editingRoute.originStopId
                && destinationStopId === editingRoute.destinationStopId
              ) {
                routeStops = editingRoute.stops.map((stop, index) => ({
                  stopId: stop.stopId,
                  distanceFromOriginKm:
                    index === 0
                      ? 0
                      : index === editingRoute.stops.length - 1
                        ? distance
                        : Math.min(stop.distanceFromOriginKm, distance),
                  dwellSeconds: stop.dwellSeconds,
                }));
              }

              const payload = {
                code: field(data, 'code'),
                name: field(data, 'name'),
                distanceKm: distance,
                active: data.get('active') === 'on',
                stops: routeStops,
              };
              if (editingRoute) {
                void submit(
                  form,
                  () => updateRoute(editingRoute.id, payload),
                  'Route updated',
                  () => setEditingRoute(null),
                );
                return;
              }
              void submit(form, () => createRoute(payload), 'Route created');
            }}
          >
            <h3>{editingRoute ? 'Edit route' : 'Add a route'}</h3>
            {stops.length < 2 && <p className="form-hint">Create at least two stops first.</p>}
            <label>
              Code
              <input
                name="code"
                required
                maxLength={40}
                placeholder="RT-001"
                defaultValue={editingRoute?.code ?? ''}
              />
            </label>
            <label>
              Name
              <input
                name="name"
                required
                maxLength={200}
                placeholder="Central to Airport"
                defaultValue={editingRoute?.name ?? ''}
              />
            </label>
            <label>
              Distance (km)
              <input
                name="distanceKm"
                type="number"
                step="0.1"
                min={0}
                required
                placeholder="12.5"
                defaultValue={editingRoute?.distanceKm ?? ''}
              />
            </label>
            <label>
              Origin
              <select name="originStopId" required defaultValue={editingRoute?.originStopId ?? ''}>
                <option value="" disabled>Select origin</option>
                {stops.map((stop) => <option key={stop.id} value={stop.id}>{stop.code} · {stop.name}</option>)}
              </select>
            </label>
            <label>
              Destination
              <select name="destinationStopId" required defaultValue={editingRoute?.destinationStopId ?? ''}>
                <option value="" disabled>Select destination</option>
                {stops.map((stop) => <option key={stop.id} value={stop.id}>{stop.code} · {stop.name}</option>)}
              </select>
            </label>
            <label className="checkbox-field">
              <input name="active" type="checkbox" defaultChecked={editingRoute?.active ?? true} />
              Active
            </label>
            <div className="fleet-form-actions">
              <button className="primary-button" type="submit" disabled={saving || stops.length < 2}>
                {editingRoute ? 'Save route' : 'Add route'}
              </button>
              {editingRoute && (
                <button className="secondary-button" type="button" onClick={() => setEditingRoute(null)}>
                  Cancel edit
                </button>
              )}
            </div>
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
                isEditing={editingRoute?.id === route.id}
                confirmText={`Delete route ${routeLabel(route)} and its schedules and trips?`}
                onEdit={() => {
                  setConfirmKey(null);
                  setEditingRoute(route);
                }}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(
                  `route:${route.id}`,
                  () => deleteRoute(route.id),
                  'Route deleted',
                  () => {
                    if (editingRoute?.id === route.id) {
                      setEditingRoute(null);
                    }
                  },
                )}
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
            key={editingDriver?.id ?? 'new-driver'}
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const dateOfBirth = field(data, 'dateOfBirth');
              if (!isIsoDateInBounds(dateOfBirth, birthBounds.min, birthBounds.max)) {
                setError(
                  dateOfBirth > birthBounds.max
                    ? 'Driver must be at least 21 years old'
                    : 'Driver birth date cannot be more than 100 years ago',
                );
                return;
              }
              const joiningDate = field(data, 'joiningDate');
              if (!isIsoDateInBounds(joiningDate, joiningBounds.min, joiningBounds.max)) {
                setError('Joining date must be between 01/01/1950 and 1 year from today');
                return;
              }
              const password = field(data, 'password');
              if (editingDriver) {
                void submit(
                  form,
                  () => updateDriver(editingDriver.id, {
                    email: field(data, 'email'),
                    ...(password ? { password } : {}),
                    fullName: field(data, 'fullName'),
                    phone: field(data, 'phone'),
                    licenseNumber: field(data, 'licenseNumber'),
                    dateOfBirth,
                    joiningDate,
                    status: field(data, 'status') || editingDriver.status,
                  }),
                  'Driver updated',
                  () => setEditingDriver(null),
                );
                return;
              }
              void submit(form, () => createDriver({
                email: field(data, 'email'),
                password,
                fullName: field(data, 'fullName'),
                phone: field(data, 'phone'),
                licenseNumber: field(data, 'licenseNumber'),
                dateOfBirth,
                joiningDate,
              }), 'Driver account created');
            }}
          >
            <h3>{editingDriver ? 'Edit driver' : 'Add a driver'}</h3>
            <label>
              Email
              <input
                name="email"
                type="email"
                required
                maxLength={320}
                defaultValue={editingDriver?.email ?? ''}
              />
            </label>
            <label>
              {editingDriver ? 'New password (optional)' : 'Password'}
              <input
                name="password"
                type="password"
                required={!editingDriver}
                minLength={10}
                maxLength={100}
                placeholder={editingDriver ? 'Leave blank to keep current' : ''}
              />
            </label>
            <label>
              Full name
              <input
                name="fullName"
                required
                maxLength={150}
                defaultValue={editingDriver?.fullName ?? ''}
              />
            </label>
            <label>
              Phone
              <input
                name="phone"
                maxLength={20}
                defaultValue={editingDriver?.phone ?? ''}
              />
            </label>
            <label>
              License
              <input
                name="licenseNumber"
                required
                maxLength={80}
                defaultValue={editingDriver?.licenseNumber ?? ''}
              />
            </label>
            <label>
              Birth date (min age 21)
              <input
                name="dateOfBirth"
                type="date"
                min={birthBounds.min}
                max={birthBounds.max}
                required
                defaultValue={editingDriver?.dateOfBirth ?? ''}
              />
            </label>
            <label>
              Joining date
              <input
                name="joiningDate"
                type="date"
                min={joiningBounds.min}
                max={joiningBounds.max}
                required
                defaultValue={editingDriver?.joiningDate ?? ''}
              />
            </label>
            {editingDriver && (
              <label>
                Status
                <select name="status" defaultValue={editingDriver.status}>
                  {driverStatuses.map((status) => <option key={status} value={status}>{status}</option>)}
                </select>
              </label>
            )}
            <div className="fleet-form-actions">
              <button className="primary-button" type="submit" disabled={saving}>
                {editingDriver ? 'Save driver' : 'Add driver'}
              </button>
              {editingDriver && (
                <button className="secondary-button" type="button" onClick={() => setEditingDriver(null)}>
                  Cancel edit
                </button>
              )}
            </div>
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
                isEditing={editingDriver?.id === driver.id}
                confirmText={`Delete driver ${driver.fullName} and unassign them from any trips?`}
                onEdit={() => {
                  setConfirmKey(null);
                  setEditingDriver(driver);
                }}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(
                  `driver:${driver.id}`,
                  () => deleteDriver(driver.id),
                  'Driver deleted',
                  () => {
                    if (editingDriver?.id === driver.id) {
                      setEditingDriver(null);
                    }
                  },
                )}
                meta={(
                  <>
                    <span>{driver.joiningDate ? formatDate(driver.joiningDate) : 'No joining date'}</span>
                    <span className={driver.status === 'ACTIVE' ? 'chip chip-on' : 'chip'}>{driver.status}</span>
                  </>
                )}
              >
                <strong>{driver.fullName}</strong>
                <span>
                  {driver.email} · {driver.licenseNumber}
                  {driver.dateOfBirth ? ` · DOB ${formatDate(driver.dateOfBirth)}` : ''}
                </span>
              </FleetCard>
            ))}
          </div>
        </div>
      )}

      {tab === 'schedules' && (
        <div className="fleet-layout">
          <form
            key={editingSchedule?.id ?? 'new-schedule'}
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const payload = {
                routeId: field(data, 'routeId'),
                busId: field(data, 'busId'),
                departureTime: `${field(data, 'departureTime').slice(0, 5)}:00`,
                durationMinutes: Number(field(data, 'durationMinutes')),
                daysOfWeek: editingSchedule?.daysOfWeek ?? [0, 1, 2, 3, 4, 5, 6],
                fareAmount: Number(field(data, 'fareAmount')),
                currency: field(data, 'currency'),
                seatLayoutCode: field(data, 'seatLayoutCode'),
                active: data.get('active') === 'on',
              };
              if (editingSchedule) {
                void submit(
                  form,
                  () => updateSchedule(editingSchedule.id, payload),
                  'Schedule updated',
                  () => setEditingSchedule(null),
                );
                return;
              }
              void submit(form, () => createSchedule(payload), 'Schedule created');
            }}
          >
            <h3>{editingSchedule ? 'Edit schedule' : 'Add a schedule'}</h3>
            <label>
              Route
              <select name="routeId" required defaultValue={editingSchedule?.routeId ?? ''}>
                <option value="" disabled>Select route</option>
                {routes.map((route) => <option key={route.id} value={route.id}>{routeLabel(route)}</option>)}
              </select>
            </label>
            <label>
              Bus
              <select name="busId" required defaultValue={editingSchedule?.busId ?? ''}>
                <option value="" disabled>Select bus</option>
                {buses.map((bus) => <option key={bus.id} value={bus.id}>{bus.registrationNumber}</option>)}
              </select>
            </label>
            <label>
              Departure
              <input
                name="departureTime"
                type="time"
                required
                defaultValue={editingSchedule ? editingSchedule.departureTime.slice(0, 5) : '08:30'}
              />
            </label>
            <label>
              Duration (min)
              <input
                name="durationMinutes"
                type="number"
                min={1}
                defaultValue={editingSchedule?.durationMinutes ?? 90}
                required
              />
            </label>
            <label>
              Fare
              <input
                name="fareAmount"
                type="number"
                step="0.01"
                min={0}
                defaultValue={editingSchedule?.fareAmount ?? 25}
                required
              />
            </label>
            <label>
              Currency
              <input
                name="currency"
                defaultValue={editingSchedule?.currency ?? 'INR'}
                minLength={3}
                maxLength={3}
                required
              />
            </label>
            <label>
              Seat layout
              <input
                name="seatLayoutCode"
                maxLength={40}
                defaultValue={editingSchedule?.seatLayoutCode ?? 'STANDARD'}
              />
            </label>
            <label className="checkbox-field">
              <input name="active" type="checkbox" defaultChecked={editingSchedule?.active ?? true} />
              Active
            </label>
            <div className="fleet-form-actions">
              <button className="primary-button" type="submit" disabled={saving || routes.length === 0 || buses.length === 0}>
                {editingSchedule ? 'Save schedule' : 'Add schedule'}
              </button>
              {editingSchedule && (
                <button className="secondary-button" type="button" onClick={() => setEditingSchedule(null)}>
                  Cancel edit
                </button>
              )}
            </div>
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
                isEditing={editingSchedule?.id === schedule.id}
                confirmText={`Delete schedule ${scheduleLabel(schedule, routes)}? Existing trips will remain unlinked.`}
                onEdit={() => {
                  setConfirmKey(null);
                  setEditingSchedule(schedule);
                }}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(
                  `schedule:${schedule.id}`,
                  () => deleteSchedule(schedule.id),
                  'Schedule deleted',
                  () => {
                    if (editingSchedule?.id === schedule.id) {
                      setEditingSchedule(null);
                    }
                  },
                )}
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
            key={editingTrip?.id ?? 'new-trip'}
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const serviceDate = field(data, 'serviceDate');
              if (
                (!editingTrip || serviceDate !== editingTrip.serviceDate)
                && !isIsoDateInBounds(serviceDate, serviceBounds.min, serviceBounds.max)
              ) {
                setError('Service date cannot be in the past (must be between today and 2 years ahead)');
                return;
              }
              const basePayload = {
                scheduleId: field(data, 'scheduleId'),
                serviceDate,
                driverId: field(data, 'driverId') || null,
              };
              if (editingTrip) {
                void submit(
                  form,
                  () => updateTrip(editingTrip.id, {
                    ...basePayload,
                    status: field(data, 'status') || editingTrip.status,
                  }),
                  'Trip updated',
                  () => setEditingTrip(null),
                );
                return;
              }
              void submit(form, () => createTrip(basePayload), 'Trip created with seat inventory');
            }}
          >
            <h3>{editingTrip ? 'Edit trip' : 'Create a trip'}</h3>
            <label>
              Schedule
              <select name="scheduleId" required defaultValue={editingTrip?.scheduleId ?? ''}>
                <option value="" disabled>Select schedule</option>
                {schedules.map((schedule) => (
                  <option key={schedule.id} value={schedule.id}>{scheduleLabel(schedule, routes)}</option>
                ))}
              </select>
            </label>
            <label>
              Service date
              <input
                name="serviceDate"
                type="date"
                min={editingTrip && editingTrip.serviceDate < serviceBounds.min
                  ? editingTrip.serviceDate
                  : serviceBounds.min}
                max={serviceBounds.max}
                required
                defaultValue={editingTrip?.serviceDate ?? ''}
              />
            </label>
            <label>
              Driver
              <select name="driverId" defaultValue={editingTrip?.driverId ?? ''}>
                <option value="">Unassigned</option>
                {drivers.map((driver) => <option key={driver.id} value={driver.id}>{driver.fullName}</option>)}
              </select>
            </label>
            {editingTrip && (
              <label>
                Status
                <select name="status" defaultValue={editingTrip.status}>
                  {tripStatuses.map((status) => <option key={status} value={status}>{status}</option>)}
                </select>
              </label>
            )}
            <div className="fleet-form-actions">
              <button className="primary-button" type="submit" disabled={saving || schedules.length === 0}>
                {editingTrip ? 'Save trip' : 'Create trip'}
              </button>
              {editingTrip && (
                <button className="secondary-button" type="button" onClick={() => setEditingTrip(null)}>
                  Cancel edit
                </button>
              )}
            </div>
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
                isEditing={editingTrip?.id === trip.id}
                confirmText={`Delete trip on ${formatDate(trip.serviceDate)} and all its seats, bookings, and tracking data?`}
                onEdit={() => {
                  setConfirmKey(null);
                  setEditingTrip(trip);
                }}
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
                    if (editingTrip?.id === trip.id) {
                      setEditingTrip(null);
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
                <strong>{formatDate(trip.serviceDate)} · {trip.status}</strong>
                <span>{trip.seatCount} seats · GPS {trip.gpsStatus}</span>
              </FleetCard>
            ))}

            {seats && (
              <div className="seat-panel">
                <div className="seat-panel-head">
                  <strong>Seat inventory</strong>
                  <span>{seatTripId?.slice(0, 8)}</span>
                </div>
                <BusSeatMap seats={seats} mode="readonly" />
              </div>
            )}
          </div>
        </div>
      )}

      {tab === 'disruptions' && (
        <div className="fleet-layout">
          <form
            key={editingDisruption?.id ?? 'new-disruption'}
            className="fleet-form"
            onSubmit={(event) => {
              event.preventDefault();
              const form = event.currentTarget;
              const data = new FormData(form);
              const tripId = disruptionScope === 'trip' ? field(data, 'tripId') : null;
              const routeId = disruptionScope === 'route' ? field(data, 'routeId') : null;
              const payload = {
                tripId,
                routeId,
                type: field(data, 'type') as DisruptionType,
                severity: field(data, 'severity') as DisruptionSeverity,
                description: field(data, 'description') || undefined,
              };
              if (editingDisruption) {
                void submit(
                  form,
                  () => updateDisruption(editingDisruption.id, payload),
                  'Disruption updated',
                  () => setEditingDisruption(null),
                );
                return;
              }
              void submit(form, () => createDisruption(payload), 'Disruption reported and notifications sent');
            }}
          >
            <h3>{editingDisruption ? 'Edit disruption' : 'Report a disruption'}</h3>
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
                <select name="tripId" required defaultValue={editingDisruption?.tripId ?? ''}>
                  <option value="" disabled>Select trip</option>
                  {trips.map((trip) => (
                    <option key={trip.id} value={trip.id}>
                      {formatDate(trip.serviceDate)} · {trip.status} · {trip.id.slice(0, 8)}
                    </option>
                  ))}
                </select>
              </label>
            ) : (
              <label>
                Route
                <select name="routeId" required defaultValue={editingDisruption?.routeId ?? ''}>
                  <option value="" disabled>Select route</option>
                  {routes.map((route) => (
                    <option key={route.id} value={route.id}>{routeLabel(route)}</option>
                  ))}
                </select>
              </label>
            )}
            <label>
              Type
              <select name="type" defaultValue={editingDisruption?.type ?? 'DELAY'}>
                {disruptionTypes.map((type) => (
                  <option key={type} value={type}>{type.replaceAll('_', ' ')}</option>
                ))}
              </select>
            </label>
            <label>
              Severity
              <select name="severity" defaultValue={editingDisruption?.severity ?? 'MEDIUM'}>
                {disruptionSeverities.map((severity) => (
                  <option key={severity} value={severity}>{severity}</option>
                ))}
              </select>
            </label>
            <label>
              Description
              <textarea
                name="description"
                rows={3}
                maxLength={2000}
                placeholder="What should passengers know?"
                defaultValue={editingDisruption?.description ?? ''}
              />
            </label>
            <div className="fleet-form-actions">
              <button
                className="primary-button"
                type="submit"
                disabled={saving || (disruptionScope === 'trip' ? trips.length === 0 : routes.length === 0)}
              >
                {editingDisruption ? 'Save disruption' : 'Report disruption'}
              </button>
              {editingDisruption && (
                <button className="secondary-button" type="button" onClick={() => setEditingDisruption(null)}>
                  Cancel edit
                </button>
              )}
            </div>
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
                isEditing={editingDisruption?.id === disruption.id}
                confirmText={`Permanently delete this ${disruption.type.replaceAll('_', ' ')} disruption?`}
                onEdit={() => {
                  setConfirmKey(null);
                  setDisruptionScope(disruption.tripId ? 'trip' : 'route');
                  setEditingDisruption(disruption);
                }}
                onToggleConfirm={setConfirmKey}
                onConfirmDelete={() => void removeItem(
                  `disruption:${disruption.id}`,
                  () => deleteDisruption(disruption.id),
                  'Disruption deleted',
                  () => {
                    if (editingDisruption?.id === disruption.id) {
                      setEditingDisruption(null);
                    }
                  },
                )}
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
