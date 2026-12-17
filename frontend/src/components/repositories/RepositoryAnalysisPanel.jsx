import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Cpu,
  FileCode2,
  GitFork,
  Loader2,
  Search,
} from 'lucide-react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import { extractApiError } from '../../services/authService';
import {
  listAnalyzedJavaFiles,
  listCodeRelationships,
  listCodeSymbols,
} from '../../services/analysisService';
import { formatDateTime } from '../../utils/formatters';

const SYMBOL_TYPES = [
  { value: '', label: 'All Types' },
  { value: 'CLASS', label: 'Classes' },
  { value: 'INTERFACE', label: 'Interfaces' },
  { value: 'ENUM', label: 'Enums' },
  { value: 'RECORD', label: 'Records' },
  { value: 'METHOD', label: 'Methods' },
  { value: 'CONSTRUCTOR', label: 'Constructors' },
  { value: 'FIELD', label: 'Fields' },
];

export const ANALYSIS_STATUS_META = {
  PENDING: { label: 'Pending', variant: 'accent' },
  IN_PROGRESS: { label: 'In progress', variant: 'blue' },
  COMPLETED: { label: 'Completed', variant: 'emerald' },
  COMPLETED_WITH_ERRORS: { label: 'Completed with errors', variant: 'amber' },
  FAILED: { label: 'Failed', variant: 'amber' },
};

export default function RepositoryAnalysisPanel({
  repositoryId,
  repositoryStatus,
  analysis,
  loadingAnalysis,
  startingAnalysis,
  analysisError,
  onStartAnalysis,
}) {
  const [subTab, setSubTab] = useState('files');

  const [filesPage, setFilesPage] = useState(null);
  const [loadingFiles, setLoadingFiles] = useState(false);

  const [symbolsPage, setSymbolsPage] = useState(null);
  const [loadingSymbols, setLoadingSymbols] = useState(false);
  const [symbolTypeFilter, setSymbolTypeFilter] = useState('');
  const [symbolQuery, setSymbolQuery] = useState('');

  const [relationshipsPage, setRelationshipsPage] = useState(null);
  const [loadingRelationships, setLoadingRelationships] = useState(false);

  const [tabError, setTabError] = useState('');

  const isRunning =
    analysis?.status === 'PENDING' || analysis?.status === 'IN_PROGRESS';
  const hasResults =
    analysis &&
    (analysis.status === 'COMPLETED' ||
      analysis.status === 'COMPLETED_WITH_ERRORS' ||
      analysis.status === 'FAILED');

  const filesAbortRef = useRef(null);
  const symbolsAbortRef = useRef(null);
  const relsAbortRef = useRef(null);

  const loadFiles = useCallback(
    async (page = 0) => {
      if (!analysis?.id) return;
      filesAbortRef.current?.abort();
      const controller = new AbortController();
      filesAbortRef.current = controller;
      try {
        setLoadingFiles(true);
        setTabError('');
        const data = await listAnalyzedJavaFiles(repositoryId, analysis.id, {
          page,
          size: 25,
          signal: controller.signal,
        });
        if (!controller.signal.aborted) {
          setFilesPage(data);
        }
      } catch (err) {
        if (!controller.signal.aborted && err?.name !== 'AbortError' && err?.code !== 'ERR_CANCELED') {
          setTabError(extractApiError(err, 'Unable to load analyzed Java files.').message);
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoadingFiles(false);
        }
      }
    },
    [repositoryId, analysis?.id]
  );

  const loadSymbols = useCallback(
    async (page = 0) => {
      if (!analysis?.id) return;
      symbolsAbortRef.current?.abort();
      const controller = new AbortController();
      symbolsAbortRef.current = controller;
      try {
        setLoadingSymbols(true);
        setTabError('');
        const data = await listCodeSymbols(repositoryId, analysis.id, {
          symbolType: symbolTypeFilter,
          query: symbolQuery.trim(),
          page,
          size: 30,
          signal: controller.signal,
        });
        if (!controller.signal.aborted) {
          setSymbolsPage(data);
        }
      } catch (err) {
        if (!controller.signal.aborted && err?.name !== 'AbortError' && err?.code !== 'ERR_CANCELED') {
          setTabError(extractApiError(err, 'Unable to load extracted symbols.').message);
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoadingSymbols(false);
        }
      }
    },
    [repositoryId, analysis?.id, symbolTypeFilter, symbolQuery]
  );

  const loadRelationships = useCallback(
    async (page = 0) => {
      if (!analysis?.id) return;
      relsAbortRef.current?.abort();
      const controller = new AbortController();
      relsAbortRef.current = controller;
      try {
        setLoadingRelationships(true);
        setTabError('');
        const data = await listCodeRelationships(repositoryId, analysis.id, {
          page,
          size: 30,
          signal: controller.signal,
        });
        if (!controller.signal.aborted) {
          setRelationshipsPage(data);
        }
      } catch (err) {
        if (!controller.signal.aborted && err?.name !== 'AbortError' && err?.code !== 'ERR_CANCELED') {
          setTabError(extractApiError(err, 'Unable to load code relationships.').message);
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoadingRelationships(false);
        }
      }
    },
    [repositoryId, analysis?.id]
  );

  useEffect(() => {
    if (!hasResults) return undefined;
    if (subTab === 'files') {
      loadFiles(0);
      return () => filesAbortRef.current?.abort();
    }
    if (subTab === 'symbols') {
      const timer = setTimeout(() => {
        loadSymbols(0);
      }, symbolQuery ? 220 : 0);
      return () => {
        clearTimeout(timer);
        symbolsAbortRef.current?.abort();
      };
    }
    if (subTab === 'relationships') {
      loadRelationships(0);
      return () => relsAbortRef.current?.abort();
    }
    return undefined;
  }, [hasResults, subTab, symbolQuery, loadFiles, loadSymbols, loadRelationships]);

  if (loadingAnalysis) {
    return (
      <div className="flex min-h-[50vh] flex-col items-center justify-center p-8">
        <div className="h-6 w-6 animate-spin rounded-full border-2 border-slate-700 border-t-blue-400" />
        <p className="mt-3 text-xs text-slate-400">Checking repository analysis status...</p>
      </div>
    );
  }

  if (!analysis) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-14 text-center">
        <Cpu className="mx-auto h-10 w-10 text-blue-400" />
        <h2 className="mt-4 text-lg font-semibold text-slate-100">
          Java Code Analysis Not Yet Run
        </h2>
        <p className="mt-2 text-sm text-slate-400">
          Run static AST analysis with JavaParser on the stored Java files in this repository to
          extract packages, classes, interfaces, enums, records, methods, fields, Spring
          annotations, and type dependencies.
        </p>

        {analysisError && (
          <div className="mx-auto mt-4 flex max-w-md items-start gap-2 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-left text-xs text-red-200">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
            <span>{analysisError}</span>
          </div>
        )}

        <div className="mt-6">
          <Button
            variant="primary"
            size="md"
            disabled={startingAnalysis || repositoryStatus !== 'CONNECTED'}
            onClick={onStartAnalysis}
          >
            {startingAnalysis ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                <span>Starting Analysis...</span>
              </>
            ) : (
              <>
                <Cpu className="h-4 w-4" />
                <span>Analyze Codebase</span>
              </>
            )}
          </Button>
        </div>
      </div>
    );
  }

  const statusMeta = ANALYSIS_STATUS_META[analysis.status] || {
    label: analysis.status,
    variant: 'neutral',
  };

  const summaryStats = [
    { label: 'Java Files', value: analysis.totalJavaFiles },
    { label: 'Parsed', value: analysis.parsedFiles },
    { label: 'Failed Files', value: analysis.failedFiles },
    { label: 'Classes', value: analysis.totalClasses },
    { label: 'Interfaces', value: analysis.totalInterfaces },
    { label: 'Enums', value: analysis.totalEnums },
    { label: 'Records', value: analysis.totalRecords },
    { label: 'Methods', value: analysis.totalMethods },
    { label: 'Fields', value: analysis.totalFields },
  ];

  return (
    <div className="mx-auto max-w-[1600px] px-4 py-6 sm:px-6">
      {/* Status Banner + Re-analyze */}
      <div className="rounded-xl border border-atlas-border bg-atlas-surface p-5">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h2 className="text-sm font-semibold text-slate-100">Java AST Analysis</h2>
              <Badge variant={statusMeta.variant}>
                {isRunning && <Loader2 className="h-3 w-3 animate-spin" />}
                {analysis.status === 'COMPLETED' && <CheckCircle2 className="h-3 w-3" />}
                {analysis.status === 'COMPLETED_WITH_ERRORS' && (
                  <AlertTriangle className="h-3 w-3" />
                )}
                {analysis.status === 'FAILED' && <AlertCircle className="h-3 w-3" />}
                <span>{statusMeta.label}</span>
              </Badge>
            </div>
            <p className="mt-1 font-mono text-[11px] text-slate-400">
              Started {formatDateTime(analysis.startedAt)}
              {analysis.completedAt ? ` · Completed ${formatDateTime(analysis.completedAt)}` : ''}
            </p>
          </div>

          <Button
            variant="secondary"
            size="sm"
            disabled={isRunning || startingAnalysis || repositoryStatus !== 'CONNECTED'}
            onClick={onStartAnalysis}
          >
            {isRunning || startingAnalysis ? (
              <>
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
                <span>Analyzing...</span>
              </>
            ) : (
              <>
                <Cpu className="h-3.5 w-3.5" />
                <span>Re-analyze Codebase</span>
              </>
            )}
          </Button>
        </div>

        {analysisError && (
          <div className="mt-4 flex items-start gap-2 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-200">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
            <span>{analysisError}</span>
          </div>
        )}

        {analysis.errorSummary && (
          <div
            className={`mt-4 flex items-start gap-2 rounded-lg border p-3 text-xs ${
              analysis.status === 'FAILED'
                ? 'border-red-500/30 bg-red-500/10 text-red-200'
                : 'border-amber-500/30 bg-amber-500/10 text-amber-200'
            }`}
          >
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
            <span>{analysis.errorSummary}</span>
          </div>
        )}

        {isRunning ? (
          <div className="mt-4 flex items-center gap-2 rounded-lg border border-indigo-500/25 bg-indigo-500/10 p-3 text-xs text-indigo-200">
            <Loader2 className="h-4 w-4 animate-spin text-indigo-400" />
            <span>
              Parsing stored Java files with JavaParser. Results and metrics will appear
              automatically upon completion.
            </span>
          </div>
        ) : (
          <div className="mt-5 grid grid-cols-3 gap-2.5 sm:grid-cols-5 lg:grid-cols-9">
            {summaryStats.map((stat) => (
              <div
                key={stat.label}
                className="rounded-lg border border-atlas-border bg-atlas-bg px-3 py-2.5"
              >
                <p className="text-[11px] text-slate-400">{stat.label}</p>
                <p className="mt-1 font-mono text-lg font-semibold text-slate-100">{stat.value}</p>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Sub-navigation for Files / Symbols / Relationships */}
      {hasResults && (
        <div className="mt-6 rounded-xl border border-atlas-border bg-atlas-surface">
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-atlas-border px-4 py-3">
            <div className="flex flex-wrap gap-1.5">
              {[
                { id: 'files', label: `Analyzed Files (${analysis.totalJavaFiles})` },
                { id: 'symbols', label: 'Symbols & Members' },
                { id: 'relationships', label: 'Relationships' },
              ].map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setSubTab(tab.id)}
                  className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                    subTab === tab.id
                      ? 'bg-blue-600 text-white'
                      : 'border border-slate-800 bg-atlas-bg text-slate-400 hover:text-slate-200'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>
          </div>

          {tabError && (
            <div className="m-4 flex items-start gap-2 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-200">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
              <span>{tabError}</span>
            </div>
          )}

          {/* 1. Analyzed Java Files */}
          {subTab === 'files' && (
            <div className="p-4">
              {loadingFiles ? (
                <div className="py-10 text-center text-xs text-slate-400">
                  Loading analyzed files...
                </div>
              ) : !filesPage?.content?.length ? (
                <div className="py-10 text-center text-xs text-slate-500">
                  No analyzed Java files recorded for this run.
                </div>
              ) : (
                <>
                  <div className="space-y-2">
                    {filesPage.content.map((file) => (
                      <div
                        key={file.id}
                        className="rounded-lg border border-atlas-border bg-atlas-bg p-3.5"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div className="flex min-w-0 items-center gap-2">
                            <FileCode2 className="h-4 w-4 shrink-0 text-blue-400" />
                            <span className="truncate font-mono text-xs font-medium text-slate-100">
                              {file.filePath}
                            </span>
                          </div>
                          <Badge
                            variant={file.parsingStatus === 'PARSED' ? 'emerald' : 'amber'}
                          >
                            {file.parsingStatus}
                          </Badge>
                        </div>

                        <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 font-mono text-[11px] text-slate-400">
                          <span>Package: {file.packageName || '(default)'}</span>
                          <span>Lines: {file.lineCount}</span>
                          <span>Classes: {file.classCount}</span>
                          <span>Interfaces: {file.interfaceCount}</span>
                          <span>Enums: {file.enumCount}</span>
                          <span>Records: {file.recordCount}</span>
                          <span>Methods: {file.methodCount}</span>
                          <span>Fields: {file.fieldCount}</span>
                        </div>

                        {file.parsingError && (
                          <p className="mt-2 rounded border border-red-500/30 bg-red-500/10 px-2.5 py-1.5 font-mono text-[11px] text-red-200">
                            {file.parsingError}
                          </p>
                        )}
                      </div>
                    ))}
                  </div>

                  <PaginationBar pageData={filesPage} onPageChange={loadFiles} loading={loadingFiles} />
                </>
              )}
            </div>
          )}

          {/* 2. Code Symbols */}
          {subTab === 'symbols' && (
            <div className="p-4">
              <div className="mb-4 flex flex-col gap-2 sm:flex-row sm:items-center">
                <div className="relative flex-1">
                  <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
                  <input
                    type="text"
                    value={symbolQuery}
                    onChange={(e) => setSymbolQuery(e.target.value)}
                    placeholder="Filter symbols by name or qualified name..."
                    aria-label="Filter symbols"
                    className="h-9 w-full rounded-md border border-slate-800 bg-atlas-bg pl-8 pr-3 font-mono text-xs text-slate-200 placeholder:text-slate-500 focus:border-blue-500/40 focus:outline-none"
                  />
                </div>

                <select
                  value={symbolTypeFilter}
                  onChange={(e) => setSymbolTypeFilter(e.target.value)}
                  aria-label="Filter by symbol type"
                  className="h-9 rounded-md border border-slate-800 bg-atlas-bg px-3 text-xs text-slate-200 focus:border-blue-500/40 focus:outline-none"
                >
                  {SYMBOL_TYPES.map((t) => (
                    <option key={t.value} value={t.value}>
                      {t.label}
                    </option>
                  ))}
                </select>
              </div>

              {loadingSymbols ? (
                <div className="py-10 text-center text-xs text-slate-400">
                  Loading extracted symbols...
                </div>
              ) : !symbolsPage?.content?.length ? (
                <div className="py-10 text-center text-xs text-slate-500">
                  No symbols match the current filter.
                </div>
              ) : (
                <>
                  <div className="space-y-2">
                    {symbolsPage.content.map((sym) => (
                      <div
                        key={sym.id}
                        className="rounded-lg border border-atlas-border bg-atlas-bg p-3.5"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div className="flex min-w-0 flex-wrap items-center gap-2">
                            <Badge variant="blue">{sym.symbolType}</Badge>
                            {sym.modifiers && (
                              <span className="font-mono text-[11px] text-slate-400">
                                {sym.modifiers}
                              </span>
                            )}
                            <span className="font-mono text-xs font-semibold text-slate-100">
                              {sym.symbolName}
                              {sym.parametersSummary != null ? `(${sym.parametersSummary})` : ''}
                            </span>
                            {sym.returnOrFieldType && (
                              <span className="font-mono text-[11px] text-indigo-300">
                                : {sym.returnOrFieldType}
                              </span>
                            )}
                          </div>
                          <span className="font-mono text-[11px] text-slate-500">
                            L{sym.startLine}–{sym.endLine}
                          </span>
                        </div>

                        <div className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 font-mono text-[11px] text-slate-400">
                          {sym.qualifiedName && <span>{sym.qualifiedName}</span>}
                          <span>{sym.filePath}</span>
                        </div>

                        {sym.springAnnotations && (
                          <div className="mt-2 flex flex-wrap gap-1.5">
                            <Badge variant="accent">Spring: {sym.springAnnotations}</Badge>
                          </div>
                        )}
                      </div>
                    ))}
                  </div>

                  <PaginationBar
                    pageData={symbolsPage}
                    onPageChange={loadSymbols}
                    loading={loadingSymbols}
                  />
                </>
              )}
            </div>
          )}

          {/* 3. Relationships */}
          {subTab === 'relationships' && (
            <div className="p-4">
              {loadingRelationships ? (
                <div className="py-10 text-center text-xs text-slate-400">
                  Loading extracted relationships...
                </div>
              ) : !relationshipsPage?.content?.length ? (
                <div className="py-10 text-center text-xs text-slate-500">
                  No type relationships were extracted for this run.
                </div>
              ) : (
                <>
                  <div className="space-y-2">
                    {relationshipsPage.content.map((rel) => (
                      <div
                        key={rel.id}
                        className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-atlas-border bg-atlas-bg p-3 font-mono text-xs"
                      >
                        <div className="flex min-w-0 flex-wrap items-center gap-2">
                          <GitFork className="h-3.5 w-3.5 shrink-0 text-indigo-400" />
                          <span className="text-slate-100">{rel.sourceSymbol}</span>
                          <ArrowRight className="h-3 w-3 text-slate-500" />
                          <Badge variant="neutral">{rel.relationshipType}</Badge>
                          <ArrowRight className="h-3 w-3 text-slate-500" />
                          <span className="text-blue-300">
                            {rel.targetQualifiedName || rel.targetName}
                          </span>
                        </div>

                        <Badge
                          variant={rel.resolutionStatus === 'RESOLVED' ? 'emerald' : 'neutral'}
                        >
                          {rel.resolutionStatus}
                        </Badge>
                      </div>
                    ))}
                  </div>

                  <PaginationBar
                    pageData={relationshipsPage}
                    onPageChange={loadRelationships}
                    loading={loadingRelationships}
                  />
                </>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

function PaginationBar({ pageData, onPageChange, loading }) {
  if (!pageData || pageData.totalPages <= 1) return null;

  return (
    <div className="mt-4 flex items-center justify-between border-t border-atlas-border pt-3 text-xs text-slate-400">
      <button
        type="button"
        disabled={!pageData.hasPrevious || loading}
        onClick={() => onPageChange(pageData.page - 1)}
        className="inline-flex items-center gap-1 rounded border border-slate-800 bg-atlas-bg px-2.5 py-1 disabled:opacity-40"
      >
        <ChevronLeft className="h-3.5 w-3.5" />
        Previous
      </button>
      <span className="font-mono text-[11px]">
        Page {pageData.page + 1} of {pageData.totalPages} ({pageData.totalElements} total)
      </span>
      <button
        type="button"
        disabled={!pageData.hasNext || loading}
        onClick={() => onPageChange(pageData.page + 1)}
        className="inline-flex items-center gap-1 rounded border border-slate-800 bg-atlas-bg px-2.5 py-1 disabled:opacity-40"
      >
        Next
        <ChevronRight className="h-3.5 w-3.5" />
      </button>
    </div>
  );
}
