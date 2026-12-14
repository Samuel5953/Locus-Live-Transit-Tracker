import { useEffect, useState, type FormEvent } from 'react';
import PasswordField from './PasswordField';
import {
  changeMyPassword,
  updateMyProfile,
  verifyCurrentPassword,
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

  const [passwordModalOpen, setPasswordModalOpen] = useState(false);
  const [passwordStage, setPasswordStage] = useState<1 | 2>(1);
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

  useEffect(() => {
    if (!passwordModalOpen) {
      return;
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        closeModal();
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [passwordModalOpen]);

  if (user.role === 'ADMIN') {
    return null;
  }

  function openModal() {
    setPasswordStage(1);
    setCurrentPassword('');
    setNewPassword('');
    setConfirmPassword('');
    setPasswordError(null);
    setPasswordModalOpen(true);
  }

  function closeModal() {
    setPasswordModalOpen(false);
    setPasswordStage(1);
    setCurrentPassword('');
    setNewPassword('');
    setConfirmPassword('');
    setPasswordError(null);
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

  async function verifyStep(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPasswordError(null);
    setPasswordBusy(true);

    try {
      await verifyCurrentPassword(currentPassword);
      setPasswordStage(2);
    } catch (caught) {
      setPasswordError(caught instanceof Error ? caught.message : 'Current password is incorrect');
    } finally {
      setPasswordBusy(false);
    }
  }

  async function saveNewPassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPasswordError(null);

    if (newPassword !== confirmPassword) {
      setPasswordError('New password and retyped password do not match.');
      return;
    }

    setPasswordBusy(true);
    try {
      await changeMyPassword({
        currentPassword,
        newPassword,
      });
      closeModal();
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
              <span>
                <strong>Application status:</strong>{' '}
                {profile.status === 'VERIFIED'
                  ? 'Approved'
                  : profile.status === 'REJECTED'
                    ? 'Declined'
                    : 'Pending approval'}
              </span>
              {profile.status === 'REJECTED' && (
                <span>
                  <strong>Decline reason:</strong>{' '}
                  {profile.rejectionReason?.trim() || 'No specific reason provided'}
                </span>
              )}
            </div>
          )}

          <button type="submit" className="primary-button" disabled={profileBusy}>
            {profileBusy ? 'Saving…' : 'Save details'}
          </button>

          {profileError && <div className="notice notice-error inline">{profileError}</div>}
          {profileNotice && <div className="notice notice-success inline">{profileNotice}</div>}
        </form>

        <div className="fleet-form account-card account-security-card">
          <div>
            <h3>Password & security</h3>
            <p className="panel-subtitle">
              Keep your account protected with a strong password of at least 10 characters.
            </p>
          </div>

          <div className="account-meta-box">
            <span><strong>Account status:</strong> {user.status}</span>
            <span><strong>Email:</strong> {user.email}</span>
          </div>

          <button type="button" className="primary-button" onClick={openModal}>
            Change password
          </button>

          {passwordNotice && <div className="notice notice-success inline">{passwordNotice}</div>}
        </div>
      </div>

      {passwordModalOpen && (
        <div
          className="modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-label="Change password"
          onClick={(event) => {
            if (event.target === event.currentTarget) {
              closeModal();
            }
          }}
        >
          <div className="modal-shell">
            <button
              type="button"
              className="icon-button modal-close"
              aria-label="Close change password dialog"
              onClick={closeModal}
            >
              ✕
            </button>

            <div className="auth-card">
              <div className="auth-header">
                <div>
                  <p className="eyebrow">Step {passwordStage} of 2</p>
                  <h2>
                    {passwordStage === 1 ? 'Verify current password' : 'Set new password'}
                  </h2>
                </div>
              </div>

              {passwordStage === 1 ? (
                <form className="auth-form" onSubmit={(event) => void verifyStep(event)}>
                  <PasswordField
                    label="Current password"
                    className="auth-field-full"
                    value={currentPassword}
                    onChange={(event) => setCurrentPassword(event.target.value)}
                    placeholder="Enter your current password"
                    required
                    autoFocus
                    autoComplete="current-password"
                  />

                  <div className="password-modal-actions auth-field-full">
                    <button type="button" className="secondary-button" onClick={closeModal}>
                      Cancel
                    </button>
                    <button type="submit" className="primary-button" disabled={passwordBusy}>
                      {passwordBusy ? 'Checking…' : 'Continue'}
                    </button>
                  </div>
                </form>
              ) : (
                <form className="auth-form" onSubmit={(event) => void saveNewPassword(event)}>
                  <PasswordField
                    label="New password"
                    className="auth-field-full"
                    value={newPassword}
                    onChange={(event) => setNewPassword(event.target.value)}
                    placeholder="Minimum 10 characters"
                    required
                    minLength={10}
                    maxLength={100}
                    autoFocus
                    autoComplete="new-password"
                  />

                  <PasswordField
                    label="Retype new password"
                    className="auth-field-full"
                    value={confirmPassword}
                    onChange={(event) => setConfirmPassword(event.target.value)}
                    placeholder="Retype your new password"
                    required
                    minLength={10}
                    maxLength={100}
                    autoComplete="new-password"
                  />

                  <div className="password-modal-actions auth-field-full">
                    <button
                      type="button"
                      className="secondary-button"
                      onClick={() => {
                        setPasswordStage(1);
                        setNewPassword('');
                        setConfirmPassword('');
                        setPasswordError(null);
                      }}
                    >
                      Back
                    </button>
                    <button type="submit" className="primary-button" disabled={passwordBusy}>
                      {passwordBusy ? 'Updating…' : 'Update password'}
                    </button>
                  </div>
                </form>
              )}

              {passwordError && <div className="notice notice-error inline">{passwordError}</div>}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
