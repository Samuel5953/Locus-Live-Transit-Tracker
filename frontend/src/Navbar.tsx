import { useEffect, useRef, useState } from 'react';

export interface NavItem {
  id: string;
  label: string;
  badge?: number;
}

interface NavbarProps {
  items: NavItem[];
  activeId?: string;
  onSelect?: (id: string) => void;
  subtitle: string;
  statusLabel: string;
  statusState: 'up' | 'down' | 'loading';
  signedIn: boolean;
  userLabel?: string;
  roleLabel?: string;
  checkingSession: boolean;
  onLogout: () => void;
}

export default function Navbar({
  items,
  activeId,
  onSelect,
  subtitle,
  statusLabel,
  statusState,
  signedIn,
  userLabel,
  roleLabel,
  checkingSession,
  onLogout,
}: NavbarProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const headerRef = useRef<HTMLElement>(null);
  const toggleRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    setMenuOpen(false);
  }, [signedIn, activeId]);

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

        <nav className="nav-links" aria-label="Primary">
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
                <span>{item.label}</span>
                {item.badge !== undefined && item.badge > 0 && (
                  <span className="nav-badge" aria-label={`${item.badge} unread`}>
                    {item.badge > 99 ? '99+' : item.badge}
                  </span>
                )}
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

          {signedIn ? (
            <div className="nav-user">
              {(userLabel || roleLabel) && (
                <div className="nav-user-meta">
                  {userLabel && <strong>{userLabel}</strong>}
                  {roleLabel && <span>{roleLabel}</span>}
                </div>
              )}
              <button type="button" className="secondary-button small" onClick={onLogout}>
                Sign out
              </button>
            </div>
          ) : (
            checkingSession && (
              <span className="status-pill session-pill" aria-live="polite">
                Restoring session…
              </span>
            )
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
          {signedIn && (userLabel || roleLabel) && (
            <div className="nav-menu-user">
              <div>
                <strong>{userLabel ?? 'Signed in'}</strong>
                {roleLabel && <span>{roleLabel}</span>}
              </div>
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
                {item.badge !== undefined && item.badge > 0 && (
                  <span className="nav-badge">{item.badge > 99 ? '99+' : item.badge}</span>
                )}
              </button>
            );
          })}
        </nav>
      )}
    </header>
  );
}
