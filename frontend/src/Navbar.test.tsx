import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import Navbar, { type NavItem } from './Navbar';

const items: NavItem[] = [
  { id: 'find-a-bus', label: 'Find & book' },
  { id: 'live-fleet', label: 'Live map' },
];

function renderNavbar(overrides: Partial<Parameters<typeof Navbar>[0]> = {}) {
  const onLogout = vi.fn();
  const onSelect = vi.fn();
  const onOpenNotifications = vi.fn();
  render(
    <Navbar
      items={items}
      activeId="find-a-bus"
      onSelect={onSelect}
      subtitle="Passenger"
      statusLabel="Service offline"
      statusState="up"
      signedIn
      userLabel="Maya Patel"
      roleLabel="Passenger"
      unreadCount={3}
      notificationsActive={false}
      onOpenNotifications={onOpenNotifications}
      checkingSession={false}
      onLogout={onLogout}
      {...overrides}
    />,
  );
  return { onLogout, onSelect, onOpenNotifications };
}

describe('Navbar', () => {
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders navigation items, active state, user initials and notification bell', () => {
    const { onSelect, onOpenNotifications } = renderNavbar();

    const primary = screen.getByRole('navigation', { name: 'Primary' });
    const bookButton = within(primary).getByRole('button', { name: 'Find & book' });
    expect(bookButton).toHaveAttribute('aria-current', 'page');

    const mapButton = within(primary).getByRole('button', { name: 'Live map' });
    expect(mapButton).not.toHaveAttribute('aria-current');
    fireEvent.click(mapButton);
    expect(onSelect).toHaveBeenCalledWith('live-fleet');

    expect(screen.getByText('MP')).toBeInTheDocument();
    expect(screen.getByText('Maya Patel')).toBeInTheDocument();

    const bell = screen.getByRole('button', { name: 'Notifications (3 unread)' });
    fireEvent.click(bell);
    expect(onOpenNotifications).toHaveBeenCalledTimes(1);
  });

  it('hides status pill when service is up and shows it when offline', () => {
    renderNavbar({ statusState: 'up', statusLabel: 'Service offline' });
    expect(screen.queryByText('Service offline')).not.toBeInTheDocument();

    cleanup();
    renderNavbar({ statusState: 'down', statusLabel: 'Service offline' });
    expect(screen.getByText('Service offline')).toBeInTheDocument();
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

  it('omits sign-out and notification bell for signed-out visitors', () => {
    renderNavbar({
      signedIn: false,
      checkingSession: false,
      userLabel: undefined,
      roleLabel: undefined,
      onOpenNotifications: undefined,
    });

    expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Notifications/ })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Open menu' }));
    expect(screen.getByRole('navigation', { name: 'Primary menu' })).toBeInTheDocument();
  });

  it('calls onLogout when signing out', () => {
    const { onLogout } = renderNavbar();

    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(onLogout).toHaveBeenCalledTimes(1);
  });
});
