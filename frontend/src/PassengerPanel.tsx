import { useCallback, useEffect, useState, type FormEvent } from 'react';
import BusSeatMap from './BusSeatMap';
import RouteMap, { type MapStop, type MapVehicle } from './RouteMap';
import TicketQr from './TicketQr';
import {
  cancelBooking,
  cancelReminder,
  createBooking,
  createReminder,
  fetchActiveDisruptions,
  fetchBooking,
  fetchPassengerTripSeats,
  fetchReminders,
  fetchRouteDetail,
  fetchTripEta,
  refundBooking,
  sandboxConfirm,
  searchStops,
  searchTrips,
  startCheckout,
  type Booking,
  type Disruption,
  type Reminder,
  type RouteDetail,
  type Seat,
  type StopSummary,
  type TripEta,
  type TripSearchResult,
} from './api';
import {
  formatDateTime,
  formatTime,
  isIsoDateInBounds,
  localDateInput,
  searchDateBounds,
} from './dates';

const DAY_LABELS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

function formatDelay(seconds: number | null): string {
  if (seconds === null) {
    return 'ETA unavailable';
  }
  const minutes = Math.max(1, Math.round(Math.abs(seconds) / 60));
  return seconds <= 0 ? `${minutes} min early` : `${minutes} min late`;
}

function formatDays(days: number[]): string {
  if (days.length === 7) {
    return 'Daily';
  }
  return days.map((day) => DAY_LABELS[day] ?? day).join(' ');
}

function formatMoney(amount: number | null, currency: string | null): string {
  if (amount === null) {
    return 'Fare TBA';
  }
  return `${amount.toFixed(2)} ${currency ?? ''}`.trim();
}

interface PassengerPanelProps {
  signedIn?: boolean;
  onRequireAuth?: (reason: string) => void;
}

export default function PassengerPanel({
  signedIn = true,
  onRequireAuth,
}: PassengerPanelProps) {
  const [stops, setStops] = useState<StopSummary[]>([]);
  const [originId, setOriginId] = useState('');
  const [destinationId, setDestinationId] = useState('');
  const [date, setDate] = useState(localDateInput());
  const [results, setResults] = useState<TripSearchResult[]>([]);
  const [selectedTripId, setSelectedTripId] = useState<string | null>(null);
  const [detail, setDetail] = useState<RouteDetail | null>(null);
  const [eta, setEta] = useState<TripEta | null>(null);
  const [loading, setLoading] = useState(true);
  const [searching, setSearching] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [activeResult, setActiveResult] = useState<TripSearchResult | null>(null);
  const [seats, setSeats] = useState<Seat[]>([]);
  const [seatsLoading, setSeatsLoading] = useState(false);
  const [passengerCount, setPassengerCount] = useState(1);
  const [selectedSeats, setSelectedSeats] = useState<string[]>([]);
  const [booking, setBooking] = useState<Booking | null>(null);
  const [bookingBusy, setBookingBusy] = useState(false);
  const [disruptions, setDisruptions] = useState<Disruption[]>([]);
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [reminderMinutes, setReminderMinutes] = useState(10);
  const [reminderBusy, setReminderBusy] = useState(false);

  const loadStops = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await searchStops('');
      setStops(data);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load stops');
    } finally {
      setLoading(false);
    }
  }, []);

  const loadExtras = useCallback(async () => {
    try {
      const [activeDisruptions, activeReminders] = await Promise.all([
        fetchActiveDisruptions(),
        signedIn ? fetchReminders() : Promise.resolve([] as Reminder[]),
      ]);
      setDisruptions(activeDisruptions);
      setReminders(activeReminders);
    } catch {
      // Notifications are optional; keep the search experience usable.
    }
  }, [signedIn]);

  useEffect(() => {
    void loadStops();
  }, [loadStops]);

  useEffect(() => {
    void loadExtras();
    if (!signedIn) {
      setReminders([]);
      setBooking(null);
    }
  }, [loadExtras, signedIn]);

  const dateBounds = searchDateBounds();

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
    if (!isIsoDateInBounds(date, dateBounds.min, dateBounds.max)) {
      setError('Travel date cannot be in the past (must be between today and 2 years ahead)');
      return;
    }

    setSearching(true);
    setError(null);
    setNotice(null);
    setDetail(null);
    setEta(null);
    setSelectedTripId(null);
    setActiveResult(null);
    setSeats([]);
    setSelectedSeats([]);
    setPassengerCount(1);
    setBooking(null);
    try {
      const data = await searchTrips(originId, destinationId, date);
      setResults(data);
      if (data.length === 0) {
        setNotice('No scheduled trips found for these stops and date.');
      }
    } catch (caught) {
      setResults([]);
      setError(caught instanceof Error ? caught.message : 'Search failed');
    } finally {
      setSearching(false);
    }
  }

  async function openRoute(result: TripSearchResult) {
    setSelectedTripId(result.tripId);
    setActiveResult(result);
    setBooking(null);
    setSelectedSeats([]);
    setPassengerCount(1);
    setError(null);
    setNotice(null);
    try {
      const [routeDetail, tripEta, tripSeats] = await Promise.all([
        fetchRouteDetail(result.routeId),
        result.etaAvailable
          ? fetchTripEta(result.tripId, result.destination.stopId)
          : Promise.resolve(null),
        result.hasReservedSeats
          ? fetchPassengerTripSeats(result.tripId)
          : Promise.resolve([] as Seat[]),
      ]);
      setDetail(routeDetail);
      setEta(tripEta);
      setSeats(tripSeats);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load route detail');
    }
  }

  async function refreshSeats(tripId: string) {
    setSeatsLoading(true);
    try {
      setSeats(await fetchPassengerTripSeats(tripId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load seats');
    } finally {
      setSeatsLoading(false);
    }
  }

  function changePassengerCount(value: number) {
    setPassengerCount(value);
    setSelectedSeats((current) => current.slice(0, value));
  }

  function toggleSeat(seatNumber: string) {
    setSelectedSeats((current) => {
      if (current.includes(seatNumber)) {
        return current.filter((seat) => seat !== seatNumber);
      }
      if (current.length >= passengerCount) {
        return [...current.slice(1), seatNumber];
      }
      return [...current, seatNumber];
    });
  }

  async function handleBook() {
    if (!activeResult) {
      return;
    }
    if (activeResult.serviceDate < localDateInput()) {
      setError('Trips on past dates cannot be booked');
      return;
    }
    if (activeResult.hasReservedSeats && selectedSeats.length !== passengerCount) {
      setError(`Select ${passengerCount} seat${passengerCount === 1 ? '' : 's'} before booking`);
      return;
    }
    if (!signedIn) {
      onRequireAuth?.('Sign in or create an account to reserve your seats and get your QR boarding pass.');
      return;
    }

    setBookingBusy(true);
    setError(null);
    setNotice(null);
    try {
      const created = await createBooking({
        tripId: activeResult.tripId,
        boardingStopId: activeResult.origin.stopId,
        alightingStopId: activeResult.destination.stopId,
        passengerCount,
        seatNumbers: activeResult.hasReservedSeats ? selectedSeats : [],
      });
      setBooking(created);
      setNotice(`Booking ${created.reference} created. Confirm before the seat lock expires.`);
      if (activeResult.hasReservedSeats) {
        await refreshSeats(activeResult.tripId);
      }
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not create booking');
    } finally {
      setBookingBusy(false);
    }
  }

  async function handlePay() {
    if (!booking || !activeResult) {
      return;
    }
    setBookingBusy(true);
    setError(null);
    try {
      const checkout = await startCheckout(booking.bookingId);
      await sandboxConfirm(checkout.paymentId, 'SUCCEEDED');
      const confirmed = await fetchBooking(booking.bookingId);
      setBooking(confirmed);
      setNotice(`Payment received. Booking ${confirmed.reference} confirmed with your QR ticket.`);
      if (activeResult.hasReservedSeats) {
        await refreshSeats(activeResult.tripId);
      }
      await loadExtras();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not complete payment');
    } finally {
      setBookingBusy(false);
    }
  }

  async function handleCreateReminder() {
    if (!activeResult) {
      return;
    }
    if (!signedIn) {
      onRequireAuth?.('Sign in to save arrival reminders for this trip.');
      return;
    }
    setReminderBusy(true);
    setError(null);
    try {
      const created = await createReminder({
        tripId: activeResult.tripId,
        stopId: activeResult.destination.stopId,
        minutesBefore: reminderMinutes,
      });
      setReminders((current) => [created, ...current]);
      setNotice(`Reminder set for ${reminderMinutes} minutes before arrival.`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not create reminder');
    } finally {
      setReminderBusy(false);
    }
  }

  async function handleCancelReminder(reminderId: string) {
    setReminderBusy(true);
    setError(null);
    try {
      const cancelled = await cancelReminder(reminderId);
      setReminders((current) => current.map((item) => (item.id === cancelled.id ? cancelled : item)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not cancel reminder');
    } finally {
      setReminderBusy(false);
    }
  }

  async function handleCancelBooking() {
    if (!booking || !activeResult) {
      return;
    }
    setBookingBusy(true);
    setError(null);
    try {
      if (booking.status === 'CONFIRMED') {
        await refundBooking(booking.bookingId, 'Passenger cancelled');
        const updated = await fetchBooking(booking.bookingId);
        setBooking(updated);
        setNotice(`Booking ${updated.reference} cancelled and payment refunded.`);
      } else {
        const cancelled = await cancelBooking(booking.bookingId);
        setBooking(cancelled);
        setNotice(`Booking ${cancelled.reference} cancelled. Seats were released.`);
      }
      if (activeResult.hasReservedSeats) {
        await refreshSeats(activeResult.tripId);
      }
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not cancel booking');
    } finally {
      setBookingBusy(false);
    }
  }

  const mapStops: MapStop[] = detail
    ? detail.stops.map((stop) => ({
        id: stop.stopId,
        code: stop.code,
        name: stop.name,
        latitude: stop.latitude,
        longitude: stop.longitude,
      }))
    : [];
  const mapVehicles: MapVehicle[] = detail
    ? detail.liveVehicles.map((vehicle) => ({
        id: vehicle.tripId,
        label: vehicle.busRegistration ?? 'Bus',
        latitude: vehicle.latitude,
        longitude: vehicle.longitude,
        stale: vehicle.gpsStatus !== 'LIVE',
      }))
    : [];
  const totalFare = activeResult && activeResult.fareAmount !== null
    ? activeResult.fareAmount * passengerCount
    : null;
  const isPastTrip = Boolean(activeResult && activeResult.serviceDate < localDateInput());
  const bookingOpen = !booking
    || booking.status === 'CANCELLED'
    || booking.status === 'EXPIRED';

  return (
    <section className="panel passenger-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Trip search</p>
          <h2>Find a bus</h2>
          <p className="panel-subtitle">
            Compare departure times, live arrival estimates, and seat availability between stops.
          </p>
        </div>
        <button
          type="button"
          className="secondary-button small"
          onClick={() => void loadStops()}
          disabled={loading}
        >
          {loading ? 'Loading stops' : 'Reload stops'}
        </button>
      </div>

      <form className="search-form search-form-swap" onSubmit={(event) => void handleSearch(event)}>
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
          <input
            type="date"
            min={dateBounds.min}
            max={dateBounds.max}
            value={date}
            onChange={(event) => setDate(event.target.value)}
            required
          />
        </label>
        <button type="submit" className="primary-button" disabled={searching || loading}>
          {searching ? 'Searching' : 'Search trips'}
        </button>
      </form>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}

      {disruptions.length > 0 && (
        <div className="notice notice-error inline">
          <div>
            <strong>Active service disruptions</strong>
            <ul>
              {disruptions.map((disruption) => (
                <li key={disruption.id}>
                  {disruption.severity} {disruption.type.replaceAll('_', ' ')} —{' '}
                  {disruption.description ?? 'Check with the operator for details.'}
                </li>
              ))}
            </ul>
          </div>
        </div>
      )}

      {reminders.length > 0 && (
        <div className="booking-card">
          <div className="booking-card-head">
            <div>
              <h4>Your arrival reminders</h4>
              <span>In-app alerts before your bus reaches the stop.</span>
            </div>
          </div>
          <ul className="route-schedule-list">
            {reminders.map((reminder) => (
              <li key={reminder.id}>
                <strong>
                  {reminder.stopName ?? 'Stop'} · {reminder.minutesBefore} min before
                </strong>
                <span>
                  {reminder.status} ·{' '}
                  {reminder.estimatedArrival
                    ? `ETA ${formatDateTime(reminder.estimatedArrival)}`
                    : 'ETA unavailable'}
                </span>
                {reminder.status === 'ACTIVE' && (
                  <button
                    type="button"
                    className="secondary-button small"
                    disabled={reminderBusy}
                    onClick={() => void handleCancelReminder(reminder.id)}
                  >
                    Cancel
                  </button>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}

      {results.length > 0 && (
        <div className="search-results">
          {results.map((result) => (
            <article
              key={result.tripId}
              className={`search-result ${selectedTripId === result.tripId ? 'active' : ''}`}
            >
              <div className="search-result-main">
                <strong>{result.routeCode} · {result.routeName}</strong>
                <span>{result.operatorName ?? 'Operator'} · {result.busRegistration ?? 'Unassigned bus'}</span>
                <span>
                  {result.origin.code} → {result.destination.code} · {result.distanceKm} km ·{' '}
                  {result.availableSeats} seats available
                </span>
              </div>
              <div className="search-result-times">
                <div>
                  <small>Scheduled</small>
                  <span>{formatTime(result.scheduledDepartureAtOrigin)} → {formatTime(result.scheduledArrivalAtDestination)}</span>
                </div>
                <div>
                  <small>Estimated</small>
                  <span>
                    {result.etaAvailable
                      ? `${formatTime(result.estimatedDepartureAtOrigin)} → ${formatTime(result.estimatedArrivalAtDestination)}`
                      : 'Waiting for GPS'}
                  </span>
                </div>
                <div className="search-result-meta">
                  <span className={`chip ${result.etaAvailable ? 'chip-on' : ''}`}>
                    {result.etaAvailable ? `ETA ${result.etaConfidence}` : 'NO ETA'}
                  </span>
                  {result.etaAvailable && <span>{formatDelay(result.delaySeconds)}</span>}
                  <span>{result.fareAmount === null ? 'Fare TBA' : `${result.fareAmount} ${result.currency ?? ''}`}</span>
                </div>
              </div>
              <button
                type="button"
                className="secondary-button small"
                onClick={() => void openRoute(result)}
              >
                View route
              </button>
            </article>
          ))}
        </div>
      )}

      {detail && (
        <div className="route-detail">
          <div className="route-detail-head">
            <div>
              <h3>{detail.code} · {detail.name}</h3>
              <span>{detail.operatorName ?? 'Operator'} · {detail.distanceKm} km · {detail.stops.length} stops</span>
            </div>
            {eta && (
              <div className="eta-card">
                <strong>{formatTime(eta.estimatedArrival)}</strong>
                <span>Estimated arrival at {eta.destinationStopName ?? 'destination'}</span>
                <span>Scheduled {formatDateTime(eta.scheduledArrival)} · {formatDelay(eta.delaySeconds)}</span>
                <span>
                  {eta.distanceRemainingKm !== null ? `${eta.distanceRemainingKm} km away` : 'En route'}
                  {eta.effectiveSpeedKmh !== null ? ` · ~${eta.effectiveSpeedKmh} km/h` : ''}
                </span>
              </div>
            )}
          </div>

          <RouteMap stops={mapStops} vehicles={mapVehicles} />

          {activeResult && (
            <div className="booking-card">
              <div className="booking-card-head">
                <div>
                  <h4>Book this trip</h4>
                  <span>
                    {activeResult.origin.code} → {activeResult.destination.code} ·{' '}
                    {formatMoney(activeResult.fareAmount, activeResult.currency)} per passenger
                  </span>
                </div>
                <span className={`chip ${activeResult.hasReservedSeats ? 'chip-on' : ''}`}>
                  {activeResult.hasReservedSeats ? 'Reserved seats' : 'General seating'}
                </span>
              </div>

              {bookingOpen || !booking ? (
                <>
                  <div className="booking-controls">
                    <label>
                      Passengers
                      <select
                        value={passengerCount}
                        onChange={(event) => changePassengerCount(Number(event.target.value))}
                      >
                        {[1, 2, 3, 4, 5, 6].map((count) => (
                          <option key={count} value={count}>{count}</option>
                        ))}
                      </select>
                    </label>
                    <div className="booking-fare">
                      <small>Total fare</small>
                      <strong>{formatMoney(totalFare, activeResult.currency)}</strong>
                    </div>
                    <button
                      type="button"
                      className="primary-button"
                      disabled={bookingBusy || isPastTrip}
                      onClick={() => void handleBook()}
                    >
                      {bookingBusy ? 'Booking' : isPastTrip ? 'Past date' : 'Create booking'}
                    </button>
                  </div>
                  {isPastTrip && (
                    <p className="form-hint">Trips on past dates cannot be booked.</p>
                  )}

                  {activeResult.hasReservedSeats && (
                    <div className="seat-picker">
                      <div className="seat-picker-head">
                        <span>
                          Select {passengerCount} seat{passengerCount === 1 ? '' : 's'} ·{' '}
                          {selectedSeats.length} selected
                        </span>
                        <span className="seat-legend">
                          <i className="seat-legend-dot available" /> Available
                          <i className="seat-legend-dot selected" /> Selected
                          <i className="seat-legend-dot unavailable" /> Taken
                        </span>
                      </div>
                      {seatsLoading && <span className="empty-state">Loading seats…</span>}
                      <BusSeatMap
                        seats={seats}
                        mode="select"
                        selectedSeats={selectedSeats}
                        onToggleSeat={toggleSeat}
                      />
                    </div>
                  )}
                </>
              ) : (
                <div className="booking-summary">
                  <div className="booking-summary-head">
                    <div>
                      <strong>{booking.reference}</strong>
                      <span>
                        {booking.routeCode ?? 'Route'} · {booking.passengerCount} passenger
                        {booking.passengerCount === 1 ? '' : 's'} ·{' '}
                        {booking.seats.length > 0
                          ? `Seats ${booking.seats.map((seat) => seat.seatNumber).join(', ')}`
                          : 'General seating'}
                      </span>
                    </div>
                    <span className={`chip ${booking.status === 'CONFIRMED' ? 'chip-on' : ''}`}>
                      {booking.status === 'PENDING_PAYMENT'
                        ? 'Awaiting payment'
                        : booking.status === 'CONFIRMED'
                          ? 'Confirmed'
                          : booking.status.replace('_', ' ')}
                    </span>
                  </div>
                  <div className="booking-summary-meta">
                    <span>Total {formatMoney(booking.fareAmount, booking.currency)}</span>
                    {booking.status === 'PENDING_PAYMENT' && booking.expiresAt && (
                      <span>Seat hold expires {formatDateTime(booking.expiresAt)}</span>
                    )}
                  </div>

                  {booking.status === 'CONFIRMED' && booking.tickets.length > 0 && (() => {
                    const primaryTicket = booking.tickets[0];
                    const seatLabel = booking.tickets.length > 1
                      ? booking.tickets.map((ticket) => ticket.seatNumber).filter(Boolean).join(', ')
                      : primaryTicket.seatNumber ?? booking.seats.map((seat) => seat.seatNumber).join(', ');
                    return (
                      <div className="ticket-list">
                        <div className="ticket-card" key={primaryTicket.ticketId}>
                          {primaryTicket.qrCode
                            ? <TicketQr value={primaryTicket.qrCode} />
                            : <span className="qr-fallback">QR unavailable</span>}
                          <div className="ticket-meta">
                            <strong>{primaryTicket.passengerName}</strong>
                            <span>
                              {seatLabel
                                ? `Seat${seatLabel.includes(',') ? 's' : ''} ${seatLabel}`
                                : `General seating · ${booking.passengerCount} passenger${booking.passengerCount === 1 ? '' : 's'}`}
                            </span>
                            <span>{primaryTicket.status} · expires {formatDateTime(primaryTicket.expiresAt)}</span>
                          </div>
                        </div>
                      </div>
                    );
                  })()}

                  <div className="booking-actions">
                    {booking.status === 'PENDING_PAYMENT' && (
                      <button
                        type="button"
                        className="primary-button"
                        disabled={bookingBusy}
                        onClick={() => void handlePay()}
                      >
                        {bookingBusy ? 'Processing payment…' : 'Confirm & pay'}
                      </button>
                    )}
                    {(booking.status === 'PENDING_PAYMENT' || booking.status === 'CONFIRMED') && (
                      <button
                        type="button"
                        className="secondary-button"
                        disabled={bookingBusy}
                        onClick={() => void handleCancelBooking()}
                      >
                        Cancel booking
                      </button>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}

          {activeResult && (
            <div className="booking-card">
              <div className="booking-card-head">
                <div>
                  <h4>Arrival reminder</h4>
                  <span>
                    Get an in-app alert before your bus reaches {activeResult.destination.code}.
                  </span>
                </div>
              </div>
              <div className="booking-controls">
                <label>
                  Minutes before
                  <select
                    value={reminderMinutes}
                    onChange={(event) => setReminderMinutes(Number(event.target.value))}
                  >
                    {[5, 10, 15, 20, 30, 45, 60].map((minutes) => (
                      <option key={minutes} value={minutes}>{minutes}</option>
                    ))}
                  </select>
                </label>
                <button
                  type="button"
                  className="secondary-button"
                  disabled={reminderBusy}
                  onClick={() => void handleCreateReminder()}
                >
                  {reminderBusy ? 'Saving' : 'Set reminder'}
                </button>
              </div>
            </div>
          )}

          <div className="route-detail-grid">
            <div>
              <h4>Stops</h4>
              <ol className="route-stop-list">
                {detail.stops.map((stop) => (
                  <li key={stop.stopId}>
                    <strong>{stop.stopSequence}. {stop.name ?? 'Stop'}</strong>
                    <span>{stop.code} · {stop.distanceFromOriginKm} km from origin · {stop.dwellSeconds}s dwell</span>
                  </li>
                ))}
              </ol>
            </div>
            <div>
              <h4>Schedules</h4>
              <ul className="route-schedule-list">
                {detail.schedules.length === 0 && <li className="empty-state">No schedules.</li>}
                {detail.schedules.map((schedule) => (
                  <li key={schedule.scheduleId}>
                    <strong>{schedule.departureTime.slice(0, 5)} · {schedule.durationMinutes} min</strong>
                    <span>{formatDays(schedule.daysOfWeek)} · {schedule.fareAmount} {schedule.currency}</span>
                  </li>
                ))}
              </ul>

              <h4>Live vehicles</h4>
              <ul className="route-schedule-list">
                {detail.liveVehicles.length === 0 && <li className="empty-state">No live vehicles right now.</li>}
                {detail.liveVehicles.map((vehicle) => (
                  <li key={vehicle.tripId}>
                    <strong>{vehicle.busRegistration ?? 'Bus'}</strong>
                    <span>
                      {vehicle.gpsStatus} · {vehicle.speedKmh === null ? '—' : `${Number(vehicle.speedKmh).toFixed(0)} km/h`} ·{' '}
                      {formatTime(vehicle.recordedAt)}
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
