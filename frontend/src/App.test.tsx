import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import {
  fetchBookings,
  fetchHealth,
  fetchLiveTrips,
  fetchMe,
  fetchPassengerProfile,
  fetchPlatformInfo,
  fetchReminders,
  fetchUnreadNotificationCount,
  hasTokens,
  searchStops,
} from './api';

vi.mock('./api', () => ({
  clearTokens: vi.fn(),
  fetchActiveDisruptions: vi.fn().mockResolvedValue([]),
  fetchBookings: vi.fn(),
  fetchHealth: vi.fn(),
  fetchLiveTrips: vi.fn(),
  fetchMe: vi.fn(),
  fetchOperatorProfile: vi.fn(),
  fetchPassengerProfile: vi.fn(),
  fetchPlatformInfo: vi.fn(),
  fetchReminders: vi.fn(),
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
});
