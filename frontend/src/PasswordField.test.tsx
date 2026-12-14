import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import PasswordField from './PasswordField';

describe('PasswordField', () => {
  afterEach(() => {
    cleanup();
  });

  it('toggles password visibility when the show/hide button is clicked', () => {
    render(<PasswordField label="Password" placeholder="Enter password" />);

    const input = screen.getByPlaceholderText('Enter password') as HTMLInputElement;
    const toggle = screen.getByRole('button', { name: 'Show password' });

    expect(input.type).toBe('password');
    expect(toggle).toHaveAttribute('aria-pressed', 'false');

    fireEvent.click(toggle);

    expect(input.type).toBe('text');
    expect(screen.getByRole('button', { name: 'Hide password' })).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(screen.getByRole('button', { name: 'Hide password' }));
    expect(input.type).toBe('password');
  });
});
