import { ArrowLeft, Boxes, FileCode2, GitBranch, Sparkles, Waypoints } from 'lucide-react';
import { Link } from 'react-router-dom';
import Badge from '../common/Badge';
import StatusIndicator from '../common/StatusIndicator';
import { useBackendHealth } from '../../hooks/useBackendHealth';

export default function WorkspaceHeader({ repository }) {
  const health = useBackendHealth();

  return (
    <div className="border-b border-atlas-border-subtle bg-atlas-surface/90 backdrop-blur-xl">
      <div className="mx-auto max-w-[1600px] px-4 py-4 sm:px-6">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2.5">
              <Link
                to="/"
                className="inline-flex items-center gap-1.5 rounded-lg border border-atlas-border bg-atlas-bg px-2.5 py-1 text-xs font-medium text-atlas-muted transition-colors hover:border-cyan-500/40 hover:text-atlas-text"
              >
                <ArrowLeft className="h-3.5 w-3.5" />
                Home
              </Link>

              <div className="flex items-center gap-2 font-mono text-sm font-semibold text-atlas-text">
                <GitBranch className="h-4 w-4 text-cyan-500 dark:text-cyan-400" />
                <span className="truncate">{repository.fullName}</span>
              </div>

              <Badge variant="cyan">
                <Sparkles className="h-3 w-3" />
                Interactive Demo
              </Badge>
              <Badge variant="neutral">{repository.branch}</Badge>
            </div>

            <p className="mt-2 max-w-3xl text-xs leading-relaxed text-atlas-muted sm:text-sm">
              {repository.description}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="flex flex-wrap items-center gap-2 rounded-xl border border-atlas-border bg-atlas-bg/70 px-3 py-1.5 font-mono text-[11px] text-atlas-muted">
              <span className="inline-flex items-center gap-1.5">
                <FileCode2 className="h-3.5 w-3.5 text-cyan-500 dark:text-cyan-400" />
                <strong className="text-atlas-text">{repository.stats.files}</strong> files
              </span>
              <span className="text-atlas-dim">·</span>
              <span className="inline-flex items-center gap-1.5">
                <Boxes className="h-3.5 w-3.5 text-violet-500 dark:text-violet-400" />
                <strong className="text-atlas-text">{repository.stats.modules}</strong> modules
              </span>
              <span className="text-atlas-dim">·</span>
              <span className="inline-flex items-center gap-1.5">
                <Waypoints className="h-3.5 w-3.5 text-emerald-500 dark:text-emerald-400" />
                <strong className="text-atlas-text">{repository.stats.endpoints}</strong> endpoints
              </span>
            </div>

            {repository.techStack.map((tech) => (
              <Badge key={tech} variant="accent">
                {tech}
              </Badge>
            ))}
            <StatusIndicator status={health.status} />
          </div>
        </div>
      </div>
    </div>
  );
}
