import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import AdminUsersPanel from './AdminUsersPanel';
import { fetchAdminUsers, type AdminUsersOverview } from './api';

vi.mock('./api', () => ({
  fetchAdminUsers: vi.fn(),
}));

const populatedOverview: AdminUsersOverview = {
  totalUsers: 2,
  totalCustomers: 1,
  totalOperators: 1,
  activeAccounts: 2,
  pendingOperators: 0,
  verifiedOperators: 1,
  rejectedOperators: 1,
  totalBuses: 2,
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
      lastLoginAt: '2026-12-14T12:00:00Z',
      createdAt: '2026-12-10T09:00:00Z',
      operatorId: null,
      companyName: null,
      registrationNumber: null,
      operatorStatus: null,
      rejectionReason: null,
      bookingCount: 4,
      busCount: 0,
    },
    {
      id: 'user-1',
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
      busCount: 2,
    },
  ],
  declinedOperators: [
    {
      id: 'user-2',
      email: 'bad@declined.test',
      fullName: 'Declined Applicant',
      phone: null,
      role: 'OPERATOR',
      status: 'SUSPENDED',
      emailVerified: false,
      lastLoginAt: null,
      createdAt: '2026-12-09T09:00:00Z',
      operatorId: 'op-2',
      companyName: 'Declined Co',
      registrationNumber: 'REG-999',
      operatorStatus: 'REJECTED',
      rejectionReason: 'Invalid documents',
      bookingCount: 0,
      busCount: 0,
    },
  ],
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
    {
      id: 'bus-2',
      operatorId: 'op-1',
      companyName: 'Metro Transit Co.',
      registrationNumber: 'KA-01-5678',
      model: null,
      busType: 'NON_AC_SEATER',
      capacity: 36,
      hasReservedSeats: false,
      active: false,
    },
  ],
};

describe('AdminUsersPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
  });

  it('shows customers, operators, available buses, and hides declined operators by default', async () => {
    vi.mocked(fetchAdminUsers).mockResolvedValue(populatedOverview);

    render(<AdminUsersPanel />);

    expect(await screen.findByText('Maya Patel')).toBeInTheDocument();
    expect(screen.getByText('Samira Khan')).toBeInTheDocument();
    expect(screen.getByText('KA-01-1234')).toBeInTheDocument();
    expect(screen.getByText('1 verified · 0 pending')).toBeInTheDocument();
    expect(screen.queryByText('Declined Co')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Operators' }));
    expect(screen.queryByText('Maya Patel')).not.toBeInTheDocument();
    expect(screen.getByText('Samira Khan')).toBeInTheDocument();
    expect(screen.queryByText('Declined Co')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Show declined applications (1)' }));
    expect(screen.getByText('Declined Co')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Buses' }));
    expect(screen.getByText('KA-01-1234')).toBeInTheDocument();
    expect(screen.getByText('40 seats')).toBeInTheDocument();
  });
});
