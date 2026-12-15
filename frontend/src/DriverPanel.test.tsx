import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import DriverPanel from './DriverPanel';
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
} from './api';

vi.mock('./api', () => ({
  fetchDriverProfile: vi.fn(),
  fetchDriverTrips: vi.fn(),
  fetchDriverLeaves: vi.fn(),
  requestDriverLeave: vi.fn(),
  cancelDriverLeave: vi.fn(),
  fetchDriverGrievances: vi.fn(),
  submitDriverGrievance: vi.fn(),
  startDriverTrip: vi.fn(),
  completeDriverTrip: vi.fn(),
  sendDriverLocation: vi.fn(),
  reportTripOccupancy: vi.fn(),
  verifyTicket: vi.fn(),
  syncOfflineTickets: vi.fn(),
}));

const baseProfile = {
  driverId: 'drv-1',
  userId: 'usr-1',
  operatorId: 'op-1',
  fullName: 'Rohan Sharma',
  email: 'rohan@smartbus.test',
  licenseNumber: 'MH-12-9001',
  operatorName: 'Deccan Travels',
  status: 'ACTIVE',
};

const activeTrip = {
  id: 'trip-1',
  scheduleId: null,
  routeId: 'rt-1',
  routeCode: 'PN-01',
  routeName: 'Pune to Nashik',
  busId: 'bus-1',
  busRegistration: 'MH12AB1234',
  driverId: 'drv-1',
  seatCount: 40,
  serviceDate: '2026-12-20',
  plannedDeparture: '2026-12-20T06:00:00Z',
  plannedArrival: '2026-12-20T10:30:00Z',
  actualDeparture: '2026-12-20T06:02:00Z',
  actualArrival: null,
  status: 'IN_PROGRESS',
  gpsStatus: 'STALE',
  currentLatitude: null,
  currentLongitude: null,
  lastLocationAt: null,
};

describe('DriverPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    vi.mocked(fetchDriverProfile).mockResolvedValue(baseProfile);
    vi.mocked(fetchDriverTrips).mockResolvedValue([activeTrip]);
    vi.mocked(fetchDriverLeaves).mockResolvedValue([]);
    vi.mocked(fetchDriverGrievances).mockResolvedValue([]);
    vi.mocked(startDriverTrip).mockResolvedValue(activeTrip);
    vi.mocked(completeDriverTrip).mockResolvedValue(activeTrip);
    vi.mocked(reportTripOccupancy).mockResolvedValue({
      tripId: 'trip-1',
      capacity: 40,
      bookedSeats: 10,
      predictedPassengers: 10,
      occupancyPercent: 25,
      level: 'LOW',
      basis: 'OBSERVED',
      sampleSize: 1,
      asOf: '2026-12-20T06:00:00Z',
    });
    vi.mocked(verifyTicket).mockResolvedValue({
      result: 'ACCEPTED',
      message: 'Verified',
      ticketId: 'tkt-1',
      passengerName: 'Passenger',
      seatNumber: '1A',
      tripId: 'trip-1',
      verifiedAt: '2026-12-20T06:00:00Z',
    });
    vi.mocked(syncOfflineTickets).mockResolvedValue({
      accepted: 0,
      rejected: 0,
      results: [],
    });
  });

  afterEach(() => {
    cleanup();
  });

  it('displays scheduled trips in dd/mm/yyyy and sends manual GPS coordinates', async () => {
    vi.mocked(sendDriverLocation).mockResolvedValue({});
    render(<DriverPanel />);

    expect(await screen.findByText('Rohan Sharma')).toBeTruthy();
    expect(screen.getAllByText(/20\/12\/2026/).length).toBeGreaterThan(0);

    fireEvent.change(screen.getByLabelText('Latitude for PN-01'), { target: { value: '18.5204' } });
    fireEvent.change(screen.getByLabelText('Longitude for PN-01'), { target: { value: '73.8567' } });
    fireEvent.change(screen.getByLabelText('Speed for PN-01'), { target: { value: '52' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send GPS fix' }));

    await waitFor(() => {
      expect(sendDriverLocation).toHaveBeenCalledWith(
        'trip-1',
        expect.objectContaining({
          latitude: 18.5204,
          longitude: 73.8567,
          speedKmh: 52,
        }),
      );
    });
  });

  it('rejects past leave dates and submits valid leave requests', async () => {
    vi.mocked(requestDriverLeave).mockResolvedValue({
      id: 'leave-1',
      driverId: 'drv-1',
      driverName: 'Rohan Sharma',
      driverEmail: 'rohan@smartbus.test',
      licenseNumber: 'MH-12-9001',
      startDate: '2026-12-25',
      endDate: '2026-12-26',
      reason: 'Medical appointment in clinic',
      status: 'PENDING',
      operatorNote: null,
      reviewedAt: null,
      createdAt: '2026-12-15T06:00:00Z',
    });
    vi.mocked(cancelDriverLeave).mockResolvedValue({
      id: 'leave-1',
      driverId: 'drv-1',
      driverName: 'Rohan Sharma',
      driverEmail: 'rohan@smartbus.test',
      licenseNumber: 'MH-12-9001',
      startDate: '2026-12-25',
      endDate: '2026-12-26',
      reason: 'Medical appointment in clinic',
      status: 'CANCELLED',
      operatorNote: null,
      reviewedAt: null,
      createdAt: '2026-12-15T06:00:00Z',
    });

    render(<DriverPanel />);
    await screen.findByText('Rohan Sharma');

    fireEvent.click(screen.getByRole('tab', { name: /Leave requests/i }));

    fireEvent.change(screen.getByLabelText('Start date'), { target: { value: '2020-01-01' } });
    fireEvent.change(screen.getByLabelText('End date'), { target: { value: '2020-01-02' } });
    fireEvent.change(screen.getByLabelText('Reason for leave'), {
      target: { value: 'Medical appointment in clinic' },
    });
    const form = screen.getByLabelText('Reason for leave').closest('form')!;
    fireEvent.submit(form);

    expect(await screen.findByText(/Leave dates must be today or up to 1 year ahead/)).toBeTruthy();
    expect(requestDriverLeave).not.toHaveBeenCalled();

    const today = new Date();
    const tomorrow = new Date(today.getTime() + 86400000);
    const fmt = (d: Date) =>
      `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    const startIso = fmt(today);
    const endIso = fmt(tomorrow);

    fireEvent.change(screen.getByLabelText('Start date'), { target: { value: startIso } });
    fireEvent.change(screen.getByLabelText('End date'), { target: { value: endIso } });
    fireEvent.submit(form);

    await waitFor(() => {
      expect(requestDriverLeave).toHaveBeenCalledWith({
        startDate: startIso,
        endDate: endIso,
        reason: 'Medical appointment in clinic',
      });
    });
  });

  it('submits a grievance tied to a scheduled trip', async () => {
    vi.mocked(submitDriverGrievance).mockResolvedValue({
      id: 'grv-1',
      driverId: 'drv-1',
      driverName: 'Rohan Sharma',
      driverEmail: 'rohan@smartbus.test',
      tripId: 'trip-1',
      routeCode: 'PN-01',
      routeName: 'Pune to Nashik',
      serviceDate: '2026-12-20',
      category: 'VEHICLE_CONDITION',
      subject: 'Faulty AC cooling',
      description: 'Cabin AC compressor stopped mid-route.',
      status: 'OPEN',
      resolutionNote: null,
      resolvedAt: null,
      createdAt: '2026-12-15T06:00:00Z',
    });

    render(<DriverPanel />);
    await screen.findByText('Rohan Sharma');

    fireEvent.click(screen.getByRole('tab', { name: /Trip grievances/i }));

    fireEvent.change(screen.getByLabelText('Category'), {
      target: { value: 'VEHICLE_CONDITION' },
    });
    fireEvent.change(screen.getByLabelText('Subject'), {
      target: { value: 'Faulty AC cooling' },
    });
    fireEvent.change(screen.getByLabelText('Details'), {
      target: { value: 'Cabin AC compressor stopped mid-route.' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Submit grievance' }));

    await waitFor(() => {
      expect(submitDriverGrievance).toHaveBeenCalledWith({
        tripId: 'trip-1',
        category: 'VEHICLE_CONDITION',
        subject: 'Faulty AC cooling',
        description: 'Cabin AC compressor stopped mid-route.',
      });
    });
  });
});
