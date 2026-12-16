import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  Calendar,
  CheckCircle2,
  Eye,
  EyeOff,
  FolderGit2,
  KeyRound,
  Lock,
  LogOut,
  Mail,
  QrCode,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  User,
} from 'lucide-react';
import RecoveryCodesPanel from '../components/auth/RecoveryCodesPanel';
import TotpSetupPanel from '../components/auth/TotpSetupPanel';
import Badge from '../components/common/Badge';
import Button from '../components/common/Button';
import { PageTransition } from '../components/common/MotionPrimitives';
import { useAuth } from '../hooks/useAuth';
import {
  activateTotpSetup,
  beginTotpReplacement,
  beginTotpSetup,
  confirmTotpReplacement,
  disableTotp,
  extractApiError,
  fetchTotpStatus,
  regenerateRecoveryCodes,
} from '../services/authService';

export default function ProfilePage() {
  const { user, reloadProfile, updateProfile, changePassword, logout } = useAuth();
  const navigate = useNavigate();

  const [name, setName] = useState(user?.name || '');
  const [loadingProfile, setLoadingProfile] = useState(true);
  const [saving, setSaving] = useState(false);
  const [loggingOut, setLoggingOut] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const [successMessage, setSuccessMessage] = useState('');

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmNewPassword, setConfirmNewPassword] = useState('');
  const [showCurrentPassword, setShowCurrentPassword] = useState(false);
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [changingPassword, setChangingPassword] = useState(false);
  const [passwordError, setPasswordError] = useState('');
  const [passwordSuccess, setPasswordSuccess] = useState('');
  const [passwordFieldErrors, setPasswordFieldErrors] = useState({});

  // Google Authenticator & Recovery Codes state
  const [totpStatus, setTotpStatus] = useState({ enabled: false, remainingRecoveryCodes: 0 });
  const [totpMode, setTotpMode] = useState('IDLE'); // IDLE | SETUP_QR | REPLACE_AUTH | REPLACE_QR | DISABLE_AUTH | REGENERATE_AUTH
  const [totpSetupData, setTotpSetupData] = useState(null);
  const [totpRecoveryCodes, setTotpRecoveryCodes] = useState(null);
  const [totpBusy, setTotpBusy] = useState(false);
  const [totpError, setTotpError] = useState('');
  const [totpSuccess, setTotpSuccess] = useState('');
  const [actionPassword, setActionPassword] = useState('');
  const [actionCode, setActionCode] = useState('');

  const refreshTotpStatus = useCallback(async () => {
    try {
      const status = await fetchTotpStatus();
      setTotpStatus(status);
    } catch {
      // Handled gracefully if profile fails to load.
    }
  }, []);

  useEffect(() => {
    let active = true;

    async function load() {
      try {
        setLoadingProfile(true);
        const [freshUser, totp] = await Promise.all([reloadProfile(), fetchTotpStatus()]);
        if (active && freshUser) {
          setName(freshUser.name);
        }
        if (active && totp) {
          setTotpStatus(totp);
        }
      } catch (err) {
        if (active) {
          const parsed = extractApiError(err, 'Unable to load your profile.');
          setErrorMessage(parsed.message);
        }
      } finally {
        if (active) {
          setLoadingProfile(false);
        }
      }
    }

    load();
    return () => {
      active = false;
    };
  }, [reloadProfile]);

  const handleSave = async (event) => {
    event.preventDefault();
    setErrorMessage('');
    setSuccessMessage('');

    const trimmed = name.trim();
    if (trimmed.length < 2 || trimmed.length > 100) {
      setErrorMessage('Full name must be between 2 and 100 characters.');
      return;
    }

    try {
      setSaving(true);
      const updated = await updateProfile({ name: trimmed });
      setName(updated.name);
      setSuccessMessage('Profile updated successfully.');
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update profile.');
      setErrorMessage(parsed.message);
    } finally {
      setSaving(false);
    }
  };

  const handleLogout = async () => {
    try {
      setLoggingOut(true);
      await logout();
      navigate('/sign-in', { replace: true });
    } finally {
      setLoggingOut(false);
    }
  };

  const handleChangePassword = async (event) => {
    event.preventDefault();
    if (changingPassword) return;
    setPasswordError('');
    setPasswordSuccess('');
    setPasswordFieldErrors({});

    const errors = {};
    if (!currentPassword) {
      errors.currentPassword = 'Current password is required.';
    }
    if (newPassword.length < 8 || newPassword.length > 72) {
      errors.newPassword = 'New password must be between 8 and 72 characters.';
    }
    if (confirmNewPassword !== newPassword) {
      errors.confirmNewPassword = 'New password and confirmation password do not match.';
    }
    if (Object.keys(errors).length > 0) {
      setPasswordFieldErrors(errors);
      return;
    }

    try {
      setChangingPassword(true);
      const response = await changePassword({
        currentPassword,
        newPassword,
        confirmNewPassword,
      });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmNewPassword('');
      setPasswordSuccess(
        response?.message || 'Password changed successfully. Previous sessions have been revoked.'
      );
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to change password.');
      setPasswordFieldErrors(parsed.fieldErrors || {});
      setPasswordError(parsed.message);
    } finally {
      setChangingPassword(false);
    }
  };

  const resetTotpFlow = () => {
    setTotpMode('IDLE');
    setTotpSetupData(null);
    setActionPassword('');
    setActionCode('');
    setTotpError('');
  };

  const handleStartTotpSetup = async () => {
    if (totpBusy) return;
    setTotpError('');
    setTotpSuccess('');
    setTotpRecoveryCodes(null);
    try {
      setTotpBusy(true);
      const setup = await beginTotpSetup();
      setTotpSetupData(setup);
      setTotpMode('SETUP_QR');
    } catch (err) {
      setTotpError(extractApiError(err, 'Unable to start Google Authenticator setup.').message);
    } finally {
      setTotpBusy(false);
    }
  };

  const handleActivateTotp = async (code) => {
    if (totpBusy) return;
    setTotpError('');
    try {
      setTotpBusy(true);
      const result = await activateTotpSetup({ code });
      setTotpSetupData(null);
      setTotpMode('IDLE');
      setTotpRecoveryCodes(result.recoveryCodes || []);
      setTotpSuccess(result.message || 'Google Authenticator enabled.');
      await refreshTotpStatus();
    } catch (err) {
      setTotpError(extractApiError(err, 'Unable to verify authenticator code.').message);
    } finally {
      setTotpBusy(false);
    }
  };

  const handleBeginReplace = async (event) => {
    event.preventDefault();
    if (totpBusy) return;
    setTotpError('');
    setTotpSuccess('');
    if (!actionPassword || !actionCode.trim()) {
      setTotpError('Enter your current password and current authenticator or recovery code.');
      return;
    }
    try {
      setTotpBusy(true);
      const setup = await beginTotpReplacement({
        currentPassword: actionPassword,
        code: actionCode.trim(),
      });
      setActionPassword('');
      setActionCode('');
      setTotpSetupData(setup);
      setTotpMode('REPLACE_QR');
    } catch (err) {
      setTotpError(extractApiError(err, 'Unable to verify current credentials.').message);
    } finally {
      setTotpBusy(false);
    }
  };

  const handleConfirmReplace = async (newCode) => {
    if (totpBusy) return;
    setTotpError('');
    try {
      setTotpBusy(true);
      const result = await confirmTotpReplacement({ code: newCode });
      setTotpSetupData(null);
      setTotpMode('IDLE');
      setTotpRecoveryCodes(result.recoveryCodes || []);
      setTotpSuccess(result.message || 'Google Authenticator replaced successfully.');
      await refreshTotpStatus();
    } catch (err) {
      setTotpError(extractApiError(err, 'Unable to verify new authenticator code.').message);
    } finally {
      setTotpBusy(false);
    }
  };

  const handleDisableTotp = async (event) => {
    event.preventDefault();
    if (totpBusy) return;
    setTotpError('');
    setTotpSuccess('');
    if (!actionPassword || !actionCode.trim()) {
      setTotpError('Enter your current password and current authenticator or recovery code.');
      return;
    }
    try {
      setTotpBusy(true);
      const response = await disableTotp({
        currentPassword: actionPassword,
        code: actionCode.trim(),
      });
      resetTotpFlow();
      setTotpRecoveryCodes(null);
      setTotpSuccess(response?.message || 'Google Authenticator has been disabled.');
      await refreshTotpStatus();
    } catch (err) {
      setTotpError(extractApiError(err, 'Unable to disable Google Authenticator.').message);
    } finally {
      setTotpBusy(false);
    }
  };

  const handleRegenerateCodes = async (event) => {
    event.preventDefault();
    if (totpBusy) return;
    setTotpError('');
    setTotpSuccess('');
    if (!actionPassword || !/^\d{6}$/.test(actionCode.trim())) {
      setTotpError('Enter your current password and a 6-digit authenticator code.');
      return;
    }
    try {
      setTotpBusy(true);
      const response = await regenerateRecoveryCodes({
        currentPassword: actionPassword,
        code: actionCode.trim(),
      });
      resetTotpFlow();
      setTotpRecoveryCodes(response.recoveryCodes || []);
      setTotpSuccess(response.message || 'Recovery codes regenerated.');
      await refreshTotpStatus();
    } catch (err) {
      setTotpError(extractApiError(err, 'Unable to regenerate recovery codes.').message);
    } finally {
      setTotpBusy(false);
    }
  };

  const formattedCreatedAt = user?.createdAt
    ? new Date(user.createdAt).toLocaleDateString(undefined, {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
      })
    : '—';

  return (
    <PageTransition className="mx-auto max-w-4xl px-4 py-12 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-800/80 pb-6">
        <div>
          <p className="font-mono text-xs uppercase tracking-widest text-cyan-400">
            Account Settings
          </p>
          <h1 className="mt-2 font-display text-2xl font-bold tracking-tight text-white sm:text-3xl">
            Developer Profile &amp; Security
          </h1>
          <p className="mt-1 text-sm text-slate-400">
            Manage your CODEATLAS AI identity, password, Google Authenticator, and backup recovery codes.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <Button to="/dashboard" variant="primary" size="md">
            <FolderGit2 className="h-4 w-4" />
            <span>Repositories</span>
          </Button>
          <Button to="/settings/ai" variant="secondary" size="md">
            <KeyRound className="h-4 w-4" />
            <span>AI Settings</span>
          </Button>
          <Button
            variant="secondary"
            size="md"
            onClick={handleLogout}
            disabled={loggingOut}
          >
            <LogOut className="h-4 w-4" />
            <span>{loggingOut ? 'Signing out...' : 'Log out'}</span>
          </Button>
        </div>
      </div>

      {loadingProfile ? (
        <div className="mt-8 flex items-center gap-3 rounded-xl border border-atlas-border bg-atlas-surface p-6 text-sm text-slate-400">
          <div className="h-5 w-5 animate-spin rounded-full border-2 border-slate-700 border-t-blue-400" />
          <span>Loading account details...</span>
        </div>
      ) : (
        <div className="mt-8 grid gap-6 md:grid-cols-12">
          {/* Account Summary Card */}
          <div className="atlas-glass rounded-2xl p-6 md:col-span-5">
            <h2 className="font-mono text-xs font-semibold uppercase tracking-widest text-cyan-400">
              Account Identity
            </h2>

            <dl className="mt-5 space-y-4 text-sm">
              <div>
                <dt className="flex items-center gap-1.5 text-xs text-slate-500">
                  <User className="h-3.5 w-3.5" />
                  <span>Name</span>
                </dt>
                <dd className="mt-1 font-medium text-slate-100">{user?.name || '—'}</dd>
              </div>

              <div>
                <dt className="flex items-center gap-1.5 text-xs text-slate-500">
                  <Mail className="h-3.5 w-3.5" />
                  <span>Email</span>
                </dt>
                <dd className="mt-1 break-all font-mono text-xs text-slate-200">
                  {user?.email || '—'}
                </dd>
              </div>

              <div>
                <dt className="flex items-center gap-1.5 text-xs text-slate-500">
                  <ShieldCheck className="h-3.5 w-3.5" />
                  <span>Role</span>
                </dt>
                <dd className="mt-1.5">
                  <Badge variant="accent">{user?.role || 'USER'}</Badge>
                </dd>
              </div>

              <div>
                <dt className="flex items-center gap-1.5 text-xs text-slate-500">
                  <Calendar className="h-3.5 w-3.5" />
                  <span>Member since</span>
                </dt>
                <dd className="mt-1 text-xs text-slate-300">{formattedCreatedAt}</dd>
              </div>
            </dl>
          </div>

          {/* Profile Edit Form */}
          <div className="atlas-glass rounded-2xl p-6 md:col-span-7">
            <h2 className="font-display text-base font-semibold text-white">Update Profile</h2>
            <p className="mt-1 text-xs text-slate-400">
              Update your display name. Email address and role are managed by account policies.
            </p>

            {errorMessage && (
              <div
                role="alert"
                className="mt-4 flex items-start gap-2.5 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-200"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
                <span>{errorMessage}</span>
              </div>
            )}

            {successMessage && (
              <div
                role="status"
                className="mt-4 flex items-start gap-2.5 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-xs text-emerald-200"
              >
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                <span>{successMessage}</span>
              </div>
            )}

            <form onSubmit={handleSave} className="mt-5 space-y-4">
              <div>
                <label htmlFor="profile-name" className="block text-xs font-medium text-slate-300">
                  Full name
                </label>
                <input
                  id="profile-name"
                  type="text"
                  value={name}
                  onChange={(e) => {
                    setName(e.target.value);
                    if (errorMessage) setErrorMessage('');
                    if (successMessage) setSuccessMessage('');
                  }}
                  className="mt-1.5 h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg px-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none"
                />
              </div>

              <div>
                <label htmlFor="profile-email" className="block text-xs font-medium text-slate-400">
                  Email address (read-only)
                </label>
                <input
                  id="profile-email"
                  type="email"
                  value={user?.email || ''}
                  disabled
                  className="mt-1.5 h-10 w-full cursor-not-allowed rounded-lg border border-slate-800/80 bg-atlas-bg/50 px-3 font-mono text-xs text-slate-500"
                />
              </div>

              <div className="pt-1">
                <Button type="submit" variant="primary" size="md" disabled={saving}>
                  {saving ? 'Saving changes...' : 'Save changes'}
                </Button>
              </div>
            </form>
          </div>

          {/* Authenticator Security Card */}
          <div className="atlas-glass rounded-2xl p-6 md:col-span-12">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <div className="flex items-center gap-2.5">
                  <h2 className="font-display text-base font-semibold text-white">
                    Authenticator Security (Google Authenticator)
                  </h2>
                  <Badge variant={totpStatus.enabled ? 'accent' : 'default'}>
                    {totpStatus.enabled ? 'Enabled' : 'Disabled'}
                  </Badge>
                </div>
                <p className="mt-1 text-xs text-slate-400">
                  Optional TOTP verification for password recovery alongside Email OTP. Remaining
                  backup recovery codes:{' '}
                  <span className="font-mono font-semibold text-slate-200">
                    {totpStatus.enabled ? totpStatus.remainingRecoveryCodes : 0}
                  </span>
                </p>
              </div>
              <span className="inline-flex items-center gap-1.5 rounded-full border border-violet-500/25 bg-violet-500/10 px-3 py-1 font-mono text-[11px] text-violet-300">
                <QrCode className="h-3 w-3" />
                RFC 6238 TOTP
              </span>
            </div>

            {totpError && (
              <div
                role="alert"
                className="mt-4 flex items-start gap-2.5 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-200"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
                <span>{totpError}</span>
              </div>
            )}

            {totpSuccess && (
              <div
                role="status"
                className="mt-4 flex items-start gap-2.5 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-xs text-emerald-200"
              >
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                <span>{totpSuccess}</span>
              </div>
            )}

            {totpRecoveryCodes && (
              <div className="mt-5">
                <RecoveryCodesPanel
                  codes={totpRecoveryCodes}
                  continueLabel="Done, I have saved these codes"
                  onContinue={() => setTotpRecoveryCodes(null)}
                />
              </div>
            )}

            {totpMode === 'SETUP_QR' && totpSetupData && (
              <div className="mt-5 max-w-md">
                <TotpSetupPanel
                  qrCodeDataUri={totpSetupData.qrCodeDataUri}
                  manualEntryKey={totpSetupData.manualEntryKey}
                  issuer={totpSetupData.issuer}
                  submitLabel="Verify & Activate Authenticator"
                  submitting={totpBusy}
                  backLabel="Cancel setup"
                  onVerify={handleActivateTotp}
                  onBack={resetTotpFlow}
                  onClearError={() => setTotpError('')}
                />
              </div>
            )}

            {totpMode === 'REPLACE_QR' && totpSetupData && (
              <div className="mt-5 max-w-md">
                <TotpSetupPanel
                  qrCodeDataUri={totpSetupData.qrCodeDataUri}
                  manualEntryKey={totpSetupData.manualEntryKey}
                  issuer={totpSetupData.issuer}
                  submitLabel="Verify & Replace Authenticator"
                  submitting={totpBusy}
                  backLabel="Cancel replacement (keep existing authenticator)"
                  onVerify={handleConfirmReplace}
                  onBack={resetTotpFlow}
                  onClearError={() => setTotpError('')}
                />
              </div>
            )}

            {(totpMode === 'REPLACE_AUTH' ||
              totpMode === 'DISABLE_AUTH' ||
              totpMode === 'REGENERATE_AUTH') && (
              <form
                onSubmit={
                  totpMode === 'REPLACE_AUTH'
                    ? handleBeginReplace
                    : totpMode === 'DISABLE_AUTH'
                      ? handleDisableTotp
                      : handleRegenerateCodes
                }
                className="mt-5 space-y-4 rounded-xl border border-slate-800/80 bg-[#04070D]/60 p-4"
                noValidate
              >
                <div className="flex items-center gap-2 text-xs font-medium text-slate-200">
                  <ShieldAlert className="h-4 w-4 text-cyan-400" />
                  <span>
                    {totpMode === 'REPLACE_AUTH'
                      ? 'Confirm your current password and current authenticator code to generate a replacement QR code'
                      : totpMode === 'DISABLE_AUTH'
                        ? 'Confirm your current password and authenticator or recovery code to disable Google Authenticator'
                        : 'Confirm your current password and 6-digit authenticator code to regenerate 10 fresh backup recovery codes'}
                  </span>
                </div>

                <div className="grid gap-4 sm:grid-cols-2">
                  <div>
                    <label htmlFor="totp-action-password" className="block text-xs font-medium text-slate-300">
                      Current password
                    </label>
                    <input
                      id="totp-action-password"
                      type="password"
                      autoComplete="current-password"
                      value={actionPassword}
                      disabled={totpBusy}
                      onChange={(e) => {
                        setActionPassword(e.target.value);
                        if (totpError) setTotpError('');
                      }}
                      placeholder="Enter current password"
                      className="mt-1.5 h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg px-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none"
                    />
                  </div>

                  <div>
                    <label htmlFor="totp-action-code" className="block text-xs font-medium text-slate-300">
                      {totpMode === 'REGENERATE_AUTH'
                        ? 'Current 6-digit authenticator code'
                        : 'Current authenticator or recovery code'}
                    </label>
                    <input
                      id="totp-action-code"
                      type="text"
                      autoComplete="one-time-code"
                      value={actionCode}
                      disabled={totpBusy}
                      onChange={(e) => {
                        setActionCode(e.target.value);
                        if (totpError) setTotpError('');
                      }}
                      placeholder={totpMode === 'REGENERATE_AUTH' ? '000000' : '000000 or XXXX-XXXX'}
                      className="mt-1.5 h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg px-3 font-mono text-sm text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none"
                    />
                  </div>
                </div>

                <div className="flex flex-wrap gap-2">
                  <Button type="submit" variant="primary" size="sm" disabled={totpBusy}>
                    {totpBusy
                      ? 'Verifying...'
                      : totpMode === 'REPLACE_AUTH'
                        ? 'Continue to new QR code'
                        : totpMode === 'DISABLE_AUTH'
                          ? 'Disable Authenticator'
                          : 'Regenerate Recovery Codes'}
                  </Button>
                  <Button type="button" variant="ghost" size="sm" disabled={totpBusy} onClick={resetTotpFlow}>
                    Cancel
                  </Button>
                </div>
              </form>
            )}

            {totpMode === 'IDLE' && (
              <div className="mt-5 flex flex-wrap gap-2.5">
                {!totpStatus.enabled ? (
                  <Button type="button" variant="primary" size="md" disabled={totpBusy} onClick={handleStartTotpSetup}>
                    <QrCode className="h-4 w-4" />
                    <span>{totpBusy ? 'Preparing QR...' : 'Set up Google Authenticator'}</span>
                  </Button>
                ) : (
                  <>
                    <Button
                      type="button"
                      variant="secondary"
                      size="sm"
                      disabled={totpBusy}
                      onClick={() => {
                        resetTotpFlow();
                        setTotpSuccess('');
                        setTotpMode('REPLACE_AUTH');
                      }}
                    >
                      <RefreshCw className="h-3.5 w-3.5" />
                      <span>Replace Authenticator</span>
                    </Button>
                    <Button
                      type="button"
                      variant="secondary"
                      size="sm"
                      disabled={totpBusy}
                      onClick={() => {
                        resetTotpFlow();
                        setTotpSuccess('');
                        setTotpMode('REGENERATE_AUTH');
                      }}
                    >
                      <KeyRound className="h-3.5 w-3.5" />
                      <span>Regenerate Recovery Codes</span>
                    </Button>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      disabled={totpBusy}
                      onClick={() => {
                        resetTotpFlow();
                        setTotpSuccess('');
                        setTotpMode('DISABLE_AUTH');
                      }}
                    >
                      <span>Disable Authenticator</span>
                    </Button>
                  </>
                )}
              </div>
            )}
          </div>

          {/* Change Password Card */}
          <div className="atlas-glass rounded-2xl p-6 md:col-span-12">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="font-display text-base font-semibold text-white">Change Password</h2>
                <p className="mt-1 text-xs text-slate-400">
                  Verify your current password to set a new password. Updating your password revokes
                  all previously issued refresh sessions.
                </p>
              </div>
              <span className="inline-flex items-center gap-1.5 rounded-full border border-cyan-500/25 bg-cyan-500/10 px-3 py-1 font-mono text-[11px] text-cyan-300">
                <Lock className="h-3 w-3" />
                BCrypt Protected
              </span>
            </div>

            {passwordError && (
              <div
                role="alert"
                className="mt-4 flex items-start gap-2.5 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-200"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
                <span>{passwordError}</span>
              </div>
            )}

            {passwordSuccess && (
              <div
                role="status"
                className="mt-4 flex items-start gap-2.5 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-xs text-emerald-200"
              >
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                <span>{passwordSuccess}</span>
              </div>
            )}

            <form onSubmit={handleChangePassword} className="mt-5 grid gap-4 md:grid-cols-3" noValidate>
              <div>
                <label htmlFor="current-password" className="block text-xs font-medium text-slate-300">
                  Current password
                </label>
                <div className="relative mt-1.5">
                  <input
                    id="current-password"
                    type={showCurrentPassword ? 'text' : 'password'}
                    autoComplete="current-password"
                    value={currentPassword}
                    disabled={changingPassword}
                    onChange={(e) => {
                      setCurrentPassword(e.target.value);
                      if (passwordFieldErrors.currentPassword) {
                        setPasswordFieldErrors((p) => ({ ...p, currentPassword: undefined }));
                      }
                      if (passwordError) setPasswordError('');
                      if (passwordSuccess) setPasswordSuccess('');
                    }}
                    placeholder="Enter current password"
                    className="h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg pl-3 pr-9 text-sm text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none disabled:opacity-60"
                  />
                  <button
                    type="button"
                    onClick={() => setShowCurrentPassword((prev) => !prev)}
                    aria-label={showCurrentPassword ? 'Hide current password' : 'Show current password'}
                    className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                  >
                    {showCurrentPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {passwordFieldErrors.currentPassword && (
                  <p className="mt-1 text-xs text-rose-400">{passwordFieldErrors.currentPassword}</p>
                )}
              </div>

              <div>
                <label htmlFor="new-password" className="block text-xs font-medium text-slate-300">
                  New password
                </label>
                <div className="relative mt-1.5">
                  <input
                    id="new-password"
                    type={showNewPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={newPassword}
                    disabled={changingPassword}
                    onChange={(e) => {
                      setNewPassword(e.target.value);
                      if (passwordFieldErrors.newPassword) {
                        setPasswordFieldErrors((p) => ({ ...p, newPassword: undefined }));
                      }
                      if (passwordError) setPasswordError('');
                      if (passwordSuccess) setPasswordSuccess('');
                    }}
                    placeholder="Minimum 8 characters"
                    className="h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg pl-3 pr-9 text-sm text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none disabled:opacity-60"
                  />
                  <button
                    type="button"
                    onClick={() => setShowNewPassword((prev) => !prev)}
                    aria-label={showNewPassword ? 'Hide new password' : 'Show new password'}
                    className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                  >
                    {showNewPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {passwordFieldErrors.newPassword && (
                  <p className="mt-1 text-xs text-rose-400">{passwordFieldErrors.newPassword}</p>
                )}
              </div>

              <div>
                <label
                  htmlFor="confirm-new-password"
                  className="block text-xs font-medium text-slate-300"
                >
                  Confirm new password
                </label>
                <div className="relative mt-1.5">
                  <input
                    id="confirm-new-password"
                    type={showConfirmPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={confirmNewPassword}
                    disabled={changingPassword}
                    onChange={(e) => {
                      setConfirmNewPassword(e.target.value);
                      if (passwordFieldErrors.confirmNewPassword) {
                        setPasswordFieldErrors((p) => ({ ...p, confirmNewPassword: undefined }));
                      }
                      if (passwordError) setPasswordError('');
                      if (passwordSuccess) setPasswordSuccess('');
                    }}
                    placeholder="Re-enter new password"
                    className="h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg pl-3 pr-9 text-sm text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none disabled:opacity-60"
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((prev) => !prev)}
                    aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                    className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                  >
                    {showConfirmPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {passwordFieldErrors.confirmNewPassword && (
                  <p className="mt-1 text-xs text-rose-400">{passwordFieldErrors.confirmNewPassword}</p>
                )}
              </div>

              <div className="md:col-span-3 pt-1">
                <Button type="submit" variant="primary" size="md" disabled={changingPassword}>
                  {changingPassword ? 'Updating password...' : 'Update password'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </PageTransition>
  );
}
