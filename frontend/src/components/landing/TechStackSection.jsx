import { ArrowRight, Atom, Coffee, Container, Database, Leaf, Sparkles } from 'lucide-react';
import Button from '../common/Button';
import { RevealBlock, StaggerContainer, StaggerItem } from '../common/MotionPrimitives';

const TECHNOLOGIES = [
  {
    name: 'Java 21',
    detail: 'LTS runtime paired with JavaParser AST structural extraction',
    icon: Coffee,
    color: 'text-amber-400 border-amber-500/25 bg-amber-500/10',
  },
  {
    name: 'Spring Boot 3.4',
    detail: 'Stateless JWT security, SSE streaming, and modular REST APIs',
    icon: Leaf,
    color: 'text-emerald-400 border-emerald-500/25 bg-emerald-500/10',
  },
  {
    name: 'React 18 + Three.js',
    detail: 'Interactive 3D topology, React Flow graphs, Motion & GSAP',
    icon: Atom,
    color: 'text-cyan-400 border-cyan-500/25 bg-cyan-500/10',
  },
  {
    name: 'MySQL 8 + Flyway',
    detail: 'Relational persistence, FULLTEXT RAG retrieval, and schema migrations',
    icon: Database,
    color: 'text-blue-400 border-blue-500/25 bg-blue-500/10',
  },
  {
    name: 'BYOK Multi-Provider AI',
    detail: 'AES-256-GCM encrypted or memory-only Gemini, OpenAI, Groq & Custom AI',
    icon: Sparkles,
    color: 'text-violet-400 border-violet-500/25 bg-violet-500/10',
  },
  {
    name: 'Docker Ready',
    detail: 'Portable full-stack deployment layout for local and cloud runs',
    icon: Container,
    color: 'text-sky-400 border-sky-500/25 bg-sky-500/10',
  },
];

export default function TechStackSection() {
  return (
    <section id="technology" className="py-20 sm:py-24">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <RevealBlock className="flex flex-col items-start justify-between gap-4 sm:flex-row sm:items-end">
          <div className="max-w-2xl">
            <p className="font-mono text-xs uppercase tracking-widest text-cyan-400">
              Platform Foundation
            </p>
            <h2 className="mt-2 font-display text-2xl font-bold tracking-tight text-white sm:text-3xl">
              Built on a proven, production-grade technology stack
            </h2>
          </div>
          <Button to="/workspace/sample" variant="primary" size="md">
            Explore Sample Workspace
            <ArrowRight className="h-4 w-4" />
          </Button>
        </RevealBlock>

        <StaggerContainer className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {TECHNOLOGIES.map((tech) => {
            const Icon = tech.icon;
            return (
              <StaggerItem key={tech.name}>
                <div className="atlas-glass atlas-glass-hover flex h-full items-start gap-4 rounded-2xl p-5">
                  <div
                    className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border ${tech.color}`}
                  >
                    <Icon className="h-5 w-5" />
                  </div>
                  <div>
                    <h3 className="font-display text-sm font-semibold text-white">{tech.name}</h3>
                    <p className="mt-1 text-xs leading-relaxed text-slate-400">{tech.detail}</p>
                  </div>
                </div>
              </StaggerItem>
            );
          })}
        </StaggerContainer>
      </div>
    </section>
  );
}
