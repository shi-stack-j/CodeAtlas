import { useRef, useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  BookOpenCheck,
  Eye,
  EyeOff,
  FolderGit2,
  Lock,
  Mail,
  MessageSquareCode,
  Sparkles,
  User,
} from 'lucide-react';
import OtpVerificationStep from '../components/auth/OtpVerificationStep';
import Button from '../components/common/Button';
import { PageTransition } from '../components/common/MotionPrimitives';
import { useAuth } from '../hooks/useAuth';
import { extractApiError } from '../services/authService';

const WORKFLOW_PILLARS = [
  {
    icon: FolderGit2,
    title: 'Connect Any Public GitHub Repo',
    detail: 'Safe file filtering, size guards, and instant background synchronization.',
  },
  {
    icon: MessageSquareCode,
    title: 'Repository-Grounded RAG Chat',
    detail: 'Hybrid MySQL FULLTEXT + JavaParser AST retrieval with clickable code citations.',
  },
  {
    icon: BookOpenCheck,
    title: 'Automated Onboarding Docs',
    detail: 'Generate Overview, Architecture, API, Database, and Setup Markdown guides.',
  },
];

export default function RegisterPage() {
  const { register, verifyRegistrationOtp, resendOtp, isAuthenticated } = useAuth();
  const navigate = useNavigate();

  const [form, setForm] = useState({
    name: '',
    email: '',
    password: '',
    confirmPassword: '',
  });
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [errorMessage, setErrorMessage] = useState('');
  const [statusMessage, setStatusMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [resending, setResending] = useState(false);
  const [otpChallenge, setOtpChallenge] = useState(null);
  const flowEpochRef = useRef(0);

  if (isAuthenticated) {
    return <Navigate to="/dashboard" replace />;
  }

  const validate = () => {
    const errors = {};
    const trimmedName = form.name.trim();
    const trimmedEmail = form.email.trim();

    if (trimmedName.length < 2 || trimmedName.length > 100) {
      errors.name = 'Full name must be between 2 and 100 characters.';
    }
    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.';
    }
    if (form.password.length < 8 || form.password.length > 72) {
      errors.password = 'Password must be between 8 and 72 characters.';
    }
    if (form.confirmPassword !== form.password) {
      errors.confirmPassword = 'Passwords do not match.';
    }
    return errors;
  };

  const handleChange = (field) => (event) => {
    setForm((prev) => ({ ...prev, [field]: event.target.value }));
    if (fieldErrors[field]) {
      setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
    }
    if (errorMessage) setErrorMessage('');
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) return;
    setErrorMessage('');
    setStatusMessage('');

    const clientErrors = validate();
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }

    const requestEpoch = ++flowEpochRef.current;
    try {
      setSubmitting(true);
      const challenge = await register({
        name: form.name.trim(),
        email: form.email.trim(),
        password: form.password,
      });
      if (flowEpochRef.current !== requestEpoch) return;
      setOtpChallenge(challenge);
      setStatusMessage(challenge.message || 'Verification code sent to your email.');
    } catch (err) {
      if (flowEpochRef.current !== requestEpoch) return;
      const parsed = extractApiError(err, 'Unable to start registration.');
      setFieldErrors(parsed.fieldErrors || {});
      setErrorMessage(parsed.message);
    } finally {
      if (flowEpochRef.current === requestEpoch) {
        setSubmitting(false);
      }
    }
  };

  const handleVerifyOtp = async (otpCode) => {
    if (!otpChallenge || submitting || resending) return;
    setErrorMessage('');
    setStatusMessage('');

    const requestEpoch = flowEpochRef.current;
    try {
      setSubmitting(true);
      await verifyRegistrationOtp({
        challengeId: otpChallenge.challengeId,
        email: otpChallenge.email,
        otp: otpCode,
      });
      if (flowEpochRef.current !== requestEpoch) return;
      navigate('/dashboard', { replace: true });
    } catch (err) {
      if (flowEpochRef.current !== requestEpoch) return;
      const parsed = extractApiError(err, 'Unable to verify email code.');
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
        purpose: 'REGISTER',
      });
      if (flowEpochRef.current !== requestEpoch) return;
      setOtpChallenge((current) =>
        current && current.challengeId === sourceChallengeId ? nextChallenge : current
      );
      setStatusMessage('A fresh 6-digit verification code has been sent.');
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

  return (
    <PageTransition className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-6xl items-center px-4 py-12 sm:px-6 lg:px-8">
      <div className="grid w-full items-stretch gap-8 lg:grid-cols-12">
        {/* Left showcase */}
        <div className="atlas-glass hidden flex-col justify-between rounded-2xl p-8 lg:col-span-6 lg:flex">
          <div>
            <div className="inline-flex items-center gap-2 rounded-full border border-violet-500/35 bg-violet-500/10 px-3 py-1 font-mono text-[11px] text-violet-300">
              <Sparkles className="h-3.5 w-3.5" />
              Developer Onboarding Platform
            </div>
            <h2 className="mt-5 font-display text-2xl font-bold tracking-tight text-white">
              Map any codebase from day one.
            </h2>
            <p className="mt-2.5 text-sm leading-relaxed text-slate-400">
              Create your private workspace backed by MySQL 8, JavaParser AST indexing, and your own
              AI provider credentials.
            </p>

            <div className="mt-8 space-y-4">
              {WORKFLOW_PILLARS.map((item) => {
                const Icon = item.icon;
                return (
                  <div
                    key={item.title}
                    className="flex items-start gap-3.5 rounded-xl border border-slate-800/80 bg-[#04070D]/60 p-4"
                  >
                    <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-violet-500/30 bg-violet-500/10 text-violet-300">
                      <Icon className="h-4 w-4" />
                    </div>
                    <div>
                      <h3 className="text-sm font-semibold text-slate-100">{item.title}</h3>
                      <p className="mt-1 text-xs leading-relaxed text-slate-400">{item.detail}</p>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          <div className="mt-8 flex items-center justify-between border-t border-slate-800/80 pt-5 text-xs text-slate-400">
            <span className="font-mono">Verified Email · BCrypt Hashed</span>
            <Link to="/docs" className="font-medium text-cyan-300 hover:text-cyan-200">
              Architecture Docs
            </Link>
          </div>
        </div>

        {/* Right glass form */}
        <div className="flex items-center justify-center lg:col-span-6">
          <div className="atlas-glass w-full max-w-md rounded-2xl p-7 sm:p-8">
            <div className="mb-6">
              <p className="font-mono text-[11px] uppercase tracking-widest text-violet-400">
                {otpChallenge ? 'Step 2 · Email Verification' : 'Create Account'}
              </p>
              <h1 className="mt-2 font-display text-2xl font-bold tracking-tight text-white">
                {otpChallenge ? 'Verify your email address' : 'Get started with CODEATLAS AI'}
              </h1>
              <p className="mt-1.5 text-sm text-slate-400">
                {otpChallenge
                  ? 'Your account will be created once you verify the 6-digit code.'
                  : 'Create your developer account using a permanent email address.'}
              </p>
            </div>

            {otpChallenge ? (
              <OtpVerificationStep
                challenge={otpChallenge}
                submitLabel="Verify & Create Account"
                submitting={submitting}
                resending={resending}
                errorMessage={errorMessage}
                statusMessage={statusMessage}
                onVerify={handleVerifyOtp}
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
                {errorMessage && (
                  <div
                    role="alert"
                    className="mb-5 flex items-start gap-2.5 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200"
                  >
                    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
                    <span>{errorMessage}</span>
                  </div>
                )}

                <form onSubmit={handleSubmit} className="space-y-4" noValidate>
                  <div>
                    <label htmlFor="register-name" className="block text-xs font-medium text-slate-300">
                      Full name
                    </label>
                    <div className="relative mt-1.5">
                      <User className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                      <input
                        id="register-name"
                        type="text"
                        autoComplete="name"
                        value={form.name}
                        disabled={submitting}
                        onChange={handleChange('name')}
                        placeholder="Jane Developer"
                        className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                      />
                    </div>
                    {fieldErrors.name && (
                      <p className="mt-1 text-xs text-rose-400">{fieldErrors.name}</p>
                    )}
                  </div>

                  <div>
                    <label htmlFor="register-email" className="block text-xs font-medium text-slate-300">
                      Email address
                    </label>
                    <div className="relative mt-1.5">
                      <Mail className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                      <input
                        id="register-email"
                        type="email"
                        autoComplete="email"
                        value={form.email}
                        disabled={submitting}
                        onChange={handleChange('email')}
                        placeholder="you@company.com"
                        className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                      />
                    </div>
                    {fieldErrors.email ? (
                      <p className="mt-1 text-xs text-rose-400">{fieldErrors.email}</p>
                    ) : (
                      <p className="mt-1 text-[11px] text-slate-500">
                        Disposable or temporary email domains are not accepted.
                      </p>
                    )}
                  </div>

                  <div>
                    <label htmlFor="register-password" className="block text-xs font-medium text-slate-300">
                      Password
                    </label>
                    <div className="relative mt-1.5">
                      <Lock className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                      <input
                        id="register-password"
                        type={showPassword ? 'text' : 'password'}
                        autoComplete="new-password"
                        value={form.password}
                        disabled={submitting}
                        onChange={handleChange('password')}
                        placeholder="Minimum 8 characters"
                        className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-10 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword((prev) => !prev)}
                        aria-label={showPassword ? 'Hide password' : 'Show password'}
                        className="absolute right-3 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                      >
                        {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                      </button>
                    </div>
                    {fieldErrors.password && (
                      <p className="mt-1 text-xs text-rose-400">{fieldErrors.password}</p>
                    )}
                  </div>

                  <div>
                    <label
                      htmlFor="register-confirm-password"
                      className="block text-xs font-medium text-slate-300"
                    >
                      Confirm password
                    </label>
                    <div className="relative mt-1.5">
                      <Lock className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                      <input
                        id="register-confirm-password"
                        type={showConfirm ? 'text' : 'password'}
                        autoComplete="new-password"
                        value={form.confirmPassword}
                        disabled={submitting}
                        onChange={handleChange('confirmPassword')}
                        placeholder="Re-enter your password"
                        className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-10 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60"
                      />
                      <button
                        type="button"
                        onClick={() => setShowConfirm((prev) => !prev)}
                        aria-label={showConfirm ? 'Hide confirm password' : 'Show confirm password'}
                        className="absolute right-3 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                      >
                        {showConfirm ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                      </button>
                    </div>
                    {fieldErrors.confirmPassword && (
                      <p className="mt-1 text-xs text-rose-400">{fieldErrors.confirmPassword}</p>
                    )}
                  </div>

                  <Button type="submit" variant="primary" size="lg" disabled={submitting} className="w-full rounded-xl">
                    {submitting ? 'Sending verification code...' : 'Continue with Email OTP'}
                  </Button>
                </form>

                <p className="mt-6 text-center text-xs text-slate-400">
                  Already have an account?{' '}
                  <Link to="/sign-in" className="font-medium text-cyan-300 hover:text-cyan-200">
                    Sign in
                  </Link>
                </p>
              </>
            )}
          </div>
        </div>
      </div>
    </PageTransition>
  );
}
