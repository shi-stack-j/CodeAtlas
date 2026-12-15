import { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  KeyRound,
  MailCheck,
  RefreshCw,
} from 'lucide-react';
import Button from '../common/Button';

function formatCountdown(seconds) {
  const safe = Math.max(0, Math.floor(seconds));
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

/**
 * Shared 6-digit email OTP verification step used by both Registration and Sign-In flows.
 * Tracks expiry countdown, 60s resend cooldown, and remaining UTC daily OTP quota.
 */
export default function OtpVerificationStep({
  challenge,
  submitLabel,
  submitting,
  resending,
  errorMessage,
  statusMessage,
  onVerify,
  onResend,
  onBack,
  onClearFeedback,
}) {
  const [otp, setOtp] = useState('');
  const [localError, setLocalError] = useState('');
  const initialExpirySeconds = challenge?.expiresInSeconds ?? 300;
  const initialResendSeconds = challenge?.resendAvailableInSeconds ?? 60;
  const [expiryLeft, setExpiryLeft] = useState(initialExpirySeconds);
  const [resendLeft, setResendLeft] = useState(initialResendSeconds);
  const deadlinesRef = useRef({
    expiresAtMs: Date.now() + initialExpirySeconds * 1000,
    resendAtMs: Date.now() + initialResendSeconds * 1000,
  });

  useEffect(() => {
    const expSeconds = challenge?.expiresInSeconds ?? 300;
    const resSeconds = challenge?.resendAvailableInSeconds ?? 60;
    const now = Date.now();
    deadlinesRef.current = {
      expiresAtMs: now + expSeconds * 1000,
      resendAtMs: now + resSeconds * 1000,
    };
    setExpiryLeft(expSeconds);
    setResendLeft(resSeconds);
    setOtp('');
    setLocalError('');
  }, [challenge?.challengeId, challenge?.expiresInSeconds, challenge?.resendAvailableInSeconds]);

  useEffect(() => {
    const syncRemaining = () => {
      const now = Date.now();
      const nextExpiry = Math.max(0, Math.ceil((deadlinesRef.current.expiresAtMs - now) / 1000));
      const nextResend = Math.max(0, Math.ceil((deadlinesRef.current.resendAtMs - now) / 1000));
      setExpiryLeft(nextExpiry);
      setResendLeft(nextResend);
    };

    const timer = setInterval(syncRemaining, 1000);
    window.addEventListener('focus', syncRemaining);
    document.addEventListener('visibilitychange', syncRemaining);
    return () => {
      clearInterval(timer);
      window.removeEventListener('focus', syncRemaining);
      document.removeEventListener('visibilitychange', syncRemaining);
    };
  }, []);

  const handleOtpChange = (event) => {
    const digitsOnly = event.target.value.replace(/\D/g, '').slice(0, 6);
    setOtp(digitsOnly);
    if (localError) setLocalError('');
    if (onClearFeedback) onClearFeedback();
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    if (submitting || resending) return;

    if (!/^\d{6}$/.test(otp)) {
      setLocalError('Enter the 6-digit verification code from your email.');
      return;
    }
    if (expiryLeft === 0) {
      setLocalError('This code has expired. Request a new verification code.');
      return;
    }

    onVerify(otp);
  };

  const remainingDaily = challenge?.remainingDailyQuota ?? 0;
  const dailyLimit = challenge?.dailyLimit ?? 5;
  const displayError = localError || errorMessage;
  const canResend = resendLeft === 0 && remainingDaily > 0 && !resending && !submitting;

  return (
    <div className="space-y-5">
      <div className="rounded-xl border border-cyan-500/30 bg-cyan-500/10 p-3.5 text-xs text-slate-200">
        <div className="flex items-start gap-2.5">
          <MailCheck className="mt-0.5 h-4 w-4 shrink-0 text-cyan-400" />
          <div className="min-w-0">
            <p className="font-medium text-white">Verification code sent</p>
            <p className="mt-0.5 break-all text-slate-300">
              We sent a 6-digit code to <span className="font-mono font-semibold">{challenge.email}</span>.
            </p>
          </div>
        </div>
      </div>

      {statusMessage && !displayError && (
        <div
          role="status"
          className="flex items-start gap-2.5 rounded-xl border border-emerald-500/35 bg-emerald-500/10 p-3 text-xs text-emerald-200"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
          <span>{statusMessage}</span>
        </div>
      )}

      {displayError && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
          <span>{displayError}</span>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-4" noValidate>
        <div>
          <div className="flex items-center justify-between">
            <label htmlFor="otp-code-input" className="block text-xs font-medium text-slate-300">
              6-digit verification code
            </label>
            <span
              className={`inline-flex items-center gap-1 font-mono text-[11px] ${
                expiryLeft === 0 ? 'text-rose-400' : 'text-slate-400'
              }`}
            >
              <Clock className="h-3 w-3" />
              {expiryLeft > 0 ? `Expires in ${formatCountdown(expiryLeft)}` : 'Code expired'}
            </span>
          </div>

          <div className="relative mt-1.5">
            <KeyRound className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
            <input
              id="otp-code-input"
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              autoFocus
              maxLength={6}
              value={otp}
              onChange={handleOtpChange}
              placeholder="000000"
              disabled={submitting || resending}
              className="h-12 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 font-mono text-lg font-semibold tracking-[0.42em] text-slate-100 placeholder:tracking-[0.28em] placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
            />
          </div>
        </div>

        <Button
          type="submit"
          variant="primary"
          size="lg"
          disabled={submitting || resending || otp.length !== 6}
          className="w-full rounded-xl"
        >
          {submitting ? 'Verifying code...' : submitLabel}
        </Button>
      </form>

      <div className="space-y-3 rounded-xl border border-slate-800/80 bg-[#04070D]/60 p-3.5 text-xs">
        <div className="flex items-center justify-between gap-2">
          <span className="text-slate-400">
            Daily OTP emails remaining:{' '}
            <strong className="font-mono text-slate-200">
              {remainingDaily}/{dailyLimit}
            </strong>{' '}
            <span className="text-[11px] text-slate-500">(UTC)</span>
          </span>

          <button
            type="button"
            onClick={onResend}
            disabled={!canResend}
            className="inline-flex items-center gap-1.5 font-medium text-cyan-300 transition-colors hover:text-cyan-200 disabled:cursor-not-allowed disabled:text-slate-500"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${resending ? 'animate-spin' : ''}`} />
            {resending
              ? 'Sending...'
              : remainingDaily === 0
                ? 'Daily limit reached'
                : resendLeft > 0
                  ? `Resend in ${resendLeft}s`
                  : 'Resend code'}
          </button>
        </div>

        {remainingDaily === 0 && (
          <p className="text-[11px] text-amber-300">
            Maximum 5 OTP emails per UTC day reached for this address. Quota resets at 00:00 UTC.
          </p>
        )}

        <button
          type="button"
          onClick={onBack}
          disabled={submitting || resending}
          className="inline-flex items-center gap-1.5 text-slate-400 transition-colors hover:text-slate-200 disabled:opacity-50"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          Use a different email
        </button>
      </div>
    </div>
  );
}
