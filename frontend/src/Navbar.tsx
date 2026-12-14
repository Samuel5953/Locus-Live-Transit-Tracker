import { useEffect, useRef, useState } from 'react';

export interface NavItem {
  id: string;
  label: string;
}

interface NavbarProps {
  items: NavItem[];
  statusLabel: string;
  statusUp: boolean;
  signedIn: boolean;
  checkingSession: boolean;
  onLogout: () => void;
}

export default function Navbar({
  items,
  statusLabel,
  statusUp,
  signedIn,
  checkingSession,
  onLogout,
}: NavbarProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const headerRef = useRef<HTMLElement>(null);
  const toggleRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    setMenuOpen(false);
  }, [signedIn]);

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

  return (
    <header className="topbar" ref={headerRef}>
      <div className="topbar-inner navbar">
        <div className="brand">
          <span className="brand-mark">SB</span>
          <div>
            <strong>Smart Bus</strong>
            <span>Operations console</span>
          </div>
        </div>

        <nav className="nav-links" aria-label="Primary">
          {items.map((item) => (
            <a key={item.id} href={`#${item.id}`}>
              {item.label}
            </a>
          ))}
        </nav>

        <div className="nav-actions">
          <div className={`status-pill ${statusUp ? 'up' : 'down'}`} aria-live="polite">
            <span className="status-dot" />
            <span className="status-text">{statusLabel}</span>
          </div>
          {signedIn ? (
            <button type="button" className="secondary-button small" onClick={onLogout}>
              Sign out
            </button>
          ) : (
            <span className="status-pill session-pill">
              {checkingSession ? 'Checking session' : 'Not signed in'}
            </span>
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
          {items.map((item) => (
            <a key={item.id} href={`#${item.id}`} onClick={() => setMenuOpen(false)}>
              {item.label}
            </a>
          ))}
        </nav>
      )}
    </header>
  );
}
