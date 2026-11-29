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
        setNotice('Account created. Sign in to continue.');
        setPassword('');
        setMode('login');
        return;
      }

      onAuthenticated(await login(email, password));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Authentication failed');
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="auth-section">
      <div className="auth-card">
        <div className="auth-header">
          <div>
            <p className="eyebrow">Phase 2 · secure access</p>
            <h2>{mode === 'login' ? 'Sign in to your account' : 'Create an account'}</h2>
          </div>
          <div className="mode-switch">
            <button
              type="button"
              className={mode === 'login' ? 'active' : ''}
              onClick={() => { setMode('login'); setError(null); setNotice(null); }}
            >
              Sign in
            </button>
            <button
              type="button"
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
                  required
                  minLength={2}
                  maxLength={150}
                />
              </label>
              <label>
                Role
                <select value={role} onChange={(event) => setRole(event.target.value as typeof role)}>
                  <option value="PASSENGER">Passenger</option>
                  <option value="OPERATOR">Operator</option>
                </select>
              </label>
              {role === 'OPERATOR' && (
                <>
                  <label>
                    Company name
                    <input
                      value={companyName}
                      onChange={(event) => setCompanyName(event.target.value)}
                      required
                      maxLength={200}
                    />
                  </label>
                  <label>
                    Registration number
                    <input
                      value={registrationNumber}
                      onChange={(event) => setRegistrationNumber(event.target.value)}
                      required
                      maxLength={80}
                    />
                  </label>
                </>
              )}
            </>
          )}

          <label>
            Email
            <input
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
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
              required
              minLength={10}
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            />
          </label>

          <button className="primary-button" type="submit" disabled={busy}>
            {busy ? 'Working…' : mode === 'login' ? 'Sign in' : 'Register'}
          </button>
        </form>

        {error && <div className="notice notice-error inline">{error}</div>}
        {notice && <div className="notice notice-success inline">{notice}</div>}
      </div>

      <div className="auth-notes">
        <h3>Try the role model</h3>
        <p>
          Register as an operator, then sign in with the bootstrap administrator to approve it.
          Passenger and operator routes reject each other with 403.
        </p>
        <p className="panel-footnote">
          Access tokens expire in 15 minutes. Refresh tokens rotate on every use; reusing an old
          one revokes the whole token family.
        </p>
      </div>
    </section>
  );
}
