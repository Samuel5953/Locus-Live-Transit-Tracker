import { useState, type FormEvent } from 'react';
import PasswordField from './PasswordField';
import { login, registerUser, type AuthResponse, type Role } from './api';

interface AuthPanelProps {
  onAuthenticated: (auth: AuthResponse) => void;
  promptNote?: string | null;
}

export default function AuthPanel({ onAuthenticated, promptNote }: AuthPanelProps) {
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
            ? 'Operator account created. Sign in below to check your approval status while an administrator reviews your request.'
            : 'Account created. Sign in below to continue.',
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
    <div className="auth-card">
      <div className="auth-header">
        <div>
          <p className="eyebrow">{mode === 'login' ? 'Welcome back' : 'Get started'}</p>
          <h2>{mode === 'login' ? 'Sign in' : 'Create account'}</h2>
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

      {promptNote && (
        <div className="notice notice-info inline auth-prompt-note">
          <span>{promptNote}</span>
        </div>
      )}

      <form onSubmit={submit} className="auth-form">
        {mode === 'register' && (
          <>
            <label className="auth-field-full">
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
            <label className="auth-field-full">
              I am signing up as
              <select value={role} onChange={(event) => setRole(event.target.value as typeof role)}>
                <option value="PASSENGER">Passenger — book seats & track buses</option>
                <option value="OPERATOR">Bus operator — manage fleet & routes</option>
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
                  Registration no.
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

        <label className="auth-field-full">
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

        <PasswordField
          label="Password"
          className="auth-field-full"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          placeholder="Minimum 10 characters"
          required
          minLength={10}
          autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
        />

        <button className="primary-button auth-submit" type="submit" disabled={busy}>
          {busy ? 'Signing in…' : mode === 'login' ? 'Sign in' : 'Create account'}
        </button>

        {mode === 'login' && (
          <p className="field-hint auth-field-full">
            Registered drivers: sign in with the email and password created by your bus operator.
          </p>
        )}
      </form>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}
    </div>
  );
}
