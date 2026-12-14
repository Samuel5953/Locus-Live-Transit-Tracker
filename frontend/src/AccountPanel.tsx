import { useEffect, useState, type FormEvent } from 'react';
import PasswordField from './PasswordField';
import {
  changeMyPassword,
  updateMyProfile,
  type OperatorProfile,
  type UserResponse,
} from './api';

interface AccountPanelProps {
  user: UserResponse;
  profile: OperatorProfile | UserResponse | null;
  onUserUpdated: (updated: UserResponse) => void;
}

const roleLabels: Record<UserResponse['role'], string> = {
  ADMIN: 'Administrator',
  OPERATOR: 'Operator',
  DRIVER: 'Driver',
  PASSENGER: 'Passenger',
};

export default function AccountPanel({
  user,
  profile,
  onUserUpdated,
}: AccountPanelProps) {
  const [fullName, setFullName] = useState(user.fullName);
  const [phone, setPhone] = useState(user.phone ?? '');
  const [profileBusy, setProfileBusy] = useState(false);
  const [profileError, setProfileError] = useState<string | null>(null);
  const [profileNotice, setProfileNotice] = useState<string | null>(null);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [passwordBusy, setPasswordBusy] = useState(false);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [passwordNotice, setPasswordNotice] = useState<string | null>(null);

  useEffect(() => {
    setFullName(user.fullName);
    setPhone(user.phone ?? '');
  }, [user.fullName, user.phone]);

  if (user.role === 'ADMIN') {
    return null;
  }

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setProfileBusy(true);
    setProfileError(null);
    setProfileNotice(null);

    try {
      const updated = await updateMyProfile({
        fullName: fullName.trim(),
        phone: phone.trim() || undefined,
      });
      onUserUpdated(updated);
      setProfileNotice('Your details have been updated.');
    } catch (caught) {
      setProfileError(caught instanceof Error ? caught.message : 'Could not update your details');
    } finally {
      setProfileBusy(false);
    }
  }

  async function savePassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPasswordError(null);
    setPasswordNotice(null);

    if (newPassword !== confirmPassword) {
      setPasswordError('New password and confirmation do not match.');
      return;
    }

    setPasswordBusy(true);
    try {
      await changeMyPassword({
        currentPassword,
        newPassword,
      });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setPasswordNotice('Your password has been changed.');
    } catch (caught) {
      setPasswordError(caught instanceof Error ? caught.message : 'Could not change password');
    } finally {
      setPasswordBusy(false);
    }
  }

  return (
    <section className="panel account-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Account settings</p>
          <h2>Your profile & security</h2>
          <p className="panel-subtitle">
            Update your personal details or change your password anytime.
          </p>
        </div>
        <span className="tag-badge">{roleLabels[user.role]}</span>
      </div>

      <div className="account-grid">
        <form className="fleet-form account-card" onSubmit={(event) => void saveProfile(event)}>
          <div>
            <h3>Personal details</h3>
            <p className="panel-subtitle">Signed in as {user.email}</p>
          </div>

          <label>
            Full name
            <input
              value={fullName}
              onChange={(event) => setFullName(event.target.value)}
              placeholder="Your full name"
              required
              minLength={2}
              maxLength={150}
            />
          </label>

          <label>
            Phone number
            <input
              type="tel"
              value={phone}
              onChange={(event) => setPhone(event.target.value)}
              placeholder="+1 555 0100"
              maxLength={20}
            />
          </label>

          {profile && 'companyName' in profile && (
            <div className="account-meta-box">
              <span><strong>Company:</strong> {profile.companyName}</span>
              <span><strong>Registration:</strong> {profile.registrationNumber}</span>
              <span><strong>Status:</strong> {profile.status}</span>
            </div>
          )}

          <button type="submit" className="primary-button" disabled={profileBusy}>
            {profileBusy ? 'Saving…' : 'Save details'}
          </button>

          {profileError && <div className="notice notice-error inline">{profileError}</div>}
          {profileNotice && <div className="notice notice-success inline">{profileNotice}</div>}
        </form>

        <form className="fleet-form account-card" onSubmit={(event) => void savePassword(event)}>
          <div>
            <h3>Change password</h3>
            <p className="panel-subtitle">Use at least 10 characters for your new password.</p>
          </div>

          <PasswordField
            label="Current password"
            value={currentPassword}
            onChange={(event) => setCurrentPassword(event.target.value)}
            placeholder="Enter current password"
            required
            autoComplete="current-password"
          />

          <PasswordField
            label="New password"
            value={newPassword}
            onChange={(event) => setNewPassword(event.target.value)}
            placeholder="Minimum 10 characters"
            required
            minLength={10}
            maxLength={100}
            autoComplete="new-password"
          />

          <PasswordField
            label="Confirm new password"
            value={confirmPassword}
            onChange={(event) => setConfirmPassword(event.target.value)}
            placeholder="Re-enter new password"
            required
            minLength={10}
            maxLength={100}
            autoComplete="new-password"
          />

          <button type="submit" className="primary-button" disabled={passwordBusy}>
            {passwordBusy ? 'Updating…' : 'Update password'}
          </button>

          {passwordError && <div className="notice notice-error inline">{passwordError}</div>}
          {passwordNotice && <div className="notice notice-success inline">{passwordNotice}</div>}
        </form>
      </div>
    </section>
  );
}
