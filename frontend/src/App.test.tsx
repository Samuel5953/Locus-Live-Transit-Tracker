import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import {
  fetchBookings,
  fetchBuses,
  fetchHealth,
  fetchLiveTrips,
  fetchMe,
  fetchOperatorDisruptions,
  fetchOperatorProfile,
  fetchPassengerProfile,
  fetchPlatformInfo,
  fetchReminders,
  fetchRoutes,
  fetchTrips,
  fetchUnreadNotificationCount,
  hasTokens,
  searchStops,
} from './api';

vi.mock('./api', () => ({
  clearTokens: vi.fn(),
  fetchActiveDisruptions: vi.fn().mockResolvedValue([]),
  fetchBookings: vi.fn(),
  fetchBuses: vi.fn(),
  fetchHealth: vi.fn(),
  fetchLiveTrips: vi.fn(),
  fetchMe: vi.fn(),
  fetchOperatorDisruptions: vi.fn(),
  fetchOperatorProfile: vi.fn(),
  fetchPassengerProfile: vi.fn(),
  fetchPlatformInfo: vi.fn(),
  fetchReminders: vi.fn(),
  fetchRoutes: vi.fn(),
  fetchTrips: vi.fn(),
  fetchUnreadNotificationCount: vi.fn(),
  hasTokens: vi.fn(),
  logoutUser: vi.fn(),
  searchStops: vi.fn(),
}));

describe('App customer homepage ordering', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    window.scrollTo = vi.fn();
    vi.mocked(fetchPlatformInfo).mockResolvedValue({
      success: true,
      data: { name: 'Smart Bus', version: '0.1.0', environment: 'test', modules: [] },
      message: null,
      timestamp: '2026-12-15T00:00:00Z',
    });
    vi.mocked(fetchHealth).mockResolvedValue({ status: 'UP' });
    vi.mocked(searchStops).mockResolvedValue([]);
    vi.mocked(fetchLiveTrips).mockResolvedValue([]);
    vi.mocked(fetchBookings).mockResolvedValue([]);
    vi.mocked(fetchReminders).mockResolvedValue([]);
    vi.mocked(fetchUnreadNotificationCount).mockResolvedValue({ count: 0 });
  });

  afterEach(() => {
    cleanup();
  });

  it('shows the ticket booker first on a signed-in customer homepage above the overview', async () => {
    const passenger = {
      id: 'u1',
      email: 'maya@example.com',
      fullName: 'Maya Patel',
      phone: null,
      role: 'PASSENGER' as const,
      status: 'ACTIVE',
      emailVerified: true,
    };

    vi.mocked(hasTokens).mockReturnValue(true);
    vi.mocked(fetchMe).mockResolvedValue(passenger);
    vi.mocked(fetchPassengerProfile).mockResolvedValue(passenger);

    render(<App />);

    const bookHeading = await screen.findByRole('heading', { name: 'Find a bus' });
    const overviewHeading = await screen.findByRole('heading', { name: 'Welcome back, Maya Patel' });

    expect(
      bookHeading.compareDocumentPosition(overviewHeading) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
  });

  it('shows request status and hides fleet navigation for pending operators', async () => {
    vi.mocked(hasTokens).mockReturnValue(true);
    vi.mocked(fetchMe).mockResolvedValue({
      id: 'op-u1',
      email: 'pending@metro.test',
      fullName: 'Pending Operator',
      phone: null,
      role: 'OPERATOR',
      status: 'INACTIVE',
      emailVerified: false,
    });
    vi.mocked(fetchOperatorProfile).mockResolvedValue({
      id: 'op-1',
      userId: 'op-u1',
      companyName: 'Metro Lines',
      registrationNumber: 'REG-101',
      status: 'PENDING',
      rejectionReason: null,
    });

    render(<App />);

    expect(await screen.findByRole('heading', { name: 'Pending admin approval' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Fleet' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Insights' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Live map' })).not.toBeInTheDocument();
    expect(fetchBuses).not.toHaveBeenCalled();
  });

  it('shows decline reason and hides fleet navigation for declined operators', async () => {
    vi.mocked(hasTokens).mockReturnValue(true);
    vi.mocked(fetchMe).mockResolvedValue({
      id: 'op-u2',
      email: 'declined@metro.test',
      fullName: 'Declined Operator',
      phone: null,
      role: 'OPERATOR',
      status: 'SUSPENDED',
      emailVerified: false,
    });
    vi.mocked(fetchOperatorProfile).mockResolvedValue({
      id: 'op-2',
      userId: 'op-u2',
      companyName: 'Declined Coach Co.',
      registrationNumber: 'REG-999',
      status: 'REJECTED',
      rejectionReason: 'Missing commercial transit license',
    });

    render(<App />);

    expect(await screen.findByRole('heading', { name: 'Application declined' })).toBeInTheDocument();
    expect(screen.getByText('Missing commercial transit license')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Fleet' })).not.toBeInTheDocument();
    expect(fetchBuses).not.toHaveBeenCalled();
  });

  it('enables fleet navigation for verified operators', async () => {
    vi.mocked(hasTokens).mockReturnValue(true);
    vi.mocked(fetchMe).mockResolvedValue({
      id: 'op-u3',
      email: 'verified@metro.test',
      fullName: 'Verified Operator',
      phone: null,
      role: 'OPERATOR',
      status: 'ACTIVE',
      emailVerified: true,
    });
    vi.mocked(fetchOperatorProfile).mockResolvedValue({
      id: 'op-3',
      userId: 'op-u3',
      companyName: 'Metro Transit',
      registrationNumber: 'REG-200',
      status: 'VERIFIED',
      rejectionReason: null,
    });
    vi.mocked(fetchBuses).mockResolvedValue([]);
    vi.mocked(fetchRoutes).mockResolvedValue([]);
    vi.mocked(fetchTrips).mockResolvedValue([]);
    vi.mocked(fetchOperatorDisruptions).mockResolvedValue([]);

    render(<App />);

    expect(await screen.findByRole('button', { name: 'Fleet' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Insights' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Live map' })).toBeInTheDocument();
  });

  it('scrolls to top whenever a signed-in user changes navbar tabs', async () => {
    const passenger = {
      id: 'u1',
      email: 'maya@example.com',
      fullName: 'Maya Patel',
      phone: null,
      role: 'PASSENGER' as const,
      status: 'ACTIVE',
      emailVerified: true,
    };

    vi.mocked(hasTokens).mockReturnValue(true);
    vi.mocked(fetchMe).mockResolvedValue(passenger);
    vi.mocked(fetchPassengerProfile).mockResolvedValue(passenger);

    render(<App />);

    const plannerButton = (await screen.findAllByRole('button', { name: 'Journey planner' }))[0];
    vi.mocked(window.scrollTo).mockClear();

    fireEvent.click(plannerButton);

    await waitFor(() => {
      expect(window.scrollTo).toHaveBeenCalledWith({ top: 0, left: 0, behavior: 'instant' });
    });

    vi.mocked(window.scrollTo).mockClear();
    fireEvent.click(plannerButton);

    expect(window.scrollTo).toHaveBeenCalledWith({ top: 0, left: 0, behavior: 'instant' });
  });
});
