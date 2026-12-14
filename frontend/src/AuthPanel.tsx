import { useState, type FormEvent } from 'react';
import { login, registerUser, type AuthResponse, type Role } from './api';

interface AuthPanelProps {
  onAuthenticated: (auth: AuthResponse) => void;
}

export default function AuthPanel({ onAuthenticated }: AuthPanelProps) {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [role, setRole] = useState<Extract<Role, 'PASSENGER' | 'OPERATOR'>>('PASSENGER');
  const [companyName, setCompanyName] = useState('');
  const [registrationNumber, setRegistrationNumber] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);

    try {
      if (mode === 'register') {
        await registerUser({
          email,
          password,
          fullName,
          role,
          companyName: role === 'OPERATOR' ? companyName : undefined,
          registrationNumber: role === 'OPERATOR' ? registrationNumber : undefined,
        });
        setNotice(
          role === 'OPERATOR'
            ? 'Account created. Once your operator profile is approved, you can sign in.'
            : 'Account created. Sign in below to book seats and track buses.',
        );
        setPassword('');
        setMode('login');
        return;
      }

      onAuthenticated(await login(email, password));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not sign in');
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="auth-section">
      <div className="auth-card">
        <div className="auth-header">
          <div>
            <p className="eyebrow">{mode === 'login' ? 'Welcome back' : 'Get started'}</p>
            <h2>{mode === 'login' ? 'Sign in to Smart Bus' : 'Create your account'}</h2>
          </div>
          <div className="mode-switch" role="tablist" aria-label="Account action">
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'login'}
              className={mode === 'login' ? 'active' : ''}
              onClick={() => { setMode('login'); setError(null); setNotice(null); }}
            >
              Sign in
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'register'}
              className={mode === 'register' ? 'active' : ''}
              onClick={() => { setMode('register'); setError(null); setNotice(null); }}
            >
              Register
            </button>
          </div>
        </div>

        <form onSubmit={submit} className="auth-form">
          {mode === 'register' && (
            <>
              <label>
                Full name
                <input
                  value={fullName}
                  onChange={(event) => setFullName(event.target.value)}
                  placeholder="Alex Rivera"
                  required
                  minLength={2}
                  maxLength={150}
                />
              </label>
              <label>
                Account type
                <select value={role} onChange={(event) => setRole(event.target.value as typeof role)}>
                  <option value="PASSENGER">Passenger — book rides & track buses</option>
                  <option value="OPERATOR">Operator — manage fleet & routes</option>
                </select>
              </label>
              {role === 'OPERATOR' && (
                <>
                  <label>
                    Company name
                    <input
                      value={companyName}
                      onChange={(event) => setCompanyName(event.target.value)}
                      placeholder="Metro Transit Co."
                      required
                      maxLength={200}
                    />
                  </label>
                  <label>
                    Business registration number
                    <input
                      value={registrationNumber}
                      onChange={(event) => setRegistrationNumber(event.target.value)}
                      placeholder="REG-2026-001"
                      required
                      maxLength={80}
                    />
                  </label>
                </>
              )}
            </>
          )}

          <label>
            Email address
            <input
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              placeholder="you@example.com"
              required
              maxLength={320}
              autoComplete="email"
            />
          </label>
          <label>
            Password
            <input
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              placeholder="At least 10 characters"
              required
              minLength={10}
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            />
          </label>

          <button className="primary-button" type="submit" disabled={busy}>
            {busy ? 'Signing in…' : mode === 'login' ? 'Sign in' : 'Create account'}
          </button>
        </form>

        {error && <div className="notice notice-error inline">{error}</div>}
        {notice && <div className="notice notice-success inline">{notice}</div>}
      </div>

      <aside className="auth-notes">
        <p className="eyebrow">Tailored to you</p>
        <h3>One portal for riders and transit teams</h3>
        <ul className="check-list">
          <li>Passengers can search stops, reserve seats, get digital boarding passes and track buses live.</li>
          <li>Drivers manage scheduled trips, share live route progress and check boarding tickets.</li>
          <li>Operators oversee vehicles, routes, disruption alerts and service insights in real time.</li>
        </ul>
        <p className="panel-footnote">
          {mode === 'register' && role === 'OPERATOR'
            ? 'New operator accounts are reviewed by an administrator before going live.'
            : 'Choose your account type when registering to unlock the right tools automatically.'}
        </p>
      </aside>
    </section>
  );
}
