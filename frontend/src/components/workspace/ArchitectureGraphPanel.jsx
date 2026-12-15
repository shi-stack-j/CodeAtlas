import { ArrowRight, Code2, Network } from 'lucide-react';
import { useWorkspace } from '../../context/WorkspaceContext';
import Badge from '../common/Badge';

const LAYER_STYLES = {
  Controller: 'border-cyan-500/40 bg-cyan-500/12 text-cyan-700 dark:text-cyan-300',
  Service: 'border-violet-500/40 bg-violet-500/12 text-violet-700 dark:text-violet-300',
  Integration: 'border-amber-500/40 bg-amber-500/12 text-amber-700 dark:text-amber-300',
  Domain: 'border-blue-500/40 bg-blue-500/12 text-blue-700 dark:text-blue-300',
  Repository: 'border-emerald-500/40 bg-emerald-500/12 text-emerald-700 dark:text-emerald-300',
};

export default function ArchitectureGraphPanel({ onInspectCode }) {
  const { workspace, selectedNodeId, selectNode } = useWorkspace();
  const nodes = workspace?.architecture?.nodes || [];
  const edges = workspace?.architecture?.edges || [];
  const activeNode = nodes.find((n) => n.id === selectedNodeId) || nodes[0];

  return (
    <div className="flex h-full flex-col bg-atlas-bg">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-atlas-border-subtle bg-atlas-surface/90 px-4 py-2.5">
        <div className="flex items-center gap-2">
          <Network className="h-4 w-4 text-violet-500 dark:text-violet-400" />
          <h2 className="font-mono text-[11px] font-semibold uppercase tracking-widest text-atlas-text">
            System Architecture Map
          </h2>
        </div>
        <span className="font-mono text-[11px] text-atlas-dim">
          {nodes.length} components · {edges.length} edges
        </span>
      </div>

      <div className="flex-1 space-y-4 overflow-y-auto p-4 sm:p-5">
        {/* Clean Interactive Component Grid */}
        <div className="atlas-glass rounded-2xl p-4">
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {nodes.map((node) => {
              const isSelected = activeNode?.id === node.id;
              return (
                <button
                  key={node.id}
                  type="button"
                  onClick={() => selectNode(node.id)}
                  className={`flex flex-col rounded-xl border p-3.5 text-left transition-all ${
                    isSelected
                      ? 'border-cyan-500/60 bg-atlas-elevated shadow-glow-cyan ring-1 ring-cyan-500/30'
                      : 'border-atlas-border bg-atlas-surface/80 hover:border-cyan-500/35 hover:bg-atlas-panel'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span
                      className={`rounded-md border px-2 py-0.5 font-mono text-[10px] font-semibold uppercase ${
                        LAYER_STYLES[node.layer] || 'border-atlas-border text-atlas-muted'
                      }`}
                    >
                      {node.layer}
                    </span>
                  </div>
                  <span className="mt-2.5 font-display text-sm font-semibold text-atlas-text">
                    {node.label}
                  </span>
                  <span className="mt-0.5 text-xs text-atlas-muted">{node.role}</span>
                </button>
              );
            })}
          </div>

          {/* Call Relationships */}
          <div className="mt-4 border-t border-atlas-border-subtle pt-3.5">
            <p className="mb-2 font-mono text-[10px] uppercase tracking-widest text-atlas-dim">
              Call Flow &amp; Dependencies
            </p>
            <div className="flex flex-wrap gap-2">
              {edges.map((edge) => {
                const fromLabel = nodes.find((n) => n.id === edge.from)?.label || edge.from;
                const toLabel = nodes.find((n) => n.id === edge.to)?.label || edge.to;
                return (
                  <span
                    key={`${edge.from}-${edge.to}`}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-atlas-border bg-atlas-bg px-2.5 py-1 font-mono text-[11px] text-atlas-text"
                  >
                    <span>{fromLabel}</span>
                    <ArrowRight className="h-3 w-3 text-cyan-500 dark:text-cyan-400" />
                    <span className="text-atlas-dim">{edge.label}</span>
                    <ArrowRight className="h-3 w-3 text-violet-500 dark:text-violet-400" />
                    <span>{toLabel}</span>
                  </span>
                );
              })}
            </div>
          </div>
        </div>

        {/* Active Node Inspector Card */}
        {activeNode && (
          <div className="atlas-glass rounded-2xl p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="font-mono text-[10px] uppercase tracking-widest text-cyan-600 dark:text-cyan-400">
                  Selected Component
                </p>
                <h3 className="mt-0.5 font-display text-base font-semibold text-atlas-text">
                  {activeNode.label}
                </h3>
              </div>

              <div className="flex items-center gap-2">
                <Badge variant="accent">{activeNode.layer}</Badge>
                {onInspectCode && (
                  <button
                    type="button"
                    onClick={onInspectCode}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-atlas-border bg-atlas-bg px-3 py-1.5 text-xs font-medium text-atlas-text transition-colors hover:border-cyan-500/45"
                  >
                    <Code2 className="h-3.5 w-3.5 text-cyan-500 dark:text-cyan-400" />
                    <span>View Source</span>
                  </button>
                )}
              </div>
            </div>

            <p className="mt-2.5 text-xs leading-relaxed text-atlas-muted sm:text-sm">
              {activeNode.description}
            </p>

            {activeNode.dependencies?.length > 0 && (
              <div className="mt-3 flex flex-wrap items-center gap-1.5">
                <span className="font-mono text-[11px] text-atlas-dim">Dependencies:</span>
                {activeNode.dependencies.map((dep) => (
                  <span
                    key={dep}
                    className="rounded-md border border-atlas-border bg-atlas-bg px-2 py-0.5 font-mono text-[11px] text-atlas-text"
                  >
                    {dep}
                  </span>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
