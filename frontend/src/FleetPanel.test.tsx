import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import FleetPanel from './FleetPanel';
import {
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
  fetchTrips,
} from './api';

vi.mock('./api', () => ({
  fetchBuses: vi.fn(),
  fetchStops: vi.fn(),
  fetchRoutes: vi.fn(),
  fetchDrivers: vi.fn(),
  fetchSchedules: vi.fn(),
  fetchTrips: vi.fn(),
  fetchOperatorDisruptions: vi.fn(),
  fetchTripSeats: vi.fn(),
  createBus: vi.fn(),
  createStop: vi.fn(),
  createRoute: vi.fn(),
  createDriver: vi.fn(),
  createSchedule: vi.fn(),
  createTrip: vi.fn(),
  createDisruption: vi.fn(),
  resolveDisruption: vi.fn(),
  deleteBus: vi.fn(),
  deleteStop: vi.fn(),
  deleteRoute: vi.fn(),
  deleteDriver: vi.fn(),
  deleteSchedule: vi.fn(),
  deleteTrip: vi.fn(),
  deleteDisruption: vi.fn(),
}));

describe('FleetPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(fetchBuses).mockResolvedValue([
      {
        id: 'bus-1',
        registrationNumber: 'DL-01-AB-1234',
        model: 'Volvo 9600',
        busType: 'AC_SEATER',
        capacity: 40,
        hasReservedSeats: false,
        gpsDeviceId: null,
        active: true,
      },
    ]);
    vi.mocked(fetchStops).mockResolvedValue([
      {
        id: 'stop-1',
        code: 'STP-001',
        name: 'Central Station',
        address: 'Downtown',
        latitude: 28.6139,
        longitude: 77.209,
        active: true,
      },
    ]);
    vi.mocked(fetchRoutes).mockResolvedValue([
      {
        id: 'route-1',
        code: 'RT-001',
        name: 'Central to Airport',
        originStopId: 'stop-1',
        destinationStopId: 'stop-2',
        distanceKm: 12.5,
        active: true,
        stops: [
          { stopId: 'stop-1', code: 'STP-001', name: 'Central Station', stopSequence: 1, distanceFromOriginKm: 0, dwellSeconds: 60 },
          { stopId: 'stop-2', code: 'STP-002', name: 'Airport', stopSequence: 2, distanceFromOriginKm: 12.5, dwellSeconds: 60 },
        ],
      },
    ]);
    vi.mocked(fetchDrivers).mockResolvedValue([
      {
        id: 'driver-1',
        userId: 'user-1',
        email: 'driver@metro.test',
        fullName: 'Asha Verma',
        licenseNumber: 'LIC-900',
        joiningDate: '2026-01-10',
        status: 'ACTIVE',
      },
    ]);
    vi.mocked(fetchSchedules).mockResolvedValue([
      {
        id: 'sched-1',
        routeId: 'route-1',
        busId: 'bus-1',
        departureTime: '08:30:00',
        durationMinutes: 90,
        daysOfWeek: [0, 1, 2, 3, 4, 5, 6],
        fareAmount: 25,
        currency: 'INR',
        seatLayoutCode: 'STANDARD',
        active: true,
      },
    ]);
    vi.mocked(fetchTrips).mockResolvedValue([
      {
        id: 'trip-1',
        scheduleId: 'sched-1',
        routeId: 'route-1',
        busId: 'bus-1',
        driverId: 'driver-1',
        serviceDate: '2026-12-20',
        plannedDeparture: '2026-12-20T08:30:00Z',
        plannedArrival: '2026-12-20T10:00:00Z',
        status: 'SCHEDULED',
        gpsStatus: 'NO_SIGNAL',
        seatCount: 40,
      },
    ]);
    vi.mocked(fetchOperatorDisruptions).mockResolvedValue([
      {
        id: 'disr-1',
        operatorId: 'op-1',
        tripId: 'trip-1',
        routeId: 'route-1',
        type: 'DELAY',
        severity: 'MEDIUM',
        description: 'Heavy traffic',
        startsAt: '2026-12-20T08:00:00Z',
        endsAt: null,
        active: true,
        createdAt: '2026-12-20T08:00:00Z',
      },
    ]);

    vi.mocked(deleteBus).mockResolvedValue(undefined);
    vi.mocked(deleteStop).mockResolvedValue(undefined);
    vi.mocked(deleteRoute).mockResolvedValue(undefined);
    vi.mocked(deleteDriver).mockResolvedValue(undefined);
    vi.mocked(deleteSchedule).mockResolvedValue(undefined);
    vi.mocked(deleteTrip).mockResolvedValue(undefined);
    vi.mocked(deleteDisruption).mockResolvedValue(undefined);
  });

  afterEach(() => {
    cleanup();
  });

  it('deletes bus, stop, route, driver, schedule, trip, and disruption after confirmation', async () => {
    render(<FleetPanel />);

    expect(await screen.findByText('DL-01-AB-1234')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteBus).toHaveBeenCalledWith('bus-1'));

    fireEvent.click(screen.getByRole('tab', { name: /Stops/ }));
    expect(await screen.findByText(/STP-001 · Central Station/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteStop).toHaveBeenCalledWith('stop-1'));

    fireEvent.click(screen.getByRole('tab', { name: /Routes/ }));
    expect(await screen.findByText(/RT-001 · Central to Airport/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteRoute).toHaveBeenCalledWith('route-1'));

    fireEvent.click(screen.getByRole('tab', { name: /Drivers/ }));
    expect(await screen.findByText('Asha Verma')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteDriver).toHaveBeenCalledWith('driver-1'));

    fireEvent.click(screen.getByRole('tab', { name: /Schedules/ }));
    expect(await screen.findByText(/08:30 · RT-001 · Central to Airport/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteSchedule).toHaveBeenCalledWith('sched-1'));

    fireEvent.click(screen.getByRole('tab', { name: /Trips/ }));
    expect(await screen.findByText(/2026-12-20 · SCHEDULED/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteTrip).toHaveBeenCalledWith('trip-1'));

    fireEvent.click(screen.getByRole('tab', { name: /Disruptions/ }));
    expect(await screen.findByText(/DELAY · MEDIUM/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteDisruption).toHaveBeenCalledWith('disr-1'));
  });
});
