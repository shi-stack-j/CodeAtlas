import { ArrowRight, CheckCircle2, FileText, Layers, Server } from 'lucide-react';
import Badge from '../components/common/Badge';
import Button from '../components/common/Button';
import { PageTransition } from '../components/common/MotionPrimitives';
import StatusIndicator from '../components/common/StatusIndicator';
import { useBackendHealth } from '../hooks/useBackendHealth';

const CAPABILITIES = [
  {
    phase: 'Foundation & Auth (Phases 1–2)',
    title: 'React 18 Workspace & Stateless JWT Security',
    status: 'Active',
    items: [
      'Obsidian glass UI powered by React 18, Tailwind CSS, Motion, GSAP, and Three.js',
      'BCrypt registration, JWT access tokens in memory, and HttpOnly rotating refresh cookies',
      'Navigable public /workspace/sample preview with preloaded Order Management dataset',
    ],
  },
  {
    phase: 'Intelligence & Visualization (Phases 3–6)',
    title: 'GitHub Ingestion, JavaParser AST, Architecture & Code Explorer',
    status: 'Active',
    items: [
      'Public GitHub HTTPS ingestion with size/binary safety caps persisted in MySQL 8 via Flyway',
      'JavaParser AST extraction of classes, interfaces, enums, records, methods, Spring annotations & dependencies',
      'Interactive React Flow dependency graph deeply linked to read-only syntax-highlighted Code Explorer',
    ],
  },
  {
    phase: 'BYOK AI, RAG & Documentation (Phases 7–9)',
    title: 'Multi-Provider Chat, Grounded RAG Citations & Onboarding Docs',
    status: 'Active',
    items: [
      'AES-256-GCM encrypted Saved keys and memory-only Session keys for Gemini, OpenAI, Groq & Custom endpoints',
      'Hybrid MySQL FULLTEXT + AST symbol + relationship RAG retrieval with SSE streaming and clickable file/line citations',
      'AI Documentation Generator producing Overview, Architecture, API, Database, Setup & Onboarding guides',
    ],
  },
];

export default function DocumentationPage() {
  const health = useBackendHealth();

  return (
    <PageTransition className="mx-auto max-w-5xl px-4 py-14 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-800/80 pb-8">
        <div>
          <Badge variant="cyan">Platform Architecture</Badge>
          <h1 className="mt-3 font-display text-3xl font-bold tracking-tight text-white">
            Architecture &amp; Platform Guide
          </h1>
          <p className="mt-2 max-w-2xl text-sm leading-relaxed text-slate-400">
            Technical overview of the CODEATLAS AI monorepo architecture, security model, backend
            health diagnostics, and codebase intelligence subsystems.
          </p>
        </div>
        <StatusIndicator status={health.status} />
      </div>

      <div className="mt-10 grid gap-6 md:grid-cols-2">
        <div className="atlas-glass atlas-glass-hover rounded-2xl p-6">
          <div className="flex items-center gap-2 font-display text-sm font-semibold text-white">
            <Layers className="h-4 w-4 text-cyan-400" />
            Frontend Architecture
          </div>
          <p className="mt-2 text-sm leading-relaxed text-slate-400">
            Built with React 18 (JavaScript/JSX), Vite, Tailwind CSS, React Flow, Motion, GSAP, and
            Three.js. API communication is centralized under{' '}
            <code className="font-mono text-xs text-cyan-300">src/services/</code> with memory-only
            access token refresh and SSE streaming readers.
          </p>
        </div>

        <div className="atlas-glass atlas-glass-hover rounded-2xl p-6">
          <div className="flex items-center gap-2 font-display text-sm font-semibold text-white">
            <Server className="h-4 w-4 text-violet-400" />
            Backend Service Foundation
          </div>
          <p className="mt-2 text-sm leading-relaxed text-slate-400">
            Java 21 Spring Boot 3.4 Maven application with Spring Security, Spring Data JPA, MySQL
            8, Flyway migrations, JavaParser AST analyzer, and BYOK AI orchestration. Exposes{' '}
            <code className="font-mono text-xs text-cyan-300">GET /api/v1/health</code>.
          </p>
          {health.status === 'online' && health.data && (
            <div className="mt-3 rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-3 font-mono text-xs text-emerald-200">
              status: {health.data.status} · service: {health.data.service} · phase: {health.data.phase}
            </div>
          )}
        </div>
      </div>

      <div className="mt-10">
        <div className="flex items-center gap-2 font-display text-sm font-semibold text-white">
          <FileText className="h-4 w-4 text-cyan-400" />
          Platform Subsystems
        </div>
        <div className="mt-4 space-y-4">
          {CAPABILITIES.map((block) => (
            <div key={block.phase} className="atlas-glass rounded-2xl p-6">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <span className="font-mono text-xs text-cyan-400">{block.phase}</span>
                  <h2 className="mt-1 font-display text-base font-semibold text-white">
                    {block.title}
                  </h2>
                </div>
                <Badge variant="success">{block.status}</Badge>
              </div>
              <ul className="mt-4 space-y-2 text-sm text-slate-400">
                {block.items.map((item) => (
                  <li key={item} className="flex items-start gap-2.5">
                    <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-cyan-400/80" />
                    <span>{item}</span>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      </div>

      <div className="atlas-glass mt-10 flex flex-wrap items-center justify-between gap-4 rounded-2xl p-6">
        <div>
          <h3 className="font-display text-base font-semibold text-white">
            Explore the preloaded Order Management sample workspace
          </h3>
          <p className="mt-1 text-sm text-slate-400">
            Inspect the file tree, architecture graph, source code viewer, and AI preview without signing in.
          </p>
        </div>
        <Button to="/workspace/sample" variant="primary" size="md">
          Open Sample Workspace
          <ArrowRight className="h-4 w-4" />
        </Button>
      </div>
    </PageTransition>
  );
}
