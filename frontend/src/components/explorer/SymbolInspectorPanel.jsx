import {
  ArrowDownLeft,
  ArrowLeft,
  ArrowUpRight,
  Braces,
  FileCode2,
  MapPin,
} from 'lucide-react';
import Badge from '../common/Badge';
import { RELATIONSHIP_TYPE_META } from '../../utils/architectureGraphMapper';

function derivePackageFromQualified(qualifiedName, symbolName) {
  if (!qualifiedName || !qualifiedName.includes('.')) return '(default)';
  const hashIdx = qualifiedName.indexOf('#');
  const typePart = hashIdx >= 0 ? qualifiedName.slice(0, hashIdx) : qualifiedName;
  const parts = typePart.split('.');
  if (parts.length <= 1) return '(default)';
  if (parts[parts.length - 1] === symbolName || hashIdx >= 0) {
    parts.pop();
  }
  return parts.join('.') || '(default)';
}

export default function SymbolInspectorPanel({
  selectedFile,
  selectedSymbol,
  fileSymbols = [],
  loadingFileSymbols = false,
  relationships = [],
  onSelectSymbol,
  onNavigateToDependency,
  cameFromArchitecture = false,
  onBackToArchitecture,
}) {
  const activeSymbol = selectedSymbol || fileSymbols[0] || null;

  const symbolTypeKey = activeSymbol?.qualifiedName || activeSymbol?.symbolName;
  const ownerTypeKey = symbolTypeKey?.includes('#')
    ? symbolTypeKey.split('#')[0]
    : symbolTypeKey;

  const outgoingDeps = ownerTypeKey
    ? relationships.filter((r) => r.sourceSymbol === ownerTypeKey)
    : [];
  const incomingDeps = ownerTypeKey
    ? relationships.filter((r) => {
        const target = r.targetQualifiedName || r.targetName || '';
        const targetType = target.includes('#') ? target.split('#')[0] : target;
        return targetType === ownerTypeKey && r.sourceSymbol !== ownerTypeKey;
      })
    : [];

  return (
    <div className="flex h-full min-h-0 flex-col bg-atlas-surface">
      <div className="flex shrink-0 items-center justify-between gap-2 border-b border-atlas-border-subtle bg-atlas-panel/60 px-3.5 py-2.5">
        <div className="flex items-center gap-2">
          <Braces className="h-3.5 w-3.5 text-cyan-400" />
          <h2 className="font-mono text-xs font-semibold uppercase tracking-wider text-slate-200">
            Symbol Inspector
          </h2>
        </div>

        {cameFromArchitecture && onBackToArchitecture && (
          <button
            type="button"
            onClick={onBackToArchitecture}
            className="inline-flex items-center gap-1 rounded-md border border-violet-500/40 bg-violet-500/12 px-2 py-0.5 text-[11px] font-medium text-violet-200 hover:bg-violet-500/20"
          >
            <ArrowLeft className="h-3 w-3" />
            Architecture
          </button>
        )}
      </div>

      <div className="min-h-0 flex-1 space-y-5 overflow-y-auto overscroll-contain p-3.5 text-xs">
        {!selectedFile ? (
          <div className="py-10 text-center text-slate-500">
            Open a source file or select an architecture node to inspect symbol metadata.
          </div>
        ) : (
          <>
            {/* Selected Symbol Metadata */}
            {activeSymbol ? (
              <div className="atlas-glass rounded-xl p-3.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <Badge variant="cyan">{activeSymbol.symbolType}</Badge>
                  {activeSymbol.startLine > 0 && (
                    <button
                      type="button"
                      onClick={() => onSelectSymbol(activeSymbol)}
                      className="inline-flex items-center gap-1 font-mono text-[11px] text-blue-300 hover:text-blue-200"
                    >
                      <MapPin className="h-3 w-3" />
                      L{activeSymbol.startLine}
                      {activeSymbol.endLine > activeSymbol.startLine
                        ? `–${activeSymbol.endLine}`
                        : ''}
                    </button>
                  )}
                </div>

                <h3 className="mt-2 break-words font-mono text-sm font-semibold text-slate-100">
                  {activeSymbol.symbolName}
                  {activeSymbol.parametersSummary != null
                    ? `(${activeSymbol.parametersSummary})`
                    : ''}
                </h3>

                {activeSymbol.qualifiedName && (
                  <p className="mt-0.5 break-all font-mono text-[11px] text-slate-400">
                    {activeSymbol.qualifiedName}
                  </p>
                )}

                <dl className="mt-3 space-y-2 border-t border-atlas-border-subtle pt-3">
                  <div>
                    <dt className="text-[10.5px] text-slate-500">Package</dt>
                    <dd className="font-mono text-[11px] text-slate-300">
                      {derivePackageFromQualified(
                        activeSymbol.qualifiedName,
                        activeSymbol.symbolName
                      )}
                    </dd>
                  </div>

                  <div>
                    <dt className="text-[10.5px] text-slate-500">File Path</dt>
                    <dd className="flex items-center gap-1 break-all font-mono text-[11px] text-slate-300">
                      <FileCode2 className="h-3 w-3 shrink-0 text-blue-400" />
                      <span>{activeSymbol.filePath}</span>
                    </dd>
                  </div>

                  {activeSymbol.modifiers && (
                    <div>
                      <dt className="text-[10.5px] text-slate-500">Modifiers</dt>
                      <dd className="font-mono text-[11px] text-slate-200">
                        {activeSymbol.modifiers}
                      </dd>
                    </div>
                  )}

                  {activeSymbol.returnOrFieldType && (
                    <div>
                      <dt className="text-[10.5px] text-slate-500">
                        {activeSymbol.symbolType === 'FIELD'
                          ? 'Field Type'
                          : activeSymbol.symbolType === 'METHOD'
                            ? 'Return Type'
                            : 'Type Parameters'}
                      </dt>
                      <dd className="font-mono text-[11px] text-indigo-300">
                        {activeSymbol.returnOrFieldType}
                      </dd>
                    </div>
                  )}

                  {activeSymbol.annotations && (
                    <div>
                      <dt className="text-[10.5px] text-slate-500">Annotations</dt>
                      <dd className="mt-0.5 rounded border border-slate-800 bg-atlas-surface p-2 font-mono text-[10.5px] text-amber-200">
                        {activeSymbol.annotations}
                      </dd>
                    </div>
                  )}
                </dl>
              </div>
            ) : (
              <div className="rounded-lg border border-atlas-border bg-atlas-bg p-3 text-slate-400">
                {loadingFileSymbols
                  ? 'Loading analyzed symbols for this file...'
                  : 'No JavaParser symbols recorded for this file.'}
              </div>
            )}

            {/* Symbols in Current File Outline */}
            <div>
              <h3 className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                File Outline ({fileSymbols.length})
              </h3>
              {loadingFileSymbols ? (
                <p className="text-slate-500">Loading outline...</p>
              ) : fileSymbols.length === 0 ? (
                <p className="text-slate-500">No analyzed symbols in this file.</p>
              ) : (
                <div className="space-y-1">
                  {fileSymbols.map((sym) => {
                    const isCurrent = activeSymbol?.id === sym.id;
                    return (
                      <button
                        key={sym.id}
                        type="button"
                        onClick={() => onSelectSymbol(sym)}
                        className={`flex w-full items-center justify-between gap-2 rounded-md px-2.5 py-1.5 text-left font-mono text-[11px] transition-colors ${
                          isCurrent
                            ? 'bg-blue-500/15 text-blue-100 ring-1 ring-inset ring-blue-500/30'
                            : 'text-slate-300 hover:bg-slate-800/50'
                        }`}
                      >
                        <span className="truncate">
                          {sym.symbolName}
                          {sym.symbolType === 'METHOD' || sym.symbolType === 'CONSTRUCTOR'
                            ? '()'
                            : ''}
                        </span>
                        <span className="shrink-0 text-[10px] text-slate-500">
                          {sym.symbolType}
                          {sym.startLine ? ` · L${sym.startLine}` : ''}
                        </span>
                      </button>
                    );
                  })}
                </div>
              )}
            </div>

            {/* Incoming & Outgoing Dependencies */}
            {ownerTypeKey && (
              <>
                <div className="border-t border-atlas-border pt-4">
                  <div className="mb-2 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                    <ArrowDownLeft className="h-3.5 w-3.5 text-emerald-400" />
                    <span>Incoming ({incomingDeps.length})</span>
                  </div>
                  {incomingDeps.length === 0 ? (
                    <p className="text-slate-500">No incoming dependencies found.</p>
                  ) : (
                    <div className="space-y-1">
                      {incomingDeps.map((dep) => (
                        <button
                          key={dep.id}
                          type="button"
                          onClick={() => onNavigateToDependency(dep.sourceSymbol)}
                          className="flex w-full items-center justify-between gap-2 rounded border border-slate-800 bg-atlas-bg px-2.5 py-1.5 text-left font-mono text-[10.5px] text-slate-200 hover:border-blue-500/40"
                        >
                          <span className="truncate">{dep.sourceSymbol}</span>
                          <span className="shrink-0 text-[10px] text-slate-400">
                            {RELATIONSHIP_TYPE_META[dep.relationshipType]?.edgeLabel ||
                              dep.relationshipType}
                          </span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>

                <div className="border-t border-atlas-border pt-4">
                  <div className="mb-2 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                    <ArrowUpRight className="h-3.5 w-3.5 text-blue-400" />
                    <span>Outgoing ({outgoingDeps.length})</span>
                  </div>
                  {outgoingDeps.length === 0 ? (
                    <p className="text-slate-500">No outgoing dependencies found.</p>
                  ) : (
                    <div className="space-y-1">
                      {outgoingDeps.map((dep) => {
                        const target = dep.targetQualifiedName || dep.targetName;
                        const label =
                          RELATIONSHIP_TYPE_META[dep.relationshipType]?.edgeLabel ||
                          dep.relationshipType;
                        return (
                          <button
                            key={dep.id}
                            type="button"
                            onClick={() => onNavigateToDependency(target)}
                            className="flex w-full items-center justify-between gap-2 rounded border border-slate-800 bg-atlas-bg px-2.5 py-1.5 text-left font-mono text-[10.5px] text-blue-200 hover:border-blue-500/40"
                          >
                            <span className="truncate">{target}</span>
                            <span className="shrink-0 text-[10px] text-slate-400">{label}</span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              </>
            )}
          </>
        )}
      </div>
    </div>
  );
}
