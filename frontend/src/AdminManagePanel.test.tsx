import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import AdminManagePanel from './AdminManagePanel';
import {
  deleteAdminBus,
  deleteAdminOperator,
  deleteAdminUser,
  fetchAdminUsers,
  type AdminUsersOverview,
} from './api';

vi.mock('./api', () => ({
  fetchAdminUsers: vi.fn(),
  deleteAdminUser: vi.fn(),
  deleteAdminOperator: vi.fn(),
  deleteAdminBus: vi.fn(),
}));

const overviewFixture: AdminUsersOverview = {
  totalUsers: 2,
  totalCustomers: 1,
  totalOperators: 1,
  activeAccounts: 2,
  pendingOperators: 0,
  verifiedOperators: 1,
  rejectedOperators: 0,
  totalBuses: 1,
  availableBuses: 1,
  users: [
    {
      id: 'cust-1',
      email: 'maya@example.com',
      fullName: 'Maya Patel',
      phone: '+15550100',
      role: 'PASSENGER',
      status: 'ACTIVE',
      emailVerified: true,
      lastLoginAt: null,
      createdAt: '2026-12-10T09:00:00Z',
      operatorId: null,
      companyName: null,
      registrationNumber: null,
      operatorStatus: null,
      rejectionReason: null,
      bookingCount: 2,
      busCount: 0,
    },
    {
      id: 'user-op-1',
      email: 'fleet@metro.test',
      fullName: 'Samira Khan',
      phone: null,
      role: 'OPERATOR',
      status: 'ACTIVE',
      emailVerified: true,
      lastLoginAt: null,
      createdAt: '2026-12-11T09:00:00Z',
      operatorId: 'op-1',
      companyName: 'Metro Transit Co.',
      registrationNumber: 'REG-101',
      operatorStatus: 'VERIFIED',
      rejectionReason: null,
      bookingCount: 0,
      busCount: 1,
    },
  ],
  declinedOperators: [],
  drivers: [],
  buses: [
    {
      id: 'bus-1',
      operatorId: 'op-1',
      companyName: 'Metro Transit Co.',
      registrationNumber: 'KA-01-1234',
      model: 'Volvo 9400',
      busType: 'AC_SEATER',
      capacity: 40,
      hasReservedSeats: true,
      active: true,
    },
  ],
};

describe('AdminManagePanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(fetchAdminUsers).mockResolvedValue(overviewFixture);
    vi.mocked(deleteAdminUser).mockResolvedValue(undefined);
    vi.mocked(deleteAdminOperator).mockResolvedValue(undefined);
    vi.mocked(deleteAdminBus).mockResolvedValue(undefined);
  });

  afterEach(() => {
    cleanup();
  });

  it('removes a user, an operator, and a bus after confirmation', async () => {
    render(<AdminManagePanel />);

    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Remove' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm remove' }));

    await waitFor(() => {
      expect(deleteAdminUser).toHaveBeenCalledWith('cust-1');
    });
    expect(await screen.findByText('Removed user Maya Patel')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Operators/i }));
    expect(await screen.findByText('Metro Transit Co.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Remove' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm remove' }));

    await waitFor(() => {
      expect(deleteAdminOperator).toHaveBeenCalledWith('op-1');
    });
    expect(await screen.findByText('Removed operator Metro Transit Co.')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Buses/i }));
    expect(await screen.findByText('KA-01-1234')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Remove' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm remove' }));

    await waitFor(() => {
      expect(deleteAdminBus).toHaveBeenCalledWith('bus-1');
    });
    expect(await screen.findByText('Removed bus KA-01-1234')).toBeInTheDocument();
  });
});
