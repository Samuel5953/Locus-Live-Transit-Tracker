import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import PassengerPanel from './PassengerPanel';
import {
  createBooking,
  fetchActiveDisruptions,
  fetchBooking,
  fetchBookings,
  fetchPassengerTripSeats,
  fetchReminders,
  fetchRouteDetail,
  fetchTripEta,
  sandboxConfirm,
  searchStops,
  searchTrips,
  startCheckout,
  type Booking,
  type TripSearchResult,
} from './api';

vi.mock('./RouteMap', () => ({
  default: () => <div data-testid="route-map" />,
}));

vi.mock('./TicketQr', () => ({
  default: ({ value }: { value: string }) => <div data-testid="ticket-qr">{value}</div>,
}));

vi.mock('./api', () => ({
  searchStops: vi.fn(),
  searchTrips: vi.fn(),
  fetchRouteDetail: vi.fn(),
  fetchTripEta: vi.fn(),
  fetchPassengerTripSeats: vi.fn(),
  fetchActiveDisruptions: vi.fn(),
  createBooking: vi.fn(),
  startCheckout: vi.fn(),
  sandboxConfirm: vi.fn(),
  fetchBooking: vi.fn(),
  fetchBookings: vi.fn(),
  cancelBooking: vi.fn(),
  refundBooking: vi.fn(),
  fetchReminders: vi.fn(),
  createReminder: vi.fn(),
  cancelReminder: vi.fn(),
}));

const stopsFixture = [
  { id: 'stop-1', code: 'STP-1', name: 'Central', address: 'Downtown', latitude: 28.61, longitude: 77.2 },
  { id: 'stop-2', code: 'STP-2', name: 'Airport', address: 'T3', latitude: 28.55, longitude: 77.1 },
];

const tripFixture: TripSearchResult = {
  tripId: 'trip-1',
  routeId: 'route-1',
  routeCode: 'RT-01',
  routeName: 'Central to Airport',
  operatorName: 'Metro Transit',
  busRegistration: 'DL-01-AB-1234',
  hasReservedSeats: true,
  availableSeats: 4,
  fareAmount: 50,
  currency: 'INR',
  serviceDate: '2026-12-20',
  scheduledDepartureAtOrigin: '2026-12-20T08:30:00Z',
  scheduledArrivalAtDestination: '2026-12-20T10:00:00Z',
  estimatedDepartureAtOrigin: null,
  estimatedArrivalAtDestination: null,
  etaAvailable: false,
  etaConfidence: null,
  delaySeconds: null,
  distanceKm: 12.5,
  status: 'SCHEDULED',
  gpsStatus: 'NO_SIGNAL',
  origin: {
    stopId: 'stop-1',
    code: 'STP-1',
    name: 'Central',
    latitude: 28.61,
    longitude: 77.2,
    stopSequence: 1,
    distanceFromOriginKm: 0,
  },
  destination: {
    stopId: 'stop-2',
    code: 'STP-2',
    name: 'Airport',
    latitude: 28.55,
    longitude: 77.1,
    stopSequence: 2,
    distanceFromOriginKm: 12.5,
  },
};

describe('PassengerPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(searchStops).mockResolvedValue(stopsFixture);
    vi.mocked(searchTrips).mockResolvedValue([tripFixture]);
    vi.mocked(fetchRouteDetail).mockResolvedValue({
      routeId: 'route-1',
      code: 'RT-01',
      name: 'Central to Airport',
      operatorName: 'Metro Transit',
      distanceKm: 12.5,
      active: true,
      stops: [],
      schedules: [],
      liveVehicles: [],
    });
    vi.mocked(fetchTripEta).mockResolvedValue({
      tripId: 'trip-1',
      routeId: 'route-1',
      routeCode: 'RT-01',
      destinationStopId: 'stop-2',
      destinationStopName: 'Airport',
      gpsStatus: 'NO_SIGNAL',
      scheduledArrival: '2026-12-20T10:00:00Z',
      estimatedArrival: null,
      delaySeconds: null,
      distanceRemainingKm: 12.5,
      traveledDistanceKm: 0,
      effectiveSpeedKmh: null,
      confidence: null,
      etaAvailable: false,
      generatedAt: '2026-12-20T08:00:00Z',
    });
    vi.mocked(fetchActiveDisruptions).mockResolvedValue([]);
    vi.mocked(fetchBookings).mockResolvedValue([]);
    vi.mocked(fetchReminders).mockResolvedValue([]);
    vi.mocked(fetchPassengerTripSeats).mockResolvedValue([
      { seatNumber: '1', seatType: 'SEATER', status: 'AVAILABLE' },
      { seatNumber: '2', seatType: 'SEATER', status: 'AVAILABLE' },
      { seatNumber: '3', seatType: 'SEATER', status: 'AVAILABLE' },
      { seatNumber: '4', seatType: 'SEATER', status: 'AVAILABLE' },
    ]);
  });

  afterEach(() => {
    cleanup();
  });

  it('allows changing selected seats directly without deselecting first and shows one QR code per booking', async () => {
    const pendingBooking: Booking = {
      bookingId: 'book-1',
      reference: 'SB-001',
      status: 'PENDING_PAYMENT',
      tripId: 'trip-1',
      routeId: 'route-1',
      routeCode: 'RT-01',
      routeName: 'Central to Airport',
      boardingStopId: 'stop-1',
      boardingStopName: 'Central',
      alightingStopId: 'stop-2',
      alightingStopName: 'Airport',
      passengerCount: 2,
      fareAmount: 100,
      currency: 'INR',
      expiresAt: '2026-12-20T08:25:00Z',
      createdAt: '2026-12-20T08:00:00Z',
      seats: [
        { seatNumber: '2', fareAmount: 50 },
        { seatNumber: '3', fareAmount: 50 },
      ],
      tickets: [],
    };
    vi.mocked(createBooking).mockResolvedValue(pendingBooking);
    vi.mocked(startCheckout).mockResolvedValue({
      paymentId: 'pay-1',
      bookingId: 'book-1',
      provider: 'SANDBOX',
      intentId: 'sbx_1',
      amount: 100,
      currency: 'INR',
      status: 'PENDING',
      bookingExpiresAt: '2026-12-20T08:25:00Z',
    });
    vi.mocked(sandboxConfirm).mockResolvedValue({
      paymentId: 'pay-1',
      bookingId: 'book-1',
      provider: 'SANDBOX',
      intentId: 'sbx_1',
      amount: 100,
      currency: 'INR',
      status: 'SUCCEEDED',
      failureReason: null,
      paidAt: '2026-12-20T08:01:00Z',
      createdAt: '2026-12-20T08:00:00Z',
      refunds: [],
    });

    const confirmedBooking: Booking = {
      ...pendingBooking,
      status: 'CONFIRMED',
      expiresAt: null,
      tickets: [
        {
          ticketId: 't-1',
          passengerName: 'Maya Patel',
          seatNumber: '2, 3',
          qrCode: 'payload.sig-1',
          qrNonce: 'nonce-1',
          status: 'VALID',
          issuedAt: '2026-12-20T08:01:00Z',
          expiresAt: '2026-12-20T16:00:00Z',
        },
      ],
    };
    vi.mocked(fetchBooking).mockResolvedValue(confirmedBooking);
    vi.mocked(fetchBookings).mockResolvedValueOnce([]).mockResolvedValue([confirmedBooking]);

    render(<PassengerPanel signedIn />);

    await screen.findAllByRole('option', { name: 'STP-1 · Central' });
    fireEvent.change(screen.getByLabelText('From'), { target: { value: 'stop-1' } });
    fireEvent.change(screen.getByLabelText('To'), { target: { value: 'stop-2' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search trips' }));

    fireEvent.click(await screen.findByRole('button', { name: 'View route' }));

    const seat1 = await screen.findByRole('button', { name: 'Seat 1 (available)' });
    const seat2 = screen.getByRole('button', { name: 'Seat 2 (available)' });
    const seat3 = screen.getByRole('button', { name: 'Seat 3 (available)' });

    // Single passenger: clicking seat 2 after seat 1 switches directly without deselecting seat 1
    fireEvent.click(seat1);
    expect(seat1).toHaveAttribute('aria-pressed', 'true');
    fireEvent.click(seat2);
    expect(seat1).toHaveAttribute('aria-pressed', 'false');
    expect(seat2).toHaveAttribute('aria-pressed', 'true');

    // Two passengers: selecting seat 1, then seat 3 replaces oldest selection (seat 2) cleanly
    fireEvent.change(screen.getByLabelText('Passengers'), { target: { value: '2' } });
    fireEvent.click(seat1);
    expect(seat2).toHaveAttribute('aria-pressed', 'true');
    expect(seat1).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(seat3);
    expect(seat2).toHaveAttribute('aria-pressed', 'false');
    expect(seat1).toHaveAttribute('aria-pressed', 'true');
    expect(seat3).toHaveAttribute('aria-pressed', 'true');

    // Confirm booking & pay -> displays a single QR code for both seats
    fireEvent.click(screen.getByRole('button', { name: 'Create booking' }));
    await waitFor(() => expect(createBooking).toHaveBeenCalled());

    fireEvent.click(await screen.findByRole('button', { name: 'Confirm & pay' }));
    await waitFor(() => expect(sandboxConfirm).toHaveBeenCalled());

    const qrCodes = await screen.findAllByTestId('ticket-qr');
    expect(qrCodes).toHaveLength(1);
    expect(screen.getByText('Seats 2, 3')).toBeInTheDocument();
  });

  it('prevents searching or booking a bus on a past date', async () => {
    const yesterday = new Date(Date.now() - 86400000).toISOString().slice(0, 10);
    vi.mocked(searchTrips).mockResolvedValue([
      {
        ...tripFixture,
        serviceDate: yesterday,
      },
    ]);

    render(<PassengerPanel signedIn />);

    await screen.findAllByRole('option', { name: 'STP-1 · Central' });
    fireEvent.change(screen.getByLabelText('From'), { target: { value: 'stop-1' } });
    fireEvent.change(screen.getByLabelText('To'), { target: { value: 'stop-2' } });
    fireEvent.change(screen.getByLabelText('Travel date'), { target: { value: yesterday } });
    fireEvent.submit(screen.getByRole('button', { name: 'Search trips' }).closest('form')!);

    expect(await screen.findByText('Travel date cannot be in the past (must be between today and 2 years ahead)')).toBeInTheDocument();
    expect(searchTrips).not.toHaveBeenCalled();

    const today = new Date().toISOString().slice(0, 10);
    fireEvent.change(screen.getByLabelText('Travel date'), { target: { value: today } });
    fireEvent.submit(screen.getByRole('button', { name: 'Search trips' }).closest('form')!);

    fireEvent.click(await screen.findByRole('button', { name: 'View route' }));

    expect(await screen.findByText('Trips on past dates cannot be booked.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Past date' })).toBeDisabled();
    expect(createBooking).not.toHaveBeenCalled();
  });
});
