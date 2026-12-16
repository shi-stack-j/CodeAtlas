import { useRef, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  Mail,
  QrCode,
  ShieldCheck,
} from 'lucide-react';
import OtpVerificationStep from '../components/auth/OtpVerificationStep';
import Button from '../components/common/Button';
import { PageTransition } from '../components/common/MotionPrimitives';
import { useAuth } from '../hooks/useAuth';
import {
  extractApiError,
  requestPasswordResetOtp,
  resetPassword,
  verifyPasswordResetOtp,
  verifyPasswordResetTotp,
} from '../services/authService';

export default function ForgotPasswordPage() {
  const { resendOtp, isAuthenticated, isInitializing } = useAuth();

  const [recoveryMethod, setRecoveryMethod] = useState('EMAIL_OTP');
  const [email, setEmail] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [otpChallenge, setOtpChallenge] = useState(null);
  const [resetToken, setResetToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmNewPassword, setConfirmNewPassword] = useState('');
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [resetCompleted, setResetCompleted] = useState(false);

  const [fieldErrors, setFieldErrors] = useState({});
  const [errorMessage, setErrorMessage] = useState('');
  const [statusMessage, setStatusMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [resending, setResending] = useState(false);

  const flowEpochRef = useRef(0);

  if (!isInitializing && isAuthenticated) {
    return <Navigate to="/dashboard" replace />;
  }

  const handleRequestEmailOtp = async (event) => {
    event.preventDefault();
    if (submitting) return;
    setErrorMessage('');
    setStatusMessage('');

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setFieldErrors({ email: 'Enter a valid email address.' });
      return;
    }

    const requestEpoch = ++flowEpochRef.current;
    try {
      setSubmitting(true);
      const challenge = await requestPasswordResetOtp({ email: trimmedEmail });
      if (flowEpochRef.current !== requestEpoch) return;
      setOtpChallenge(challenge);
      setStatusMessage(
        challenge.message ||
          'If an account exists for this email address, a verification code has been sent.'
      );
    } catch (err) {
      if (flowEpochRef.current !== requestEpoch) return;
      const parsed = extractApiError(err, 'Unable to initiate password recovery.');
      setFieldErrors(parsed.fieldErrors || {});
      setErrorMessage(parsed.message);
    } finally {
      if (flowEpochRef.current === requestEpoch) {
        setSubmitting(false);
      }
    }
  };

  const handleVerifyEmailOtp = async (otpCode) => {
    if (!otpChallenge || submitting || resending) return;
    setErrorMessage('');
    setStatusMessage('');

    const requestEpoch = flowEpochRef.current;
    try {
      setSubmitting(true);
      const result = await verifyPasswordResetOtp({
        challengeId: otpChallenge.challengeId,
        email: otpChallenge.email,
        otp: otpCode,
      });
      if (flowEpochRef.current !== requestEpoch) return;
      setResetToken(result.resetToken);
      setStatusMessage(result.message || 'Verification code confirmed. Set your new password.');
    } catch (err) {
      if (flowEpochRef.current !== requestEpoch) return;
      const parsed = extractApiError(err, 'Unable to verify verification code.');
      setErrorMessage(parsed.message);
    } finally {
      if (flowEpochRef.current === requestEpoch) {
        setSubmitting(false);
      }
    }
  };

  const handleVerifyTotpOrRecovery = async (event) => {
    event.preventDefault();
    if (submitting) return;
    setErrorMessage('');
    setStatusMessage('');

    const trimmedEmail = email.trim();
    const trimmedCode = totpCode.trim();
    const errors = {};
    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.';
    }
    if (!trimmedCode) {
      errors.code = 'Enter your 6-digit authenticator code or backup recovery code.';
    }
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    const requestEpoch = ++flowEpochRef.current;
    try {
      setSubmitting(true);
      const result = await verifyPasswordResetTotp({
        email: trimmedEmail,
        code: trimmedCode,
      });
      if (flowEpochRef.current !== requestEpoch) return;
      setResetToken(result.resetToken);
      setStatusMessage(result.message || 'Authenticator verified. Set your new password.');
    } catch (err) {
      if (flowEpochRef.current !== requestEpoch) return;
      const parsed = extractApiError(
        err,
        'Invalid verification code or authenticator is not available for this account.'
      );
      setFieldErrors(parsed.fieldErrors || {});
      setErrorMessage(parsed.message);
    } finally {
      if (flowEpochRef.current === requestEpoch) {
        setSubmitting(false);
      }
    }
  };

  const handleResendOtp = async () => {
    if (!otpChallenge || resending || submitting) return;
    setErrorMessage('');
    setStatusMessage('');

    const requestEpoch = flowEpochRef.current;
    const sourceChallengeId = otpChallenge.challengeId;
    try {
      setResending(true);
      const nextChallenge = await resendOtp({
        challengeId: sourceChallengeId,
        email: otpChallenge.email,
        purpose: 'PASSWORD_RESET',
      });
      if (flowEpochRef.current !== requestEpoch) return;
      setOtpChallenge((current) =>
        current && current.challengeId === sourceChallengeId ? nextChallenge : current
      );
      setStatusMessage(
        nextChallenge.message ||
          'If an account exists for this email address, a fresh verification code has been sent.'
      );
    } catch (err) {
      if (flowEpochRef.current !== requestEpoch) return;
      const parsed = extractApiError(err, 'Unable to resend verification code.');
      setErrorMessage(parsed.message);
    } finally {
      if (flowEpochRef.current === requestEpoch) {
        setResending(false);
      }
    }
  };

  const handleResetPassword = async (event) => {
    event.preventDefault();
    if (!resetToken || submitting) return;
    setErrorMessage('');
    setStatusMessage('');

    const errors = {};
    if (newPassword.length < 8 || newPassword.length > 72) {
      errors.newPassword = 'New password must be between 8 and 72 characters.';
    }
    if (confirmNewPassword !== newPassword) {
      errors.confirmNewPassword = 'Passwords do not match.';
    }
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    const requestEpoch = flowEpochRef.current;
    try {
      setSubmitting(true);
      const response = await resetPassword({
        resetToken,
        newPassword,
        confirmNewPassword,
      });
      if (flowEpochRef.current !== requestEpoch) return;
      setResetToken('');
      setNewPassword('');
      setConfirmNewPassword('');
      setResetCompleted(true);
      setStatusMessage(
        response.message || 'Password reset successfully. You can now sign in with your new password.'
      );
    } catch (err) {
      if (flowEpochRef.current !== requestEpoch) return;
      const parsed = extractApiError(err, 'Unable to reset password.');
      setFieldErrors(parsed.fieldErrors || {});
      setErrorMessage(parsed.message);
    } finally {
      if (flowEpochRef.current === requestEpoch) {
        setSubmitting(false);
      }
    }
  };

  const stepLabel = resetCompleted
    ? 'Recovery Complete'
    : resetToken
      ? 'Step 3 · Set New Password'
      : otpChallenge
        ? 'Step 2 · Email OTP Verification'
        : recoveryMethod === 'TOTP'
          ? 'Step 1 · Authenticator Verification'
          : 'Step 1 · Account Recovery';

  const stepTitle = resetCompleted
    ? 'Password updated'
    : resetToken
      ? 'Create a new password'
      : otpChallenge
        ? 'Verify your email'
        : 'Reset your password';

  const stepSubtitle = resetCompleted
    ? 'All previous sessions have been revoked. Sign in with your new password.'
    : resetToken
      ? 'Choose a strong password (8–72 characters) for your CODEATLAS AI account.'
      : otpChallenge
        ? 'Enter the 6-digit verification code sent to your inbox.'
        : 'Verify using Email OTP or your Google Authenticator / backup recovery code.';

  return (
    <PageTransition className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-6xl items-center justify-center px-4 py-12 sm:px-6 lg:px-8">
      <div className="atlas-glass w-full max-w-md rounded-2xl p-7 sm:p-8">
        <div className="mb-6">
          <div className="inline-flex items-center gap-2 rounded-full border border-violet-500/35 bg-violet-500/10 px-3 py-1 font-mono text-[11px] uppercase tracking-wider text-violet-300">
            <ShieldCheck className="h-3.5 w-3.5" />
            {stepLabel}
          </div>
          <h1 className="mt-3 font-display text-2xl font-bold tracking-tight text-white">
            {stepTitle}
          </h1>
          <p className="mt-1.5 text-sm text-slate-400">{stepSubtitle}</p>
        </div>

        {resetCompleted ? (
          <div className="space-y-5">
            <div
              role="status"
              className="flex items-start gap-2.5 rounded-xl border border-emerald-500/35 bg-emerald-500/10 p-3.5 text-xs text-emerald-200"
            >
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
              <span>{statusMessage}</span>
            </div>

            <Button to="/sign-in" variant="primary" size="lg" className="w-full rounded-xl">
              Continue to Sign in
            </Button>
          </div>
        ) : resetToken ? (
          <>
            {statusMessage && !errorMessage && (
              <div
                role="status"
                className="mb-4 flex items-start gap-2.5 rounded-xl border border-emerald-500/35 bg-emerald-500/10 p-3 text-xs text-emerald-200"
              >
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                <span>{statusMessage}</span>
              </div>
            )}

            {errorMessage && (
              <div
                role="alert"
                className="mb-4 flex items-start gap-2.5 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
                <span>{errorMessage}</span>
              </div>
            )}

            <form onSubmit={handleResetPassword} className="space-y-4" noValidate>
              <div>
                <label htmlFor="reset-new-password" className="block text-xs font-medium text-slate-300">
                  New password
                </label>
                <div className="relative mt-1.5">
                  <Lock className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                  <input
                    id="reset-new-password"
                    type={showNewPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={newPassword}
                    disabled={submitting}
                    onChange={(e) => {
                      setNewPassword(e.target.value);
                      if (fieldErrors.newPassword) {
                        setFieldErrors((p) => ({ ...p, newPassword: undefined }));
                      }
                      if (errorMessage) setErrorMessage('');
                    }}
                    placeholder="Minimum 8 characters"
                    className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-10 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                  />
                  <button
                    type="button"
                    onClick={() => setShowNewPassword((prev) => !prev)}
                    aria-label={showNewPassword ? 'Hide password' : 'Show password'}
                    className="absolute right-3 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                  >
                    {showNewPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {fieldErrors.newPassword && (
                  <p className="mt-1 text-xs text-rose-400">{fieldErrors.newPassword}</p>
                )}
              </div>

              <div>
                <label htmlFor="reset-confirm-password" className="block text-xs font-medium text-slate-300">
                  Confirm new password
                </label>
                <div className="relative mt-1.5">
                  <KeyRound className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                  <input
                    id="reset-confirm-password"
                    type={showConfirmPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={confirmNewPassword}
                    disabled={submitting}
                    onChange={(e) => {
                      setConfirmNewPassword(e.target.value);
                      if (fieldErrors.confirmNewPassword) {
                        setFieldErrors((p) => ({ ...p, confirmNewPassword: undefined }));
                      }
                      if (errorMessage) setErrorMessage('');
                    }}
                    placeholder="Re-enter your new password"
                    className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-10 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((prev) => !prev)}
                    aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                    className="absolute right-3 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                  >
                    {showConfirmPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {fieldErrors.confirmNewPassword && (
                  <p className="mt-1 text-xs text-rose-400">{fieldErrors.confirmNewPassword}</p>
                )}
              </div>

              <Button
                type="submit"
                variant="primary"
                size="lg"
                disabled={submitting}
                className="w-full rounded-xl"
              >
                {submitting ? 'Updating password...' : 'Reset password'}
              </Button>
            </form>
          </>
        ) : otpChallenge ? (
          <OtpVerificationStep
            challenge={otpChallenge}
            submitLabel="Verify Code"
            submitting={submitting}
            resending={resending}
            errorMessage={errorMessage}
            statusMessage={statusMessage}
            onVerify={handleVerifyEmailOtp}
            onResend={handleResendOtp}
            onBack={() => {
              flowEpochRef.current += 1;
              setSubmitting(false);
              setResending(false);
              setOtpChallenge(null);
              setErrorMessage('');
              setStatusMessage('');
            }}
            onClearFeedback={() => {
              if (errorMessage) setErrorMessage('');
            }}
          />
        ) : (
          <>
            <div className="mb-5">
              <span className="block text-xs font-medium text-slate-300">
                Verification method
              </span>
              <div className="mt-2 grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => {
                    setRecoveryMethod('EMAIL_OTP');
                    setFieldErrors({});
                    setErrorMessage('');
                  }}
                  className={`flex items-center justify-center gap-2 rounded-xl border px-3 py-2.5 text-xs font-medium transition-all ${
                    recoveryMethod === 'EMAIL_OTP'
                      ? 'border-cyan-500/60 bg-cyan-500/15 text-cyan-200'
                      : 'border-slate-800 bg-[#04070D]/60 text-slate-400 hover:border-slate-700 hover:text-slate-200'
                  }`}
                >
                  <Mail className="h-3.5 w-3.5" />
                  <span>Email OTP</span>
                </button>

                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => {
                    setRecoveryMethod('TOTP');
                    setFieldErrors({});
                    setErrorMessage('');
                  }}
                  className={`flex items-center justify-center gap-2 rounded-xl border px-3 py-2.5 text-xs font-medium transition-all ${
                    recoveryMethod === 'TOTP'
                      ? 'border-violet-500/60 bg-violet-500/15 text-violet-200'
                      : 'border-slate-800 bg-[#04070D]/60 text-slate-400 hover:border-slate-700 hover:text-slate-200'
                  }`}
                >
                  <QrCode className="h-3.5 w-3.5" />
                  <span>Authenticator</span>
                </button>
              </div>
            </div>

            {errorMessage && (
              <div
                role="alert"
                className="mb-5 flex items-start gap-2.5 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
                <span>{errorMessage}</span>
              </div>
            )}

            {recoveryMethod === 'TOTP' ? (
              <form onSubmit={handleVerifyTotpOrRecovery} className="space-y-4" noValidate>
                <div>
                  <label htmlFor="forgot-totp-email" className="block text-xs font-medium text-slate-300">
                    Registered email address
                  </label>
                  <div className="relative mt-1.5">
                    <Mail className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                    <input
                      id="forgot-totp-email"
                      type="email"
                      autoComplete="email"
                      value={email}
                      disabled={submitting}
                      onChange={(e) => {
                        setEmail(e.target.value);
                        if (fieldErrors.email) setFieldErrors((p) => ({ ...p, email: undefined }));
                        if (errorMessage) setErrorMessage('');
                      }}
                      placeholder="you@company.com"
                      className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                    />
                  </div>
                  {fieldErrors.email && (
                    <p className="mt-1 text-xs text-rose-400">{fieldErrors.email}</p>
                  )}
                </div>

                <div>
                  <label htmlFor="forgot-totp-code" className="block text-xs font-medium text-slate-300">
                    6-digit Authenticator code or Backup Recovery code
                  </label>
                  <div className="relative mt-1.5">
                    <KeyRound className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                    <input
                      id="forgot-totp-code"
                      type="text"
                      autoComplete="one-time-code"
                      value={totpCode}
                      disabled={submitting}
                      onChange={(e) => {
                        setTotpCode(e.target.value);
                        if (fieldErrors.code) setFieldErrors((p) => ({ ...p, code: undefined }));
                        if (errorMessage) setErrorMessage('');
                      }}
                      placeholder="000000 or XXXX-XXXX"
                      className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 font-mono text-sm tracking-wider text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                    />
                  </div>
                  {fieldErrors.code && (
                    <p className="mt-1 text-xs text-rose-400">{fieldErrors.code}</p>
                  )}
                </div>

                <Button
                  type="submit"
                  variant="primary"
                  size="lg"
                  disabled={submitting}
                  className="w-full rounded-xl"
                >
                  {submitting ? 'Verifying authenticator...' : 'Verify & Continue'}
                </Button>
              </form>
            ) : (
              <form onSubmit={handleRequestEmailOtp} className="space-y-4" noValidate>
                <div>
                  <label htmlFor="forgot-email" className="block text-xs font-medium text-slate-300">
                    Registered email address
                  </label>
                  <div className="relative mt-1.5">
                    <Mail className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                    <input
                      id="forgot-email"
                      type="email"
                      autoComplete="email"
                      value={email}
                      disabled={submitting}
                      onChange={(e) => {
                        setEmail(e.target.value);
                        if (fieldErrors.email) setFieldErrors((p) => ({ ...p, email: undefined }));
                        if (errorMessage) setErrorMessage('');
                      }}
                      placeholder="you@company.com"
                      className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                    />
                  </div>
                  {fieldErrors.email && (
                    <p className="mt-1 text-xs text-rose-400">{fieldErrors.email}</p>
                  )}
                </div>

                <Button
                  type="submit"
                  variant="primary"
                  size="lg"
                  disabled={submitting}
                  className="w-full rounded-xl"
                >
                  {submitting ? 'Sending verification code...' : 'Send recovery code'}
                </Button>
              </form>
            )}

            <div className="mt-6 text-center">
              <Link
                to="/sign-in"
                className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-400 transition-colors hover:text-cyan-300"
              >
                <ArrowLeft className="h-3.5 w-3.5" />
                Back to Sign in
              </Link>
            </div>
          </>
        )}
      </div>
    </PageTransition>
  );
}
