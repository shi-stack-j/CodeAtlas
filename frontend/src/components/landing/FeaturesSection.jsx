import {
  BookOpenCheck,
  Bot,
  Code2,
  Network,
  Radar,
} from 'lucide-react';
import { RevealBlock, StaggerContainer, StaggerItem } from '../common/MotionPrimitives';

const FEATURES = [
  {
    title: 'Repository Intelligence',
    description:
      'Automatically index packages, modules, entry points, and Spring stereotypes so engineers grasp system boundaries in seconds.',
    icon: Radar,
    tag: 'JavaParser AST',
    accent: 'text-cyan-400 border-cyan-500/30 bg-cyan-500/10',
  },
  {
    title: 'Interactive Architecture Explorer',
    description:
      'Trace controller-to-service-to-repository call paths through an interactive dependency graph instead of clicking blindly across folders.',
    icon: Network,
    tag: 'React Flow',
    accent: 'text-violet-400 border-violet-500/30 bg-violet-500/10',
  },
  {
    title: 'AI Codebase Assistant',
    description:
      'Ask architectural and domain-logic questions grounded in verified repository symbols, relationships, and clickable source citations.',
    icon: Bot,
    tag: 'BYOK RAG + SSE',
    accent: 'text-blue-400 border-blue-500/30 bg-blue-500/10',
  },
  {
    title: 'Integrated Code Explorer',
    description:
      'Jump directly from architecture nodes, RAG citations, or generated docs to syntax-highlighted source views with line locks.',
    icon: Code2,
    tag: 'Symbol Navigation',
    accent: 'text-emerald-400 border-emerald-500/30 bg-emerald-500/10',
  },
  {
    title: 'Developer Onboarding Generator',
    description:
      'Synthesize persisted Project Overview, Architecture, API, Database, Setup, and Onboarding documentation grounded in real code.',
    icon: BookOpenCheck,
    tag: 'Markdown Export',
    accent: 'text-amber-400 border-amber-500/30 bg-amber-500/10',
  },
];

export default function FeaturesSection() {
  return (
    <section id="features" className="border-b border-slate-800/75 py-20 sm:py-24">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <RevealBlock className="max-w-2xl">
          <p className="font-mono text-xs uppercase tracking-widest text-cyan-400">
            Core Capabilities
          </p>
          <h2 className="mt-2 font-display text-2xl font-bold tracking-tight text-white sm:text-3xl">
            Engineered to turn unfamiliar repositories into clear mental models
          </h2>
          <p className="mt-3 text-sm leading-relaxed text-slate-400 sm:text-base">
            Every surface in CODEATLAS AI is designed around how backend and full-stack engineers
            actually read, map, and onboard onto production systems.
          </p>
        </RevealBlock>

        <StaggerContainer className="mt-12 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {FEATURES.map((feature, index) => {
            const Icon = feature.icon;
            return (
              <StaggerItem
                key={feature.title}
                className={index === 0 ? 'sm:col-span-2 lg:col-span-2' : ''}
              >
                <div className="atlas-glass atlas-glass-hover group h-full rounded-2xl p-6">
                  <div className="flex items-center justify-between">
                    <div
                      className={`flex h-11 w-11 items-center justify-center rounded-xl border transition-transform duration-200 group-hover:scale-105 ${feature.accent}`}
                    >
                      <Icon className="h-5 w-5" />
                    </div>
                    <span className="rounded-md border border-slate-800 bg-[#04070D]/80 px-2.5 py-1 font-mono text-[11px] text-slate-400">
                      {feature.tag}
                    </span>
                  </div>
                  <h3 className="mt-5 font-display text-lg font-semibold text-white">
                    {feature.title}
                  </h3>
                  <p className="mt-2 text-sm leading-relaxed text-slate-400">
                    {feature.description}
                  </p>
                </div>
              </StaggerItem>
            );
          })}
        </StaggerContainer>
      </div>
    </section>
  );
}
