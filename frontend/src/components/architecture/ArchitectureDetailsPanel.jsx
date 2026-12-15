import {
  ArrowDownLeft,
  ArrowUpRight,
  Code2,
  Compass,
  FileCode2,
  GitFork,
  Layers,
  Package,
  PanelRightClose,
  Shapes,
  Sparkles,
  Tag,
} from 'lucide-react';
import {
  GRAPH_NODE_TYPES,
  NODE_TYPE_META,
  RELATIONSHIP_TYPE_META,
} from '../../utils/architectureGraphMapper';

function splitCsv(text) {
  if (!text) return [];
  return text
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
}

function DependencyRow({
  relationshipType,
  title,
  subtitle,
  linkedNodeId,
  resolutionStatus,
  onSelectNode,
  onOpenDependencyInCode,
}) {
  const relMeta = RELATIONSHIP_TYPE_META[relationshipType] || {
    label: relationshipType,
    edgeLabel: relationshipType,
    color: '#64748B',
  };

  return (
    <div className="flex items-center justify-between gap-2 rounded-lg border border-atlas-border-subtle bg-atlas-bg px-2.5 py-2 transition-colors hover:border-atlas-border">
      {linkedNodeId ? (
        <button
          type="button"
          onClick={() => onSelectNode(linkedNodeId)}
          className="flex min-w-0 flex-1 items-center gap-2 text-left"
        >
          <span
            className="h-2 w-2 shrink-0 rounded-full"
            style={{ backgroundColor: relMeta.color }}
          />
          <div className="min-w-0 flex-1">
            <p className="truncate font-mono text-xs font-medium text-atlas-text hover:text-blue-500">
              {title}
            </p>
            <p className="truncate text-[10px] text-atlas-dim">
              {relMeta.label}
              {subtitle ? ` · ${subtitle}` : ''}
            </p>
          </div>
        </button>
      ) : (
        <div className="flex min-w-0 flex-1 items-center gap-2 text-left">
          <span
            className="h-2 w-2 shrink-0 rounded-full opacity-75"
            style={{ backgroundColor: relMeta.color }}
          />
          <div className="min-w-0 flex-1">
            <p className="truncate font-mono text-xs text-atlas-muted" title={subtitle || title}>
              {title}
            </p>
            <p className="truncate text-[10px] text-atlas-dim">
              {relMeta.label}
              {resolutionStatus ? ` · ${resolutionStatus.toLowerCase()}` : ''}
            </p>
          </div>
        </div>
      )}

      {onOpenDependencyInCode && linkedNodeId && (
        <button
          type="button"
          onClick={() => onOpenDependencyInCode(linkedNodeId)}
          title="Open source file in Code Explorer"
          aria-label={`Open ${title} in Code Explorer`}
          className="shrink-0 rounded-md border border-atlas-border bg-atlas-surface p-1.5 text-atlas-muted transition-colors hover:border-blue-500/40 hover:text-blue-500"
        >
          <Code2 className="h-3 w-3" />
        </button>
      )}
    </div>
  );
}

/**
 * Collapsible, independently scrollable right inspector panel.
 * Displays Architecture Overview statistics & hubs when no node is selected,
 * or full structural details, methods, fields, and dependencies when selected.
 */
function ArchitectureDetailsPanel({
  selectedNode,
  outgoing = [],
  incoming = [],
  graphSummary,
  onSelectNodeById,
  onClearSelection,
  onOpenInCodeExplorer,
  onOpenDependencyInCode,
  onCollapse,
}) {
  if (!selectedNode) {
    const countsByType = graphSummary?.countsByType || {};
    const topHubs = graphSummary?.topHubs || [];

    return (
      <div className="flex h-full min-h-0 flex-col bg-atlas-surface/85">
        <div className="flex shrink-0 items-center justify-between border-b border-atlas-border px-4 py-3">
          <div className="flex items-center gap-2">
            <Compass className="h-4 w-4 text-blue-500" />
            <h3 className="text-xs font-semibold uppercase tracking-wider text-atlas-text">
              Architecture Overview
            </h3>
          </div>
          {onCollapse && (
            <button
              type="button"
              onClick={onCollapse}
              title="Collapse inspector"
              aria-label="Collapse inspector"
              className="rounded-md p-1 text-atlas-dim transition-colors hover:bg-atlas-panel hover:text-atlas-text"
            >
              <PanelRightClose className="h-4 w-4" />
            </button>
          )}
        </div>

        <div className="min-h-0 flex-1 space-y-5 overflow-y-auto overscroll-contain p-4">
          {/* Quick Guidance */}
          <div className="rounded-xl border border-atlas-border-subtle bg-atlas-bg p-3.5">
            <p className="text-xs font-medium text-atlas-text">
              Select a component node
            </p>
            <p className="mt-1 text-xs leading-relaxed text-atlas-muted">
              Click any class, interface, enum, or record on the canvas to isolate its
              connections and inspect annotations, members, and source dependencies.
            </p>
          </div>

          {/* Graph Statistics */}
          <div>
            <p className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
              Graph Summary
            </p>
            <div className="grid grid-cols-3 gap-2">
              <div className="rounded-lg border border-atlas-border bg-atlas-bg p-2.5 text-center">
                <p className="font-mono text-base font-semibold text-atlas-text">
                  {graphSummary?.totalNodes ?? 0}
                </p>
                <p className="mt-0.5 text-[10px] text-atlas-dim">Types</p>
              </div>
              <div className="rounded-lg border border-atlas-border bg-atlas-bg p-2.5 text-center">
                <p className="font-mono text-base font-semibold text-atlas-text">
                  {graphSummary?.totalEdges ?? 0}
                </p>
                <p className="mt-0.5 text-[10px] text-atlas-dim">Edges</p>
              </div>
              <div className="rounded-lg border border-atlas-border bg-atlas-bg p-2.5 text-center">
                <p className="font-mono text-base font-semibold text-atlas-text">
                  {graphSummary?.packageCount ?? 0}
                </p>
                <p className="mt-0.5 text-[10px] text-atlas-dim">Packages</p>
              </div>
            </div>
          </div>

          {/* Type Breakdown */}
          <div>
            <p className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
              Components by Kind
            </p>
            <div className="space-y-1.5">
              {GRAPH_NODE_TYPES.map((type) => {
                const meta = NODE_TYPE_META[type];
                const count = countsByType[type] || 0;
                return (
                  <div
                    key={type}
                    className="flex items-center justify-between rounded-lg border border-atlas-border-subtle bg-atlas-bg px-3 py-1.5 text-xs"
                  >
                    <span className="flex items-center gap-2 text-atlas-muted">
                      <span
                        className="h-2 w-2 rounded-full"
                        style={{ backgroundColor: meta.accent }}
                      />
                      {meta.label}
                    </span>
                    <span className="font-mono text-xs font-medium text-atlas-text">
                      {count}
                    </span>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Most Connected Hubs */}
          {topHubs.length > 0 && (
            <div>
              <p className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
                Most Connected Components
              </p>
              <div className="space-y-1.5">
                {topHubs.map((hub) => {
                  const meta = NODE_TYPE_META[hub.node.symbolType] || NODE_TYPE_META.CLASS;
                  return (
                    <button
                      key={hub.node.id}
                      type="button"
                      onClick={() => onSelectNodeById(hub.node.id)}
                      className="flex w-full items-center justify-between gap-2 rounded-lg border border-atlas-border-subtle bg-atlas-bg px-3 py-2 text-left transition-colors hover:border-blue-500/40 hover:bg-atlas-panel/50"
                    >
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center gap-1.5">
                          <span
                            className="h-2 w-2 shrink-0 rounded-full"
                            style={{ backgroundColor: meta.accent }}
                          />
                          <p className="truncate font-mono text-xs font-medium text-atlas-text">
                            {hub.node.symbolName}
                          </p>
                        </div>
                        <p className="mt-0.5 truncate pl-3.5 text-[10px] text-atlas-dim">
                          {hub.node.packageName || '(default)'}
                        </p>
                      </div>
                      <span className="shrink-0 rounded bg-atlas-panel px-1.5 py-0.5 font-mono text-[10px] text-atlas-muted">
                        {hub.degree} links
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      </div>
    );
  }

  const meta = NODE_TYPE_META[selectedNode.symbolType] || NODE_TYPE_META.CLASS;
  const modifiers = splitCsv(selectedNode.modifiers);
  const allAnnotations = Array.from(
    new Set([
      ...splitCsv(selectedNode.annotations),
      ...splitCsv(selectedNode.springAnnotations),
    ])
  );

  const extendsDeps = outgoing.filter((dep) => dep.relationshipType === 'EXTENDS');
  const implementsDeps = outgoing.filter((dep) => dep.relationshipType === 'IMPLEMENTS');
  const methods = selectedNode.methods || [];
  const fields = selectedNode.fields || [];

  return (
    <div className="flex h-full min-h-0 flex-col bg-atlas-surface/85">
      {/* Fixed Header */}
      <div className="flex shrink-0 items-start justify-between gap-2 border-b border-atlas-border px-4 py-3">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-2">
            <span
              className={`rounded border px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase ${meta.badgeClass}`}
            >
              {meta.shortLabel}
            </span>
            {selectedNode.startLine != null && (
              <span className="font-mono text-[10px] text-atlas-dim">
                L{selectedNode.startLine}
                {selectedNode.endLine ? `–${selectedNode.endLine}` : ''}
              </span>
            )}
          </div>
          <h3 className="mt-1.5 truncate font-mono text-sm font-semibold text-atlas-text">
            {selectedNode.symbolName}
          </h3>
          <p className="mt-0.5 truncate font-mono text-[11px] text-atlas-dim">
            {selectedNode.qualifiedName}
          </p>
        </div>

        <div className="flex shrink-0 items-center gap-1">
          <button
            type="button"
            onClick={onClearSelection}
            className="rounded-md px-2 py-1 text-[11px] font-medium text-atlas-muted transition-colors hover:bg-atlas-panel hover:text-atlas-text"
          >
            Overview
          </button>
          {onCollapse && (
            <button
              type="button"
              onClick={onCollapse}
              title="Collapse inspector"
              aria-label="Collapse inspector"
              className="rounded-md p-1 text-atlas-dim transition-colors hover:bg-atlas-panel hover:text-atlas-text"
            >
              <PanelRightClose className="h-4 w-4" />
            </button>
          )}
        </div>
      </div>

      {/* Independent Scrollable Details */}
      <div className="min-h-0 flex-1 space-y-5 overflow-y-auto overscroll-contain p-4">
        {/* Action: Open in Code Explorer */}
        {onOpenInCodeExplorer && selectedNode.filePath && (
          <button
            type="button"
            onClick={() => onOpenInCodeExplorer(selectedNode)}
            className="atlas-solid-cta inline-flex w-full items-center justify-center gap-2 rounded-lg px-3 py-2 text-xs font-medium"
          >
            <Code2 className="h-3.5 w-3.5" />
            Open Source in Code Explorer
          </button>
        )}

        {/* Location & Package Metadata */}
        <div className="space-y-2 rounded-xl border border-atlas-border-subtle bg-atlas-bg p-3">
          <div className="flex items-start gap-2 text-xs">
            <Package className="mt-0.5 h-3.5 w-3.5 shrink-0 text-atlas-dim" />
            <div className="min-w-0">
              <span className="text-[10px] uppercase tracking-wider text-atlas-dim">
                Package
              </span>
              <p className="break-all font-mono text-xs text-atlas-text">
                {selectedNode.packageName || '(default)'}
              </p>
            </div>
          </div>

          <div className="flex items-start gap-2 text-xs">
            <FileCode2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-atlas-dim" />
            <div className="min-w-0">
              <span className="text-[10px] uppercase tracking-wider text-atlas-dim">
                File Path
              </span>
              <p className="break-all font-mono text-[11px] text-atlas-muted">
                {selectedNode.filePath || 'Unavailable'}
              </p>
            </div>
          </div>
        </div>

        {/* Modifiers */}
        {modifiers.length > 0 && (
          <div>
            <h4 className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
              <Tag className="h-3 w-3" />
              Modifiers
            </h4>
            <div className="flex flex-wrap gap-1.5">
              {modifiers.map((mod) => (
                <span
                  key={mod}
                  className="rounded border border-atlas-border bg-atlas-bg px-2 py-0.5 font-mono text-[11px] text-atlas-muted"
                >
                  {mod}
                </span>
              ))}
            </div>
          </div>
        )}

        {/* Annotations */}
        {allAnnotations.length > 0 && (
          <div>
            <h4 className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
              <Sparkles className="h-3 w-3" />
              Annotations
            </h4>
            <div className="flex flex-wrap gap-1.5">
              {allAnnotations.map((ann) => (
                <span
                  key={ann}
                  className="rounded border border-cyan-500/30 bg-cyan-500/10 px-2 py-0.5 font-mono text-[11px] text-cyan-700 dark:text-cyan-300"
                >
                  {ann.startsWith('@') ? ann : `@${ann}`}
                </span>
              ))}
            </div>
          </div>
        )}

        {/* Inheritance & Implemented Interfaces */}
        {(extendsDeps.length > 0 || implementsDeps.length > 0) && (
          <div className="space-y-3">
            {extendsDeps.length > 0 && (
              <div>
                <h4 className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
                  <GitFork className="h-3 w-3" />
                  Extends
                </h4>
                <div className="space-y-1.5">
                  {extendsDeps.map((dep) => (
                    <DependencyRow
                      key={dep.id || `${dep.relationshipType}-${dep.targetName}`}
                      relationshipType={dep.relationshipType}
                      title={dep.targetName}
                      subtitle={dep.targetQualifiedName}
                      linkedNodeId={dep.targetNodeId}
                      resolutionStatus={dep.resolutionStatus}
                      onSelectNode={onSelectNodeById}
                      onOpenDependencyInCode={onOpenDependencyInCode}
                    />
                  ))}
                </div>
              </div>
            )}

            {implementsDeps.length > 0 && (
              <div>
                <h4 className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
                  <Shapes className="h-3 w-3" />
                  Implements
                </h4>
                <div className="space-y-1.5">
                  {implementsDeps.map((dep) => (
                    <DependencyRow
                      key={dep.id || `${dep.relationshipType}-${dep.targetName}`}
                      relationshipType={dep.relationshipType}
                      title={dep.targetName}
                      subtitle={dep.targetQualifiedName}
                      linkedNodeId={dep.targetNodeId}
                      resolutionStatus={dep.resolutionStatus}
                      onSelectNode={onSelectNodeById}
                      onOpenDependencyInCode={onOpenDependencyInCode}
                    />
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

        {/* Related Methods & Constructors */}
        {methods.length > 0 && (
          <div>
            <h4 className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
              <Layers className="h-3 w-3" />
              Methods & Constructors ({methods.length})
            </h4>
            <div className="space-y-1">
              {methods.slice(0, 20).map((method) => (
                <div
                  key={method.id || `${method.symbolName}-${method.startLine}`}
                  className="flex items-center justify-between gap-2 rounded-lg border border-atlas-border-subtle bg-atlas-bg px-2.5 py-1.5"
                >
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-mono text-[11px] text-atlas-text">
                      {method.symbolName}
                      {method.parametersSummary ? `(${method.parametersSummary})` : '()'}
                    </p>
                    {method.returnOrFieldType && (
                      <p className="truncate font-mono text-[10px] text-atlas-dim">
                        → {method.returnOrFieldType}
                      </p>
                    )}
                  </div>
                  {method.startLine != null && (
                    <span className="shrink-0 font-mono text-[10px] text-atlas-dim">
                      :{method.startLine}
                    </span>
                  )}
                </div>
              ))}
              {methods.length > 20 && (
                <p className="pt-1 text-[11px] text-atlas-dim">
                  +{methods.length - 20} more methods in Code Explorer
                </p>
              )}
            </div>
          </div>
        )}

        {/* Related Fields */}
        {fields.length > 0 && (
          <div>
            <h4 className="mb-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
              Fields ({fields.length})
            </h4>
            <div className="space-y-1">
              {fields.slice(0, 15).map((field) => (
                <div
                  key={field.id || `${field.symbolName}-${field.startLine}`}
                  className="flex items-center justify-between gap-2 rounded-lg border border-atlas-border-subtle bg-atlas-bg px-2.5 py-1.5 font-mono text-[11px]"
                >
                  <span className="truncate text-atlas-text">{field.symbolName}</span>
                  {field.returnOrFieldType && (
                    <span className="shrink-0 max-w-[48%] truncate text-[10px] text-atlas-dim">
                      {field.returnOrFieldType}
                    </span>
                  )}
                </div>
              ))}
              {fields.length > 15 && (
                <p className="pt-1 text-[11px] text-atlas-dim">
                  +{fields.length - 15} more fields in Code Explorer
                </p>
              )}
            </div>
          </div>
        )}

        {/* Incoming Dependencies */}
        <div>
          <h4 className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
            <ArrowDownLeft className="h-3.5 w-3.5 text-emerald-500" />
            Incoming Dependencies ({incoming.length})
          </h4>
          {incoming.length === 0 ? (
            <p className="text-xs text-atlas-dim">No incoming dependencies found.</p>
          ) : (
            <div className="space-y-1.5">
              {incoming.map((dep) => (
                <DependencyRow
                  key={dep.id || `${dep.relationshipType}-${dep.sourceNodeId}`}
                  relationshipType={dep.relationshipType}
                  title={dep.sourceLabel || dep.sourceQualifiedName}
                  subtitle={dep.sourceQualifiedName}
                  linkedNodeId={dep.sourceNodeId}
                  onSelectNode={onSelectNodeById}
                  onOpenDependencyInCode={onOpenDependencyInCode}
                />
              ))}
            </div>
          )}
        </div>

        {/* Outgoing Dependencies */}
        <div>
          <h4 className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-atlas-dim">
            <ArrowUpRight className="h-3.5 w-3.5 text-blue-500" />
            Outgoing Dependencies ({outgoing.length})
          </h4>
          {outgoing.length === 0 ? (
            <p className="text-xs text-atlas-dim">No outgoing dependencies found.</p>
          ) : (
            <div className="space-y-1.5">
              {outgoing.map((dep) => (
                <DependencyRow
                  key={dep.id || `${dep.relationshipType}-${dep.targetName}`}
                  relationshipType={dep.relationshipType}
                  title={dep.targetName}
                  subtitle={dep.targetQualifiedName}
                  linkedNodeId={dep.targetNodeId}
                  resolutionStatus={dep.resolutionStatus}
                  onSelectNode={onSelectNodeById}
                  onOpenDependencyInCode={onOpenDependencyInCode}
                />
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export default ArchitectureDetailsPanel;
