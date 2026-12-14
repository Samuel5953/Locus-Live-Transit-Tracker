import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import HomePanel from './HomePanel';
import {
  fetchAdminUsers,
  fetchBookings,
  fetchBuses,
  fetchLiveTrips,
  fetchOperatorDisruptions,
  fetchPendingOperators,
  fetchReminders,
  fetchRoutes,
  fetchTrips,
  type OperatorProfile,
  type UserResponse,
} from './api';

vi.mock('./api', () => ({
  fetchLiveTrips: vi.fn(),
  fetchBookings: vi.fn(),
  fetchReminders: vi.fn(),
  fetchDriverTrips: vi.fn(),
  fetchBuses: vi.fn(),
  fetchRoutes: vi.fn(),
  fetchTrips: vi.fn(),
  fetchOperatorDisruptions: vi.fn(),
  fetchPendingOperators: vi.fn(),
  fetchAdminUsers: vi.fn(),
}));

const passengerUser: UserResponse = {
  id: 'u1',
  email: 'maya@example.com',
  fullName: 'Maya Patel',
  phone: null,
  role: 'PASSENGER',
  status: 'ACTIVE',
  emailVerified: true,
};

const adminUser: UserResponse = {
  id: 'a1',
  email: 'admin@smartbus.local',
  fullName: 'System Admin',
  phone: null,
  role: 'ADMIN',
  status: 'ACTIVE',
  emailVerified: true,
};

const operatorUser: UserResponse = {
  id: 'op-u1',
  email: 'fleet@metro.test',
  fullName: 'Samira Khan',
  phone: null,
  role: 'OPERATOR',
  status: 'INACTIVE',
  emailVerified: false,
};

describe('HomePanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(fetchLiveTrips).mockResolvedValue([]);
  });

  afterEach(() => {
    cleanup();
  });

  it('shows passenger overview metrics and navigates via quick actions', async () => {
    const onNavigate = vi.fn();
    vi.mocked(fetchBookings).mockResolvedValue([
      {
        bookingId: 'b1',
        reference: 'SB-1001',
        status: 'CONFIRMED',
        tripId: 't1',
        routeId: 'r1',
        routeCode: '101',
        routeName: 'Central Loop',
        boardingStopId: 's1',
        boardingStopName: 'Central',
        alightingStopId: 's2',
        alightingStopName: 'Airport',
        passengerCount: 2,
        fareAmount: 14,
        currency: 'USD',
        expiresAt: null,
        createdAt: '2026-12-14T10:00:00Z',
        seats: [],
        tickets: [],
      },
    ]);
    vi.mocked(fetchReminders).mockResolvedValue([]);

    render(
      <HomePanel
        user={passengerUser}
        profile={null}
        unreadCount={2}
        onNavigate={onNavigate}
      />,
    );

    expect(await screen.findByText('Welcome back, Maya Patel')).toBeInTheDocument();
    expect(await screen.findByText('SB-1001 · 101')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Find & book/i }));
    expect(onNavigate).toHaveBeenCalledWith('find-a-bus');
  });

  it('shows administrator overview with directory and approvals shortcuts', async () => {
    const onNavigate = vi.fn();
    vi.mocked(fetchPendingOperators).mockResolvedValue([]);
    vi.mocked(fetchAdminUsers).mockResolvedValue({
      totalUsers: 5,
      totalCustomers: 3,
      totalOperators: 2,
      activeAccounts: 4,
      pendingOperators: 1,
      verifiedOperators: 1,
      rejectedOperators: 0,
      totalBuses: 6,
      availableBuses: 4,
      users: [],
      declinedOperators: [],
      drivers: [],
      buses: [],
    });

    render(
      <HomePanel
        user={adminUser}
        profile={null}
        unreadCount={0}
        onNavigate={onNavigate}
      />,
    );

    expect(await screen.findByText('Welcome back, System Admin')).toBeInTheDocument();
    expect(await screen.findByText('3 customers · 2 operators · 4 buses')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Users & Fleet/i }));
    expect(onNavigate).toHaveBeenCalledWith('admin-users');
  });

  it('shows pending operator application status and hides fleet stats', async () => {
    const onRefreshProfile = vi.fn();
    const pendingProfile: OperatorProfile = {
      id: 'op-1',
      userId: 'op-u1',
      companyName: 'Metro Transit Co.',
      registrationNumber: 'REG-2026-001',
      status: 'PENDING',
      rejectionReason: null,
      createdAt: '2026-12-14T10:00:00Z',
    };

    render(
      <HomePanel
        user={operatorUser}
        profile={pendingProfile}
        unreadCount={0}
        onNavigate={vi.fn()}
        onRefreshProfile={onRefreshProfile}
      />,
    );

    expect(await screen.findByRole('heading', { name: 'Pending admin approval' })).toBeInTheDocument();
    expect(screen.getByText('Pending approval')).toBeInTheDocument();
    expect(screen.queryByText('Fleet buses')).not.toBeInTheDocument();
    expect(fetchBuses).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Refresh status' }));
    expect(onRefreshProfile).toHaveBeenCalledTimes(1);
  });

  it('shows declined operator application status and decline reason', async () => {
    const declinedProfile: OperatorProfile = {
      id: 'op-1',
      userId: 'op-u1',
      companyName: 'Metro Transit Co.',
      registrationNumber: 'REG-2026-001',
      status: 'REJECTED',
      rejectionReason: 'Missing commercial transit permit',
      createdAt: '2026-12-14T10:00:00Z',
    };

    render(
      <HomePanel
        user={{ ...operatorUser, status: 'SUSPENDED' }}
        profile={declinedProfile}
        unreadCount={0}
        onNavigate={vi.fn()}
      />,
    );

    expect(await screen.findByRole('heading', { name: 'Application declined' })).toBeInTheDocument();
    expect(screen.getByText('Decline reason')).toBeInTheDocument();
    expect(screen.getByText('Missing commercial transit permit')).toBeInTheDocument();
    expect(screen.queryByText('Fleet buses')).not.toBeInTheDocument();
    expect(fetchBuses).not.toHaveBeenCalled();
  });

  it('shows full fleet overview and navigation for verified operators', async () => {
    vi.mocked(fetchBuses).mockResolvedValue([]);
    vi.mocked(fetchRoutes).mockResolvedValue([]);
    vi.mocked(fetchTrips).mockResolvedValue([]);
    vi.mocked(fetchOperatorDisruptions).mockResolvedValue([]);

    const verifiedProfile: OperatorProfile = {
      id: 'op-1',
      userId: 'op-u1',
      companyName: 'Metro Transit Co.',
      registrationNumber: 'REG-2026-001',
      status: 'VERIFIED',
      rejectionReason: null,
    };

    render(
      <HomePanel
        user={{ ...operatorUser, status: 'ACTIVE' }}
        profile={verifiedProfile}
        unreadCount={0}
        onNavigate={vi.fn()}
      />,
    );

    expect(await screen.findByText('Fleet buses')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Fleet/i })).toBeInTheDocument();
    expect(fetchBuses).toHaveBeenCalledTimes(1);
  });
});
