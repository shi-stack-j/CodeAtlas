import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  Cpu,
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  Mail,
  Network,
  ShieldCheck,
} from 'lucide-react';
import Button from '../components/common/Button';
import { PageTransition } from '../components/common/MotionPrimitives';
import { useAuth } from '../hooks/useAuth';
import { extractApiError } from '../services/authService';

const HIGHLIGHTS = [
  {
    icon: Cpu,
    title: 'JavaParser AST Intelligence',
    detail: 'Extract classes, interfaces, Spring stereotypes, and methods without executing code.',
  },
  {
    icon: Network,
    title: 'Interactive Architecture Maps',
    detail: 'Visualize structural dependencies and jump directly into Code Explorer lines.',
  },
  {
    icon: KeyRound,
    title: 'Zero-Leakage BYOK Security',
    detail: 'AES-256-GCM encrypted saved keys or memory-only session keys for Gemini, OpenAI & Groq.',
  },
];

export default function SignInPage() {
  const { login, isAuthenticated, isInitializing } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const initialEmail = location.state?.registeredEmail || '';
  const pendingRepoUrl = location.state?.pendingRepoUrl;
  const baseTarget = location.state?.from?.pathname || '/dashboard';
  const redirectTarget =
    pendingRepoUrl && baseTarget === '/dashboard'
      ? `/dashboard?repoUrl=${encodeURIComponent(pendingRepoUrl)}`
      : baseTarget;

  const [email, setEmail] = useState(initialEmail);
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [errorMessage, setErrorMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);

  if (!isInitializing && isAuthenticated) {
    return <Navigate to={redirectTarget} replace />;
  }

  const validate = () => {
    const errors = {};
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      errors.email = 'Enter a valid email address.';
    }
    if (!password) {
      errors.password = 'Password is required.';
    }
    return errors;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) return;
    setErrorMessage('');

    const clientErrors = validate();
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }

    try {
      setSubmitting(true);
      await login({ email: email.trim(), password });
      navigate(redirectTarget, { replace: true });
    } catch (err) {
      const parsed = extractApiError(err, 'Invalid email or password.');
      setFieldErrors(parsed.fieldErrors || {});
      setErrorMessage(parsed.message);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <PageTransition className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-6xl items-center px-4 py-12 sm:px-6 lg:px-8">
      <div className="grid w-full items-stretch gap-8 lg:grid-cols-12">
        {/* Left architectural showcase panel */}
        <div className="atlas-glass hidden flex-col justify-between rounded-2xl p-8 lg:col-span-6 lg:flex">
          <div>
            <div className="inline-flex items-center gap-2 rounded-full border border-cyan-500/30 bg-cyan-500/10 px-3 py-1 font-mono text-[11px] text-cyan-300">
              <ShieldCheck className="h-3.5 w-3.5" />
              Stateless JWT + Refresh Rotation
            </div>
            <h2 className="mt-5 font-display text-2xl font-bold tracking-tight text-white">
              Return to your engineering command surface.
            </h2>
            <p className="mt-2.5 text-sm leading-relaxed text-slate-400">
              Access connected GitHub repositories, dependency topology graphs, citation-verified
              AI conversations, and persisted developer documentation.
            </p>

            <div className="mt-8 space-y-4">
              {HIGHLIGHTS.map((item) => {
                const Icon = item.icon;
                return (
                  <div
                    key={item.title}
                    className="flex items-start gap-3.5 rounded-xl border border-slate-800/80 bg-[#04070D]/60 p-4"
                  >
                    <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-cyan-500/25 bg-cyan-500/10 text-cyan-300">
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
            <span className="font-mono">Want a quick tour first?</span>
            <Link to="/workspace/sample" className="font-medium text-cyan-300 hover:text-cyan-200">
              Open Sample Workspace
            </Link>
          </div>
        </div>

        {/* Right glass authentication form */}
        <div className="flex items-center justify-center lg:col-span-6">
          <div className="atlas-glass w-full max-w-md rounded-2xl p-7 sm:p-8">
            <div className="mb-6">
              <p className="font-mono text-[11px] uppercase tracking-widest text-cyan-400">
                Authentication
              </p>
              <h1 className="mt-2 font-display text-2xl font-bold tracking-tight text-white">
                Sign in to CODEATLAS AI
              </h1>
              <p className="mt-1.5 text-sm text-slate-400">
                Enter your email and password to access your developer workspace.
              </p>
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

            <form onSubmit={handleSubmit} className="space-y-4" noValidate>
              <div>
                <label htmlFor="signin-email" className="block text-xs font-medium text-slate-300">
                  Email address
                </label>
                <div className="relative mt-1.5">
                  <Mail className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                  <input
                    id="signin-email"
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
                <div className="flex items-center justify-between">
                  <label htmlFor="signin-password" className="block text-xs font-medium text-slate-300">
                    Password
                  </label>
                  <Link
                    to="/forgot-password"
                    className="text-xs font-medium text-cyan-300 transition-colors hover:text-cyan-200"
                  >
                    Forgot password?
                  </Link>
                </div>
                <div className="relative mt-1.5">
                  <Lock className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                  <input
                    id="signin-password"
                    type={showPassword ? 'text' : 'password'}
                    autoComplete="current-password"
                    value={password}
                    disabled={submitting}
                    onChange={(e) => {
                      setPassword(e.target.value);
                      if (fieldErrors.password) setFieldErrors((p) => ({ ...p, password: undefined }));
                      if (errorMessage) setErrorMessage('');
                    }}
                    placeholder="Enter your password"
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

              <Button type="submit" variant="primary" size="lg" disabled={submitting} className="w-full rounded-xl">
                {submitting ? 'Signing in...' : 'Sign in'}
              </Button>
            </form>

            <p className="mt-6 text-center text-xs text-slate-400">
              Need an account?{' '}
              <Link to="/register" className="font-medium text-cyan-300 hover:text-cyan-200">
                Create an account
              </Link>
            </p>
          </div>
        </div>
      </div>
    </PageTransition>
  );
}
