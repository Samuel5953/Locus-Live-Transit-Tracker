import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import FleetPanel from './FleetPanel';
import {
  createBus,
  createDriver,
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
  fetchTrips,
  updateBus,
  updateDisruption,
  updateDriver,
  updateRoute,
  updateSchedule,
  updateStop,
  updateTrip,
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
  updateBus: vi.fn(),
  createStop: vi.fn(),
  updateStop: vi.fn(),
  createRoute: vi.fn(),
  updateRoute: vi.fn(),
  createDriver: vi.fn(),
  updateDriver: vi.fn(),
  createSchedule: vi.fn(),
  updateSchedule: vi.fn(),
  createTrip: vi.fn(),
  updateTrip: vi.fn(),
  createDisruption: vi.fn(),
  updateDisruption: vi.fn(),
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
      {
        id: 'stop-2',
        code: 'STP-002',
        name: 'Airport',
        address: 'Terminal 3',
        latitude: 28.5562,
        longitude: 77.1,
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
        phone: '+919999999999',
        licenseNumber: 'LIC-900',
        dateOfBirth: '1998-05-14',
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

    vi.mocked(updateBus).mockResolvedValue({} as never);
    vi.mocked(updateStop).mockResolvedValue({} as never);
    vi.mocked(updateRoute).mockResolvedValue({} as never);
    vi.mocked(updateDriver).mockResolvedValue({} as never);
    vi.mocked(updateSchedule).mockResolvedValue({} as never);
    vi.mocked(updateTrip).mockResolvedValue({} as never);
    vi.mocked(updateDisruption).mockResolvedValue({} as never);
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
    fireEvent.click(screen.getAllByRole('button', { name: 'Delete' })[0]);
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
    expect(await screen.findByText(/20\/12\/2026 · SCHEDULED/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteTrip).toHaveBeenCalledWith('trip-1'));

    fireEvent.click(screen.getByRole('tab', { name: /Disruptions/ }));
    expect(await screen.findByText(/DELAY · MEDIUM/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm delete' }));
    await waitFor(() => expect(deleteDisruption).toHaveBeenCalledWith('disr-1'));
  });

  it('edits all fleet resources and rejects drivers younger than 21', async () => {
    render(<FleetPanel />);

    expect(await screen.findByText('DL-01-AB-1234')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Model'), { target: { value: 'Volvo 9800' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save bus' }));
    await waitFor(() => expect(updateBus).toHaveBeenCalledWith('bus-1', expect.objectContaining({ model: 'Volvo 9800' })));

    fireEvent.click(screen.getByRole('tab', { name: /Stops/ }));
    fireEvent.click(screen.getAllByRole('button', { name: 'Edit' })[0]);
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Central Hub' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save stop' }));
    await waitFor(() => expect(updateStop).toHaveBeenCalledWith('stop-1', expect.objectContaining({ name: 'Central Hub' })));

    fireEvent.click(screen.getByRole('tab', { name: /Routes/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Central Express' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save route' }));
    await waitFor(() => expect(updateRoute).toHaveBeenCalledWith('route-1', expect.objectContaining({ name: 'Central Express' })));

    fireEvent.click(screen.getByRole('tab', { name: /Drivers/ }));
    const tooYoungDob = new Date(Date.now() - 18 * 365 * 24 * 60 * 60 * 1000).toISOString().slice(0, 10);
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'young@metro.test' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'DriverPass123!' } });
    fireEvent.change(screen.getByLabelText('Full name'), { target: { value: 'Too Young' } });
    fireEvent.change(screen.getByLabelText('License'), { target: { value: 'LIC-YNG' } });
    fireEvent.change(screen.getByLabelText('Birth date (min age 21)'), { target: { value: tooYoungDob } });
    fireEvent.change(screen.getByLabelText('Joining date'), { target: { value: '2026-12-01' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Add driver' }).closest('form')!);
    expect(await screen.findByText('Driver must be at least 21 years old')).toBeInTheDocument();
    expect(createDriver).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Full name'), { target: { value: 'Asha K. Verma' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save driver' }));
    await waitFor(() => expect(updateDriver).toHaveBeenCalledWith('driver-1', expect.objectContaining({
      fullName: 'Asha K. Verma',
      dateOfBirth: '1998-05-14',
    })));

    fireEvent.click(screen.getByRole('tab', { name: /Schedules/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Fare'), { target: { value: '35' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
    await waitFor(() => expect(updateSchedule).toHaveBeenCalledWith('sched-1', expect.objectContaining({ fareAmount: 35 })));

    fireEvent.click(screen.getByRole('tab', { name: /Trips/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'IN_PROGRESS' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save trip' }));
    await waitFor(() => expect(updateTrip).toHaveBeenCalledWith('trip-1', expect.objectContaining({ status: 'IN_PROGRESS' })));

    fireEvent.click(screen.getByRole('tab', { name: /Disruptions/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Description'), { target: { value: 'Cleared soon' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save disruption' }));
    await waitFor(() => expect(updateDisruption).toHaveBeenCalledWith('disr-1', expect.objectContaining({ description: 'Cleared soon' })));
  });

  it('rejects buses with more than 75 seats', async () => {
    render(<FleetPanel />);

    expect(await screen.findByText('DL-01-AB-1234')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Registration'), { target: { value: 'DL-01-MAX-76' } });
    fireEvent.change(screen.getByLabelText('Capacity (max 75)'), { target: { value: '76' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Add bus' }).closest('form')!);

    expect(await screen.findByText('Bus capacity must be between 1 and 75 seats')).toBeInTheDocument();
    expect(createBus).not.toHaveBeenCalled();
  });

  it('displays dates as dd/mm/yyyy and rejects unrealistic trip service years like 9999', async () => {
    render(<FleetPanel />);

    fireEvent.click(await screen.findByRole('tab', { name: /Drivers/ }));
    expect(screen.getByText('10/01/2026')).toBeInTheDocument();
    expect(screen.getByText(/DOB 14\/05\/1998/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Trips/ }));
    expect(await screen.findByText(/20\/12\/2026 · SCHEDULED/)).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Schedule'), { target: { value: 'sched-1' } });
    fireEvent.change(screen.getByLabelText('Service date'), { target: { value: '9999-12-31' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Create trip' }).closest('form')!);

    expect(await screen.findByText('Service date cannot be in the past (must be between today and 2 years ahead)')).toBeInTheDocument();
    expect(createTrip).not.toHaveBeenCalled();

    const yesterday = new Date(Date.now() - 86400000).toISOString().slice(0, 10);
    fireEvent.change(screen.getByLabelText('Service date'), { target: { value: yesterday } });
    fireEvent.submit(screen.getByRole('button', { name: 'Create trip' }).closest('form')!);

    expect(await screen.findByText('Service date cannot be in the past (must be between today and 2 years ahead)')).toBeInTheDocument();
    expect(createTrip).not.toHaveBeenCalled();
  });
});
