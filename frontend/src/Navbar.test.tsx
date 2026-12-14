import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import Navbar, { type NavItem } from './Navbar';

const items: NavItem[] = [
  { id: 'find-a-bus', label: 'Find & book' },
  { id: 'live-fleet', label: 'Live map' },
  { id: 'notifications', label: 'Alerts', badge: 3 },
];

function renderNavbar(overrides: Partial<Parameters<typeof Navbar>[0]> = {}) {
  const onLogout = vi.fn();
  const onSelect = vi.fn();
  render(
    <Navbar
      items={items}
      activeId="find-a-bus"
      onSelect={onSelect}
      subtitle="Passenger"
      statusLabel="Service available"
      statusState="up"
      signedIn
      userLabel="Maya Patel"
      roleLabel="Passenger"
      checkingSession={false}
      onLogout={onLogout}
      {...overrides}
    />,
  );
  return { onLogout, onSelect };
}

describe('Navbar', () => {
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders navigation items, active state and unread alert badge', () => {
    const { onSelect } = renderNavbar();

    const primary = screen.getByRole('navigation', { name: 'Primary' });
    const bookButton = within(primary).getByRole('button', { name: 'Find & book' });
    expect(bookButton).toHaveAttribute('aria-current', 'page');

    const mapButton = within(primary).getByRole('button', { name: 'Live map' });
    expect(mapButton).not.toHaveAttribute('aria-current');
    fireEvent.click(mapButton);
    expect(onSelect).toHaveBeenCalledWith('live-fleet');

    expect(within(primary).getByText('3')).toBeInTheDocument();
    expect(screen.getByText('Maya Patel')).toBeInTheDocument();
  });

  it('hides status pill when service is up and shows it when offline', () => {
    renderNavbar({ statusState: 'up', statusLabel: 'Service available' });
    expect(screen.queryByText('Service available')).not.toBeInTheDocument();

    cleanup();
    renderNavbar({ statusState: 'down', statusLabel: 'Reconnecting' });
    expect(screen.getByText('Reconnecting')).toBeInTheDocument();
  });

  it('opens the mobile menu and closes it after choosing a destination', () => {
    const { onSelect } = renderNavbar();

    const toggle = screen.getByRole('button', { name: 'Open menu' });
    expect(toggle).toHaveAttribute('aria-expanded', 'false');

    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    expect(toggle).toHaveAccessibleName('Close menu');

    const menu = screen.getByRole('navigation', { name: 'Primary menu' });
    fireEvent.click(within(menu).getByRole('button', { name: 'Live map' }));

    expect(onSelect).toHaveBeenCalledWith('live-fleet');
    expect(screen.queryByRole('navigation', { name: 'Primary menu' })).not.toBeInTheDocument();
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
  });

  it('closes the menu on Escape', () => {
    renderNavbar();

    fireEvent.click(screen.getByRole('button', { name: 'Open menu' }));
    fireEvent.keyDown(document, { key: 'Escape' });

    expect(screen.queryByRole('navigation', { name: 'Primary menu' })).not.toBeInTheDocument();
  });

  it('omits sign-out controls for signed-out visitors', () => {
    renderNavbar({ signedIn: false, checkingSession: false, userLabel: undefined, roleLabel: undefined });

    expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Open menu' }));
    expect(screen.getByRole('navigation', { name: 'Primary menu' })).toBeInTheDocument();
  });

  it('calls onLogout when signing out', () => {
    const { onLogout } = renderNavbar();

    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(onLogout).toHaveBeenCalledTimes(1);
  });
});
