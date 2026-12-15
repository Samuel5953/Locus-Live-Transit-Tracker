import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import OperatorInsightsPanel from './OperatorInsightsPanel';
import {
  decideOperatorLeave,
  fetchAnalyticsSummary,
  fetchFeedbackSummary,
  fetchOperatorFeedback,
  fetchOperatorGrievances,
  fetchOperatorLeaves,
  fetchOperatorLostItems,
  fetchOperatorTripAlerts,
  fetchRouteAnalytics,
  resolveTripAlert,
  updateLostItemStatus,
  updateOperatorGrievanceStatus,
} from './api';

vi.mock('./api', () => ({
  fetchAnalyticsSummary: vi.fn(),
  fetchRouteAnalytics: vi.fn(),
  fetchFeedbackSummary: vi.fn(),
  fetchOperatorFeedback: vi.fn(),
  fetchOperatorLostItems: vi.fn(),
  fetchOperatorTripAlerts: vi.fn(),
  fetchOperatorLeaves: vi.fn(),
  fetchOperatorGrievances: vi.fn(),
  resolveTripAlert: vi.fn(),
  updateLostItemStatus: vi.fn(),
  decideOperatorLeave: vi.fn(),
  updateOperatorGrievanceStatus: vi.fn(),
}));

describe('OperatorInsightsPanel driver requests', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(fetchAnalyticsSummary).mockResolvedValue({
      from: '2026-11-15',
      to: '2026-12-15',
      tripCount: 0,
      completedTrips: 0,
      cancelledTrips: 0,
      confirmedBookings: 0,
      passengers: 0,
      grossRevenue: 0,
      refundedAmount: 0,
      netRevenue: 0,
      averageRating: 0,
      feedbackCount: 0,
      averageOccupancy: 0,
      onTimeRate: 0,
    });
    vi.mocked(fetchRouteAnalytics).mockResolvedValue([]);
    vi.mocked(fetchFeedbackSummary).mockResolvedValue({
      averageRating: 0,
      count: 0,
      distribution: {},
    });
    vi.mocked(fetchOperatorFeedback).mockResolvedValue([]);
    vi.mocked(fetchOperatorLostItems).mockResolvedValue([]);
    vi.mocked(fetchOperatorTripAlerts).mockResolvedValue([]);
    vi.mocked(resolveTripAlert).mockResolvedValue({
      id: 'alert-1',
      tripId: 'trip-1',
      operatorId: 'op-1',
      type: 'STOPPAGE',
      severity: 'MEDIUM',
      status: 'OPEN',
      detail: 'Stopped unexpectedly',
      detectedAt: '2026-12-15T06:00:00Z',
      lastSeenAt: '2026-12-15T06:05:00Z',
      resolvedAt: null,
    });
    vi.mocked(updateLostItemStatus).mockResolvedValue({
      id: 'lost-1',
      reporterId: 'usr-1',
      tripId: 'trip-1',
      stopId: null,
      itemName: 'Bag',
      description: null,
      contactPhone: null,
      status: 'FOUND',
      reportedAt: '2026-12-15T06:00:00Z',
      resolvedAt: null,
    });

    vi.mocked(fetchOperatorLeaves).mockResolvedValue([
      {
        id: 'leave-1',
        driverId: 'drv-1',
        driverName: 'Rohan Sharma',
        driverEmail: 'rohan@smartbus.test',
        licenseNumber: 'MH-12-9001',
        startDate: '2026-12-25',
        endDate: '2026-12-26',
        reason: 'Medical leave',
        status: 'PENDING',
        operatorNote: null,
        reviewedAt: null,
        createdAt: '2026-12-15T06:00:00Z',
      },
    ]);
    vi.mocked(fetchOperatorGrievances).mockResolvedValue([
      {
        id: 'grv-1',
        driverId: 'drv-1',
        driverName: 'Rohan Sharma',
        driverEmail: 'rohan@smartbus.test',
        tripId: 'trip-1',
        routeCode: 'PN-01',
        routeName: 'Pune to Nashik',
        serviceDate: '2026-12-20',
        category: 'SCHEDULE_ISSUE',
        subject: 'Tight layover',
        description: 'Only 10 min turnaround time',
        status: 'OPEN',
        resolutionNote: null,
        resolvedAt: null,
        createdAt: '2026-12-15T06:00:00Z',
      },
    ]);
    vi.mocked(decideOperatorLeave).mockResolvedValue({
      id: 'leave-1',
      driverId: 'drv-1',
      driverName: 'Rohan Sharma',
      driverEmail: 'rohan@smartbus.test',
      licenseNumber: 'MH-12-9001',
      startDate: '2026-12-25',
      endDate: '2026-12-26',
      reason: 'Medical leave',
      status: 'APPROVED',
      operatorNote: 'Cover arranged',
      reviewedAt: '2026-12-15T07:00:00Z',
      createdAt: '2026-12-15T06:00:00Z',
    });
    vi.mocked(updateOperatorGrievanceStatus).mockResolvedValue({
      id: 'grv-1',
      driverId: 'drv-1',
      driverName: 'Rohan Sharma',
      driverEmail: 'rohan@smartbus.test',
      tripId: 'trip-1',
      routeCode: 'PN-01',
      routeName: 'Pune to Nashik',
      serviceDate: '2026-12-20',
      category: 'SCHEDULE_ISSUE',
      subject: 'Tight layover',
      description: 'Only 10 min turnaround time',
      status: 'RESOLVED',
      resolutionNote: 'Added 20 minute layover',
      resolvedAt: '2026-12-15T08:00:00Z',
      createdAt: '2026-12-15T06:00:00Z',
    });
  });

  afterEach(() => {
    cleanup();
  });

  it('approves a driver leave request and resolves a trip grievance', async () => {
    render(<OperatorInsightsPanel />);

    const driversTab = await screen.findByRole('tab', { name: /Driver requests/i });
    await waitFor(() => {
      expect(driversTab.textContent).toContain('2');
    });
    fireEvent.click(driversTab);

    expect(await screen.findByText(/Rohan Sharma · 25\/12\/2026 – 26\/12\/2026/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText('Decision note for Rohan Sharma'), {
      target: { value: 'Cover arranged' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Approve' }));

    await waitFor(() => {
      expect(decideOperatorLeave).toHaveBeenCalledWith('leave-1', {
        status: 'APPROVED',
        note: 'Cover arranged',
      });
    });

    fireEvent.change(screen.getByLabelText('Resolution note for Tight layover'), {
      target: { value: 'Added 20 minute layover' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Resolve' }));

    await waitFor(() => {
      expect(updateOperatorGrievanceStatus).toHaveBeenCalledWith('grv-1', {
        status: 'RESOLVED',
        note: 'Added 20 minute layover',
      });
    });
  });
});
