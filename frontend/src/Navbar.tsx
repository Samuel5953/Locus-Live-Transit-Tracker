import { useEffect, useRef, useState } from 'react';

export interface NavItem {
  id: string;
  label: string;
}

interface NavbarProps {
  items: NavItem[];
  activeId?: string;
  onSelect?: (id: string) => void;
  subtitle: string;
  statusLabel: string;
  statusState: 'up' | 'down' | 'loading';
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  signedIn: boolean;
  userLabel?: string;
  roleLabel?: string;
  canOpenAccount?: boolean;
  accountActive?: boolean;
  onOpenAccount?: () => void;
  onOpenAuth?: () => void;
  unreadCount?: number;
  notificationsActive?: boolean;
  onOpenNotifications?: () => void;
  checkingSession: boolean;
  onLogout: () => void;
}

function getInitials(label?: string): string {
  if (!label) {
    return 'SB';
  }
  const clean = label.split('@')[0].trim();
  const parts = clean.split(/[\s._-]+/).filter(Boolean);
  if (parts.length >= 2) {
    return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
  }
  return clean.slice(0, 2).toUpperCase() || 'SB';
}

export default function Navbar({
  items,
  activeId,
  onSelect,
  subtitle,
  statusLabel,
  statusState,
  theme,
  onToggleTheme,
  signedIn,
  userLabel,
  roleLabel,
  canOpenAccount = false,
  accountActive = false,
  onOpenAccount,
  onOpenAuth,
  unreadCount = 0,
  notificationsActive = false,
  onOpenNotifications,
  checkingSession,
  onLogout,
}: NavbarProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const headerRef = useRef<HTMLElement>(null);
  const toggleRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    setMenuOpen(false);
  }, [signedIn, activeId, notificationsActive, accountActive]);

  useEffect(() => {
    if (!menuOpen) {
      return;
    }

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setMenuOpen(false);
        toggleRef.current?.focus();
      }
    };

    const handlePointerDown = (event: PointerEvent) => {
      if (headerRef.current && !headerRef.current.contains(event.target as Node)) {
        setMenuOpen(false);
      }
    };

    document.addEventListener('keydown', handleKeyDown);
    document.addEventListener('pointerdown', handlePointerDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      document.removeEventListener('pointerdown', handlePointerDown);
    };
  }, [menuOpen]);

  function handleNavClick(id: string) {
    setMenuOpen(false);
    if (onSelect) {
      onSelect(id);
      return;
    }
    const target = document.getElementById(id);
    target?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  const userBadgeContent = (
    <>
      <span className="user-avatar" aria-hidden="true">
        {getInitials(userLabel)}
      </span>
      <div className="nav-user-meta">
        <strong>{userLabel ?? 'Account'}</strong>
        {roleLabel && <span>{roleLabel}</span>}
      </div>
    </>
  );

  return (
    <header className="topbar" ref={headerRef}>
      <div className="topbar-inner navbar">
        <a
          className="brand"
          href="#main-content"
          onClick={(event) => {
            if (onSelect && items.length > 0) {
              event.preventDefault();
              handleNavClick(items[0].id);
            }
          }}
        >
          <span className="brand-mark" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none">
              <rect x="4" y="4" width="16" height="14" rx="4" stroke="currentColor" strokeWidth="2.2" />
              <path d="M4 11h16" stroke="currentColor" strokeWidth="2" />
              <circle cx="8" cy="14.5" r="1.2" fill="currentColor" />
              <circle cx="16" cy="14.5" r="1.2" fill="currentColor" />
              <path d="M7 18v2M17 18v2" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" />
            </svg>
          </span>
          <span className="brand-copy">
            <strong>Smart Bus</strong>
            <span>{subtitle}</span>
          </span>
        </a>

        <nav className="nav-dock" aria-label="Primary">
          {items.map((item) => {
            const isActive = activeId ? activeId === item.id : false;
            return (
              <button
                key={item.id}
                type="button"
                className={`nav-link-button ${isActive ? 'active' : ''}`}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => handleNavClick(item.id)}
              >
                {item.label}
              </button>
            );
          })}
        </nav>

        <div className="nav-actions">
          {statusState !== 'up' && (
            <div className={`status-pill ${statusState}`} aria-live="polite">
              <span className="status-dot" />
              <span className="status-text">{statusLabel}</span>
            </div>
          )}

          <button
            type="button"
            className="icon-button theme-toggle"
            aria-label={theme === 'dark' ? 'Switch to day mode' : 'Switch to night mode'}
            aria-pressed={theme === 'dark'}
            title={theme === 'dark' ? 'Day mode' : 'Night mode'}
            onClick={onToggleTheme}
          >
            {theme === 'dark' ? (
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                <circle cx="12" cy="12" r="4.2" stroke="currentColor" strokeWidth="1.9" />
                <path
                  d="M12 2.5v2.2M12 19.3v2.2M4.9 4.9l1.6 1.6M17.5 17.5l1.6 1.6M2.5 12h2.2M19.3 12h2.2M4.9 19.1l1.6-1.6M17.5 6.5l1.6-1.6"
                  stroke="currentColor"
                  strokeWidth="1.9"
                  strokeLinecap="round"
                />
              </svg>
            ) : (
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                <path
                  d="M20.2 14.8A8.5 8.5 0 0 1 9.2 3.8a8.5 8.5 0 1 0 11 11Z"
                  stroke="currentColor"
                  strokeWidth="1.9"
                  strokeLinejoin="round"
                />
              </svg>
            )}
          </button>

          {signedIn && onOpenNotifications && (
            <button
              type="button"
              className={`icon-button bell-button ${notificationsActive ? 'active' : ''}`}
              aria-label={unreadCount > 0 ? `Notifications (${unreadCount} unread)` : 'Notifications'}
              aria-pressed={notificationsActive}
              onClick={() => {
                setMenuOpen(false);
                onOpenNotifications();
              }}
            >
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                <path
                  d="M15 17H5.5a1.5 1.5 0 0 1-1.2-2.4l1.3-1.7a5 5 0 0 0 1-3V9a5.4 5.4 0 0 1 10.8 0v.9a5 5 0 0 0 1 3l1.3 1.7a1.5 1.5 0 0 1-1.2 2.4H15Z"
                  stroke="currentColor"
                  strokeWidth="1.9"
                  strokeLinejoin="round"
                />
                <path
                  d="M10 20a2 2 0 0 0 4 0"
                  stroke="currentColor"
                  strokeWidth="1.9"
                  strokeLinecap="round"
                />
              </svg>
              {unreadCount > 0 && (
                <span className="bell-badge">{unreadCount > 99 ? '99+' : unreadCount}</span>
              )}
            </button>
          )}

          {signedIn ? (
            <div className="nav-user">
              {canOpenAccount && onOpenAccount ? (
                <button
                  type="button"
                  className={`user-chip user-chip-button ${accountActive ? 'active' : ''}`}
                  aria-label="Account settings"
                  aria-current={accountActive ? 'page' : undefined}
                  onClick={() => {
                    setMenuOpen(false);
                    onOpenAccount();
                  }}
                >
                  {userBadgeContent}
                </button>
              ) : (
                <div className="user-chip">{userBadgeContent}</div>
              )}
              <button type="button" className="secondary-button small" onClick={onLogout}>
                Sign out
              </button>
            </div>
          ) : (
            <div className="nav-guest-actions">
              {checkingSession && (
                <span className="status-pill session-pill" aria-live="polite">
                  Restoring session…
                </span>
              )}
              {onOpenAuth && (
                <button type="button" className="primary-button small" onClick={onOpenAuth}>
                  Sign in
                </button>
              )}
            </div>
          )}

          <button
            ref={toggleRef}
            type="button"
            className={`menu-toggle ${menuOpen ? 'open' : ''}`}
            aria-expanded={menuOpen}
            aria-controls="primary-menu"
            aria-label={menuOpen ? 'Close menu' : 'Open menu'}
            onClick={() => setMenuOpen((open) => !open)}
          >
            <span aria-hidden="true" />
            <span aria-hidden="true" />
            <span aria-hidden="true" />
          </button>
        </div>
      </div>

      {menuOpen && (
        <nav id="primary-menu" className="nav-menu" aria-label="Primary menu">
          {signedIn && (
            <div className="nav-menu-user">
              <div className="user-chip">{userBadgeContent}</div>
              <button
                type="button"
                className="secondary-button small"
                onClick={() => {
                  setMenuOpen(false);
                  onLogout();
                }}
              >
                Sign out
              </button>
            </div>
          )}
          {items.map((item) => {
            const isActive = activeId ? activeId === item.id : false;
            return (
              <button
                key={item.id}
                type="button"
                className={`nav-menu-item ${isActive ? 'active' : ''}`}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => handleNavClick(item.id)}
              >
                <span>{item.label}</span>
              </button>
            );
          })}
          {signedIn && onOpenNotifications && (
            <button
              type="button"
              className={`nav-menu-item ${notificationsActive ? 'active' : ''}`}
              aria-current={notificationsActive ? 'page' : undefined}
              onClick={() => {
                setMenuOpen(false);
                onOpenNotifications();
              }}
            >
              <span>Notifications</span>
              {unreadCount > 0 && <span className="nav-badge">{unreadCount}</span>}
            </button>
          )}
          {signedIn && canOpenAccount && onOpenAccount && (
            <button
              type="button"
              className={`nav-menu-item ${accountActive ? 'active' : ''}`}
              aria-current={accountActive ? 'page' : undefined}
              onClick={() => {
                setMenuOpen(false);
                onOpenAccount();
              }}
            >
              <span>Account settings</span>
            </button>
          )}
          {!signedIn && onOpenAuth && (
            <button
              type="button"
              className="nav-menu-item active"
              onClick={() => {
                setMenuOpen(false);
                onOpenAuth();
              }}
            >
              <span>Sign in / Register</span>
            </button>
          )}
          <button
            type="button"
            className="nav-menu-item"
            onClick={() => {
              onToggleTheme();
              setMenuOpen(false);
            }}
          >
            <span>{theme === 'dark' ? 'Switch to day mode' : 'Switch to night mode'}</span>
          </button>
        </nav>
      )}
    </header>
  );
}
