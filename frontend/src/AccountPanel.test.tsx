import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import AccountPanel from './AccountPanel';
import { changeMyPassword, updateMyProfile, type UserResponse } from './api';

vi.mock('./api', () => ({
  updateMyProfile: vi.fn(),
  changeMyPassword: vi.fn(),
}));

const passengerUser: UserResponse = {
  id: 'u1',
  email: 'maya@example.com',
  fullName: 'Maya Patel',
  phone: '+15550100',
  role: 'PASSENGER',
  status: 'ACTIVE',
  emailVerified: true,
};

describe('AccountPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
  });

  it('renders nothing for ADMIN users', () => {
    const { container } = render(
      <AccountPanel
        user={{ ...passengerUser, role: 'ADMIN' }}
        profile={null}
        onUserUpdated={vi.fn()}
      />,
    );
    expect(container).toBeEmptyDOMElement();
  });

  it('updates user details and supports toggling password fields', async () => {
    const onUserUpdated = vi.fn();
    vi.mocked(updateMyProfile).mockResolvedValue({
      ...passengerUser,
      fullName: 'Maya Lin',
      phone: '+15550200',
    });
    vi.mocked(changeMyPassword).mockResolvedValue(undefined);

    render(<AccountPanel user={passengerUser} profile={null} onUserUpdated={onUserUpdated} />);

    fireEvent.change(screen.getByLabelText('Full name'), { target: { value: 'Maya Lin' } });
    fireEvent.change(screen.getByLabelText('Phone number'), { target: { value: '+15550200' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save details' }));

    await waitFor(() => {
      expect(updateMyProfile).toHaveBeenCalledWith({
        fullName: 'Maya Lin',
        phone: '+15550200',
      });
    });
    expect(onUserUpdated).toHaveBeenCalledWith(expect.objectContaining({ fullName: 'Maya Lin' }));

    const currentPassInput = screen.getByPlaceholderText('Enter current password') as HTMLInputElement;
    fireEvent.click(screen.getByRole('button', { name: 'Show current password' }));
    expect(currentPassInput.type).toBe('text');

    fireEvent.change(currentPassInput, { target: { value: 'OldPassword123!' } });
    fireEvent.change(screen.getByPlaceholderText('Minimum 10 characters'), {
      target: { value: 'NewPassword456!' },
    });
    fireEvent.change(screen.getByPlaceholderText('Re-enter new password'), {
      target: { value: 'NewPassword456!' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Update password' }));

    await waitFor(() => {
      expect(changeMyPassword).toHaveBeenCalledWith({
        currentPassword: 'OldPassword123!',
        newPassword: 'NewPassword456!',
      });
    });
  });
});
