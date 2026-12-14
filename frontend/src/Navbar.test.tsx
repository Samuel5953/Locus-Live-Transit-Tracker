import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import Navbar, { type NavItem } from './Navbar';

const items: NavItem[] = [
  { id: 'overview', label: 'Overview' },
  { id: 'live-fleet', label: 'Live fleet' },
];

function renderNavbar(overrides: Partial<Parameters<typeof Navbar>[0]> = {}) {
  const onLogout = vi.fn();
  render(
    <Navbar
      items={items}
      statusLabel="Backend online"
      statusUp
      signedIn
      checkingSession={false}
      onLogout={onLogout}
      {...overrides}
    />,
  );
  return { onLogout };
}

describe('Navbar', () => {
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders the primary navigation links', () => {
    renderNavbar();

    const primary = screen.getByRole('navigation', { name: 'Primary' });
    expect(within(primary).getByRole('link', { name: 'Overview' })).toHaveAttribute(
      'href',
      '#overview',
    );
    expect(within(primary).getByRole('link', { name: 'Live fleet' })).toHaveAttribute(
      'href',
      '#live-fleet',
    );
    expect(screen.getByText('Backend online')).toBeInTheDocument();
  });

  it('opens the menu and closes it after choosing a link', () => {
    renderNavbar();

    const toggle = screen.getByRole('button', { name: 'Open menu' });
    expect(toggle).toHaveAttribute('aria-expanded', 'false');

    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    expect(toggle).toHaveAccessibleName('Close menu');

    const menu = screen.getByRole('navigation', { name: 'Primary menu' });
    fireEvent.click(within(menu).getByRole('link', { name: 'Live fleet' }));

    expect(screen.queryByRole('navigation', { name: 'Primary menu' })).not.toBeInTheDocument();
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
  });

  it('closes the menu on Escape', () => {
    renderNavbar();

    fireEvent.click(screen.getByRole('button', { name: 'Open menu' }));
    fireEvent.keyDown(document, { key: 'Escape' });

    expect(screen.queryByRole('navigation', { name: 'Primary menu' })).not.toBeInTheDocument();
  });

  it('shows session state for signed-out visitors and opens the menu', () => {
    renderNavbar({ signedIn: false, checkingSession: false });

    expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
    expect(screen.getByText('Not signed in')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Open menu' }));
    expect(screen.getByRole('navigation', { name: 'Primary menu' })).toBeInTheDocument();
  });

  it('calls onLogout when signing out', () => {
    const { onLogout } = renderNavbar();

    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(onLogout).toHaveBeenCalledTimes(1);
  });
});
