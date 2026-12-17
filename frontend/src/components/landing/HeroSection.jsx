import { lazy, Suspense, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import gsap from 'gsap';
import {
  ArrowRight,
  Cpu,
  GitBranch,
  Info,
  Layers,
  ShieldCheck,
  Sparkles,
  Terminal,
} from 'lucide-react';
import Button from '../common/Button';
import Badge from '../common/Badge';
import { useAuth } from '../../hooks/useAuth';
import { isValidGitHubRepoUrl } from '../../utils/formatters';
import { prefersReducedMotion, supportsWebGL } from '../../utils/webgl';

const HeroCodeNetwork3D = lazy(() => import('../three/HeroCodeNetwork3D'));

export default function HeroSection() {
  const { isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [repoUrl, setRepoUrl] = useState('');
  const [notice, setNotice] = useState(null);
  const heroRootRef = useRef(null);
  const shouldLoad3D = supportsWebGL() && !prefersReducedMotion();

  useEffect(() => {
    if (prefersReducedMotion() || !heroRootRef.current) {
      return undefined;
    }
    const ctx = gsap.context(() => {
      gsap.from('.hero-stagger', {
        y: 22,
        opacity: 0,
        duration: 0.65,
        stagger: 0.08,
        ease: 'power3.out',
        clearProps: 'transform,opacity',
      });
    }, heroRootRef);
    return () => ctx.revert();
  }, []);

  const handleAnalyzeAttempt = (event) => {
    event.preventDefault();
    const trimmed = repoUrl.trim();
    if (trimmed && !isValidGitHubRepoUrl(trimmed)) {
      setNotice({
        tone: 'warn',
        message:
          'Enter a valid public GitHub repository URL (e.g. https://github.com/spring-projects/spring-petclinic).',
      });
      return;
    }

    if (isAuthenticated) {
      const target = trimmed
        ? `/dashboard?repoUrl=${encodeURIComponent(trimmed)}`
        : '/dashboard';
      navigate(target);
      return;
    }

    if (trimmed) {
      navigate('/sign-in', {
        state: {
          from: { pathname: `/dashboard` },
          pendingRepoUrl: trimmed,
        },
      });
      return;
    }

    navigate('/workspace/sample');
  };

  return (
    <section
      ref={heroRootRef}
      className="relative overflow-hidden border-b border-slate-800/75"
    >
      {/* Top atmospheric cyan + violet lighting */}
      <div
        className="pointer-events-none absolute -top-28 left-1/4 h-[420px] w-[540px] -translate-x-1/2 rounded-full bg-cyan-500/12 blur-[120px]"
        aria-hidden="true"
      />
      <div
        className="pointer-events-none absolute -top-20 right-0 h-[440px] w-[520px] rounded-full bg-violet-600/14 blur-[130px]"
        aria-hidden="true"
      />

      <div className="relative mx-auto max-w-7xl px-4 pb-16 pt-12 sm:px-6 sm:pb-24 sm:pt-16 lg:px-8 lg:pt-20">
        <div className="grid items-center gap-10 lg:grid-cols-12 lg:gap-12">
          {/* Left Column: Typography + Action Console */}
          <div className="lg:col-span-7">
            <div className="hero-stagger mb-6 inline-flex flex-wrap items-center gap-2">
              <Badge variant="cyan" className="px-3 py-1">
                <Layers className="h-3.5 w-3.5" />
                Navigate the Code. Understand the System.
              </Badge>
              <Badge variant="accent" className="px-2.5 py-1">
                <Sparkles className="h-3 w-3" />
                AST + RAG + Docs
              </Badge>
            </div>

            <h1 className="hero-stagger font-display text-3xl font-bold tracking-tight text-atlas-text sm:text-5xl lg:text-[3.5rem] lg:leading-[1.06]">
              Understand Any Codebase.{' '}
              <span className="bg-gradient-to-r from-cyan-600 via-blue-600 to-violet-600 bg-clip-text text-transparent dark:from-cyan-300 dark:via-blue-400 dark:to-violet-400">
                Before Writing a Single Line.
              </span>
            </h1>

            <p className="hero-stagger mt-5 max-w-2xl text-base leading-relaxed text-slate-300/90 sm:text-lg">
              Turn unfamiliar GitHub repositories into interactive architecture maps, searchable
              code intelligence, and AI-powered developer guides.
            </p>

            {/* Interactive GitHub Repository Launcher */}
            <form
              onSubmit={handleAnalyzeAttempt}
              className="hero-stagger atlas-glass mt-8 max-w-2xl rounded-2xl p-2"
            >
              <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
                <div className="relative flex-1">
                  <GitBranch className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-cyan-400/80" />
                  <input
                    type="url"
                    value={repoUrl}
                    onChange={(e) => {
                      setRepoUrl(e.target.value);
                      if (notice) setNotice(null);
                    }}
                    placeholder="https://github.com/spring-projects/spring-petclinic"
                    aria-label="Public GitHub repository URL"
                    className="h-11 w-full rounded-xl border border-transparent bg-[#04070D]/80 pl-10 pr-3 font-mono text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/40 focus:outline-none sm:text-sm"
                  />
                </div>

                <Button type="submit" variant="primary" size="lg" className="h-11 shrink-0 rounded-xl px-5">
                  <Cpu className="h-4 w-4" />
                  <span>{isAuthenticated ? 'Connect & Analyze' : 'Analyze Repository'}</span>
                  <ArrowRight className="h-4 w-4" />
                </Button>
              </div>
            </form>

            {notice && (
              <div
                role="status"
                className={`mt-3 flex max-w-2xl items-start gap-2.5 rounded-xl border px-4 py-2.5 text-xs ${
                  notice.tone === 'warn'
                    ? 'border-amber-500/35 bg-amber-500/10 text-amber-200'
                    : 'border-cyan-500/35 bg-cyan-500/10 text-cyan-200'
                }`}
              >
                <Info className="mt-0.5 h-4 w-4 shrink-0" />
                <span>{notice.message}</span>
              </div>
            )}

            <div className="hero-stagger mt-6 flex flex-wrap items-center gap-3">
              <Button to="/workspace/sample" variant="secondary" size="lg" className="rounded-xl">
                Explore Sample Project
                <ArrowRight className="h-4 w-4 text-cyan-400" />
              </Button>
              {!isAuthenticated && (
                <Button to="/register" variant="ghost" size="lg" className="rounded-xl">
                  Create Developer Account
                </Button>
              )}
            </div>

            <div className="hero-stagger mt-7 flex flex-wrap items-center gap-x-6 gap-y-2 border-t border-slate-800/70 pt-5 font-mono text-xs text-slate-400">
              <span className="inline-flex items-center gap-2">
                <Terminal className="h-3.5 w-3.5 text-cyan-400" />
                Java 21 &amp; Spring Boot AST
              </span>
              <span className="inline-flex items-center gap-2">
                <ShieldCheck className="h-3.5 w-3.5 text-violet-400" />
                Encrypted BYOK AI (Gemini / OpenAI / Groq)
              </span>
            </div>
          </div>

          {/* Right Column: Cinematic Interactive 3D Code-Intelligence Network */}
          <div className="hero-stagger lg:col-span-5">
            <div className="atlas-glass relative overflow-hidden rounded-2xl p-3">
              <div className="flex items-center justify-between border-b border-slate-800/80 px-3 py-2 text-[11px]">
                <div className="flex items-center gap-2 font-mono text-cyan-300">
                  <span className="h-2 w-2 rounded-full bg-cyan-400 shadow-[0_0_8px_rgba(34,211,238,0.9)]" />
                  <span>TOPOLOGY ENGINE · 3D</span>
                </div>
                <span className="font-mono text-slate-400">Drag to orbit</span>
              </div>

              <div className="relative h-[320px] w-full sm:h-[380px]">
                {shouldLoad3D ? (
                  <Suspense
                    fallback={
                      <div className="flex h-full items-center justify-center font-mono text-xs text-slate-400">
                        Initializing 3D Topology...
                      </div>
                    }
                  >
                    <HeroCodeNetwork3D className="h-full w-full" />
                  </Suspense>
                ) : (
                  <div className="flex h-full flex-col items-center justify-center rounded-xl border border-slate-800/70 bg-slate-950/60 p-6 text-center font-mono text-xs text-slate-400">
                    <Layers className="mb-2 h-6 w-6 text-cyan-400" />
                    <span>Static Topology Preview (WebGL disabled or reduced motion enabled)</span>
                  </div>
                )}

                {/* HUD Telemetry Overlay Pills */}
                <div className="pointer-events-none absolute bottom-3 left-3 right-3 flex flex-wrap items-center justify-between gap-2">
                  <div className="rounded-lg border border-slate-700/70 bg-[#04070D]/80 px-2.5 py-1 font-mono text-[10px] text-slate-300 backdrop-blur-md">
                    AST Nodes: <span className="text-cyan-300">Classes · Services · Repos</span>
                  </div>
                  <div className="rounded-lg border border-violet-500/30 bg-[#04070D]/80 px-2.5 py-1 font-mono text-[10px] text-violet-300 backdrop-blur-md">
                    Citation-Verified RAG
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
