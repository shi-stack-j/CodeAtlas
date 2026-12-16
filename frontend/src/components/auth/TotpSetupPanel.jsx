import { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  Check,
  Clock,
  Copy,
  KeyRound,
  QrCode,
  ShieldCheck,
} from 'lucide-react';
import Button from '../common/Button';

function formatCountdown(seconds) {
  const safe = Math.max(0, Math.floor(seconds));
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

/**
 * Displays a Google Authenticator QR code, copyable manual setup key, and 6-digit verification input.
 * Reused across TOTP registration, dashboard setup, and authenticator replacement.
 */
export default function TotpSetupPanel({
  qrCodeDataUri,
  manualEntryKey,
  issuer = 'CODEATLAS AI',
  expiresInSeconds,
  submitLabel = 'Verify & Enable Authenticator',
  submitting = false,
  errorMessage = '',
  backLabel = 'Back',
  onVerify,
  onBack,
  onClearError,
}) {
  const [code, setCode] = useState('');
  const [localError, setLocalError] = useState('');
  const [copiedKey, setCopiedKey] = useState(false);
  const [expiryLeft, setExpiryLeft] = useState(expiresInSeconds ?? null);
  const deadlineRef = useRef(
    typeof expiresInSeconds === 'number' ? Date.now() + expiresInSeconds * 1000 : null
  );

  useEffect(() => {
    setCode('');
    setLocalError('');
    setCopiedKey(false);
    if (typeof expiresInSeconds === 'number') {
      deadlineRef.current = Date.now() + expiresInSeconds * 1000;
      setExpiryLeft(expiresInSeconds);
    } else {
      deadlineRef.current = null;
      setExpiryLeft(null);
    }
  }, [manualEntryKey, qrCodeDataUri, expiresInSeconds]);

  useEffect(() => {
    if (deadlineRef.current === null) return undefined;

    const syncRemaining = () => {
      if (deadlineRef.current === null) return;
      const next = Math.max(0, Math.ceil((deadlineRef.current - Date.now()) / 1000));
      setExpiryLeft(next);
    };

    const timer = setInterval(syncRemaining, 1000);
    window.addEventListener('focus', syncRemaining);
    document.addEventListener('visibilitychange', syncRemaining);
    return () => {
      clearInterval(timer);
      window.removeEventListener('focus', syncRemaining);
      document.removeEventListener('visibilitychange', syncRemaining);
    };
  }, [manualEntryKey]);

  const handleCopyKey = async () => {
    if (!manualEntryKey) return;
    try {
      await navigator.clipboard.writeText(manualEntryKey);
      setCopiedKey(true);
      setTimeout(() => setCopiedKey(false), 1800);
    } catch {
      // Clipboard API may be blocked in non-HTTPS contexts; manual selection remains available.
    }
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    if (submitting) return;
    if (!/^\d{6}$/.test(code)) {
      setLocalError('Enter the 6-digit code from Google Authenticator.');
      return;
    }
    if (expiryLeft === 0) {
      setLocalError('Setup session has expired. Please restart setup.');
      return;
    }
    onVerify(code);
  };

  const displayError = localError || errorMessage;

  return (
    <div className="space-y-4">
      <div className="rounded-xl border border-cyan-500/30 bg-cyan-500/10 p-4 text-xs text-slate-200">
        <div className="flex items-start justify-between gap-2">
          <div className="flex items-center gap-2 font-semibold text-white">
            <QrCode className="h-4 w-4 text-cyan-400" />
            <span>Scan with Google Authenticator</span>
          </div>
          {typeof expiryLeft === 'number' && (
            <span
              className={`inline-flex items-center gap-1 font-mono text-[11px] ${
                expiryLeft === 0 ? 'text-rose-400' : 'text-cyan-300'
              }`}
            >
              <Clock className="h-3 w-3" />
              {expiryLeft > 0 ? formatCountdown(expiryLeft) : 'Expired'}
            </span>
          )}
        </div>
        <p className="mt-1 text-slate-300">
          Open Google Authenticator (or any RFC 6238 TOTP app), scan this QR code for{' '}
          <span className="font-mono text-cyan-200">{issuer}</span>, or enter the setup key manually.
        </p>

        {qrCodeDataUri && (
          <div className="mt-4 flex justify-center">
            <div className="rounded-xl border border-slate-700 bg-white p-2.5 shadow-lg">
              <img
                src={qrCodeDataUri}
                alt="Google Authenticator QR Code"
                className="h-44 w-44 rounded"
              />
            </div>
          </div>
        )}

        {manualEntryKey && (
          <div className="mt-4 rounded-lg border border-slate-800 bg-[#04070D]/80 p-2.5">
            <div className="flex items-center justify-between gap-2">
              <span className="text-[11px] uppercase tracking-wider text-slate-400">
                Manual setup key
              </span>
              <button
                type="button"
                onClick={handleCopyKey}
                className="inline-flex items-center gap-1 text-[11px] font-medium text-cyan-300 hover:text-cyan-200"
              >
                {copiedKey ? <Check className="h-3 w-3" /> : <Copy className="h-3 w-3" />}
                {copiedKey ? 'Copied' : 'Copy key'}
              </button>
            </div>
            <p className="mt-1 break-all font-mono text-xs font-semibold tracking-wider text-slate-100 select-all">
              {manualEntryKey}
            </p>
          </div>
        )}
      </div>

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
          <label htmlFor="totp-code-input" className="block text-xs font-medium text-slate-300">
            6-digit authenticator code
          </label>
          <div className="relative mt-1.5">
            <KeyRound className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
            <input
              id="totp-code-input"
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              value={code}
              disabled={submitting}
              onChange={(e) => {
                setCode(e.target.value.replace(/\D/g, '').slice(0, 6));
                if (localError) setLocalError('');
                if (onClearError) onClearError();
              }}
              placeholder="000000"
              className="h-12 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 font-mono text-lg font-semibold tracking-[0.42em] text-slate-100 placeholder:tracking-[0.28em] placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
            />
          </div>
        </div>

        <Button
          type="submit"
          variant="primary"
          size="lg"
          disabled={submitting || code.length !== 6}
          className="w-full rounded-xl"
        >
          <ShieldCheck className="h-4 w-4" />
          {submitting ? 'Verifying code...' : submitLabel}
        </Button>
      </form>

      {onBack && (
        <button
          type="button"
          onClick={onBack}
          disabled={submitting}
          className="inline-flex items-center gap-1.5 text-xs text-slate-400 transition-colors hover:text-slate-200 disabled:opacity-50"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          {backLabel}
        </button>
      )}
    </div>
  );
}
