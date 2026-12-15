import { Cpu, GitBranch, MessageSquareCode, Share2 } from 'lucide-react';
import { RevealBlock, StaggerContainer, StaggerItem } from '../common/MotionPrimitives';

const STEPS = [
  {
    step: '01',
    title: 'Connect a GitHub Repository.',
    description:
      'Point CODEATLAS AI to any public GitHub repository URL to index eligible source files safely into MySQL.',
    icon: GitBranch,
  },
  {
    step: '02',
    title: 'Analyze Source Code.',
    description:
      'Parse packages, Spring stereotypes, REST endpoints, JPA entities, and dependencies using JavaParser AST analysis.',
    icon: Cpu,
  },
  {
    step: '03',
    title: 'Explore Software Architecture.',
    description:
      'Inspect interactive dependency graphs and jump straight from nodes into syntax-highlighted Code Explorer lines.',
    icon: Share2,
  },
  {
    step: '04',
    title: 'Understand Projects with AI.',
    description:
      'Ask repository-grounded questions via BYOK streaming AI and export comprehensive onboarding Markdown docs.',
    icon: MessageSquareCode,
  },
];

export default function HowItWorksSection() {
  return (
    <section
      id="how-it-works"
      className="relative border-b border-slate-800/75 bg-[#060A15]/60 py-20 sm:py-24"
    >
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <RevealBlock className="max-w-2xl">
          <p className="font-mono text-xs uppercase tracking-widest text-violet-400">
            Deterministic Pipeline
          </p>
          <h2 className="mt-2 font-display text-2xl font-bold tracking-tight text-white sm:text-3xl">
            How CODEATLAS AI works
          </h2>
          <p className="mt-3 text-sm leading-relaxed text-slate-400 sm:text-base">
            From repository URL to architectural clarity in four verifiable stages.
          </p>
        </RevealBlock>

        <div className="relative mt-12">
          {/* Subtle connecting beam on desktop */}
          <div
            className="pointer-events-none absolute left-8 right-8 top-9 hidden h-px bg-gradient-to-r from-cyan-500/40 via-blue-500/40 to-violet-500/40 lg:block"
            aria-hidden="true"
          />

          <StaggerContainer className="grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {STEPS.map((item) => {
              const Icon = item.icon;
              return (
                <StaggerItem key={item.step}>
                  <div className="atlas-glass atlas-glass-hover relative flex h-full flex-col rounded-2xl p-6">
                    <div className="flex items-center justify-between">
                      <span className="inline-flex h-7 items-center rounded-md border border-cyan-500/30 bg-cyan-500/10 px-2.5 font-mono text-xs font-semibold text-cyan-300">
                        STEP {item.step}
                      </span>
                      <div className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-800 bg-[#04070D] text-violet-400">
                        <Icon className="h-4 w-4" />
                      </div>
                    </div>
                    <h3 className="mt-5 font-display text-base font-semibold text-white">
                      {item.title}
                    </h3>
                    <p className="mt-2 text-sm leading-relaxed text-slate-400">
                      {item.description}
                    </p>
                  </div>
                </StaggerItem>
              );
            })}
          </StaggerContainer>
        </div>
      </div>
    </section>
  );
}
