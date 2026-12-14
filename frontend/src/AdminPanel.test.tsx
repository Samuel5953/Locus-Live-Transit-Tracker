import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import AdminPanel from './AdminPanel';
import { approveOperator, fetchPendingOperators, rejectOperator } from './api';

vi.mock('./api', () => ({
  fetchPendingOperators: vi.fn(),
  approveOperator: vi.fn(),
  rejectOperator: vi.fn(),
  startDemoTracking: vi.fn(),
}));

const pendingOperator = {
  id: 'op-1',
  userId: 'user-1',
  email: 'fleet@metro.test',
  fullName: 'Samira Khan',
  companyName: 'Metro Transit Co.',
  registrationNumber: 'REG-101',
  status: 'PENDING',
  createdAt: '2026-12-14T10:00:00Z',
};

describe('AdminPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
  });

  it('approves a pending bus operator', async () => {
    vi.mocked(fetchPendingOperators)
      .mockResolvedValueOnce([pendingOperator])
      .mockResolvedValueOnce([]);
    vi.mocked(approveOperator).mockResolvedValue({ ...pendingOperator, status: 'VERIFIED' });

    render(<AdminPanel />);

    expect(await screen.findByText('Metro Transit Co.')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Approve' }));

    await waitFor(() => {
      expect(approveOperator).toHaveBeenCalledWith('op-1');
    });
    expect(await screen.findByText('Approved Metro Transit Co.')).toBeInTheDocument();
  });

  it('declines a pending bus operator with an optional reason', async () => {
    vi.mocked(fetchPendingOperators)
      .mockResolvedValueOnce([pendingOperator])
      .mockResolvedValueOnce([]);
    vi.mocked(rejectOperator).mockResolvedValue(undefined);

    render(<AdminPanel />);

    expect(await screen.findByText('Metro Transit Co.')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Decline' }));
    fireEvent.change(screen.getByLabelText('Reason for declining Metro Transit Co.'), {
      target: { value: 'Invalid registration document' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm decline' }));

    await waitFor(() => {
      expect(rejectOperator).toHaveBeenCalledWith('op-1', 'Invalid registration document');
    });
    expect(await screen.findByText('Declined Metro Transit Co.')).toBeInTheDocument();
  });
});
