import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  ArrowLeft,
  BookOpen,
  Clock,
  Cpu,
  ExternalLink,
  FileCode2,
  FolderTree,
  GitBranch,
  LayoutDashboard,
  Loader2,
  Network,
  Star,
  Trash2,
} from 'lucide-react';
import Badge from '../components/common/Badge';
import Button from '../components/common/Button';
import CodeExplorer from '../components/explorer/CodeExplorer';
import RepositoryAnalysisPanel, {
  ANALYSIS_STATUS_META,
} from '../components/repositories/RepositoryAnalysisPanel';
import RepositoryDocumentationPanel from '../components/repositories/RepositoryDocumentationPanel';

const ArchitectureExplorer = lazy(() => import('../components/architecture/ArchitectureExplorer'));

const MAX_CACHED_FILE_DETAILS = 30;

function isAbortError(err) {
  return err?.name === 'AbortError' || err?.code === 'ERR_CANCELED';
}
import { extractApiError } from '../services/authService';
import {
  getLatestRepositoryAnalysis,
  listCodeSymbols,
  startRepositoryAnalysis,
} from '../services/analysisService';
import {
  deleteRepository,
  getRepository,
  getRepositoryFile,
  listRepositoryFiles,
} from '../services/repositoryService';
import { formatDateTime } from '../utils/formatters';

export default function RepositoryDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const appliedDeepLinkRef = useRef('');

  const [repository, setRepository] = useState(null);
  const [loadingRepo, setLoadingRepo] = useState(true);
  const [repoError, setRepoError] = useState('');

  const [files, setFiles] = useState([]);
  const [loadingFiles, setLoadingFiles] = useState(true);
  const [filesError, setFilesError] = useState('');

  const [selectedFile, setSelectedFile] = useState(null);
  const [selectedFileDetail, setSelectedFileDetail] = useState(null);
  const [loadingFileDetail, setLoadingFileDetail] = useState(false);
  const [fileDetailError, setFileDetailError] = useState('');

  const [selectedSymbol, setSelectedSymbol] = useState(null);
  const [highlightLine, setHighlightLine] = useState(null);
  const [highlightEndLine, setHighlightEndLine] = useState(null);
  const [navigationNotice, setNavigationNotice] = useState('');

  const [viewMode, setViewMode] = useState('files');
  const [architectureMounted, setArchitectureMounted] = useState(false);
  const [cameFromArchitecture, setCameFromArchitecture] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const [analysis, setAnalysis] = useState(null);
  const [loadingAnalysis, setLoadingAnalysis] = useState(true);
  const [startingAnalysis, setStartingAnalysis] = useState(false);
  const [analysisError, setAnalysisError] = useState('');

  const fileContentCacheRef = useRef(new Map());
  const wasProcessingRef = useRef(false);

  const loadAllFiles = useCallback(
    async ({ signal } = {}) => {
      try {
        setLoadingFiles(true);
        setFilesError('');
        const firstPage = await listRepositoryFiles(id, { page: 0, size: 100, signal });
        if (signal?.aborted) return;

        const collected = firstPage?.content?.length ? [...firstPage.content] : [];
        const totalPages = Math.min(firstPage?.totalPages || 1, 5);
        if (firstPage?.hasNext && totalPages > 1) {
          const restIndices = [];
          for (let page = 1; page < totalPages; page += 1) {
            restIndices.push(page);
          }
          const restPages = await Promise.all(
            restIndices.map((page) => listRepositoryFiles(id, { page, size: 100, signal }))
          );
          if (signal?.aborted) return;
          for (const res of restPages) {
            if (res?.content?.length) {
              collected.push(...res.content);
            }
          }
        }

        setFiles(collected);
        if (collected.length > 0) {
          setSelectedFile((prev) => prev || collected[0]);
        }
      } catch (err) {
        if (isAbortError(err) || signal?.aborted) return;
        setFilesError(extractApiError(err, 'Unable to load repository files.').message);
      } finally {
        if (!signal?.aborted) {
          setLoadingFiles(false);
        }
      }
    },
    [id]
  );

  useEffect(() => {
    if (!files.length) return;
    const targetFileId = searchParams.get('fileId');
    const targetFilePath = searchParams.get('filePath');
    const targetTab = searchParams.get('tab');
    const rawLine = Number.parseInt(searchParams.get('line') || '', 10);
    const rawEndLine = Number.parseInt(searchParams.get('endLine') || '', 10);

    const deepLinkKey = `${id}|${targetTab || ''}|${targetFileId || ''}|${targetFilePath || ''}|${rawLine || ''}|${rawEndLine || ''}`;
    if ((!targetFileId && !targetFilePath && !targetTab) || appliedDeepLinkRef.current === deepLinkKey) {
      return;
    }

    appliedDeepLinkRef.current = deepLinkKey;

    if (targetTab === 'architecture') {
      setArchitectureMounted(true);
      setViewMode('architecture');
    } else if (targetTab === 'documentation') {
      setViewMode('documentation');
    } else if (targetTab === 'files' || targetFileId || targetFilePath) {
      setViewMode('files');
    }

    const matched =
      (targetFileId && files.find((f) => f.id === targetFileId)) ||
      (targetFilePath && files.find((f) => f.filePath === targetFilePath));

    if (matched) {
      setSelectedFile(matched);
      setSelectedSymbol(null);
      if (Number.isFinite(rawLine) && rawLine > 0) {
        setHighlightLine(rawLine);
        setHighlightEndLine(Number.isFinite(rawEndLine) && rawEndLine >= rawLine ? rawEndLine : null);
      } else {
        setHighlightLine(null);
        setHighlightEndLine(null);
      }
    }
  }, [id, files, searchParams]);

  useEffect(() => {
    fileContentCacheRef.current.clear();
    wasProcessingRef.current = false;
    const controller = new AbortController();
    const { signal } = controller;

    async function load() {
      try {
        setLoadingRepo(true);
        setRepoError('');
        const repoData = await getRepository(id, { signal });
        if (signal.aborted) return;
        setRepository(repoData);
      } catch (err) {
        if (signal.aborted || isAbortError(err)) return;
        setRepoError(extractApiError(err, 'Unable to load repository details.').message);
      } finally {
        if (!signal.aborted) setLoadingRepo(false);
      }
    }

    async function loadAnalysis() {
      try {
        setLoadingAnalysis(true);
        const latest = await getLatestRepositoryAnalysis(id, { signal });
        if (!signal.aborted) setAnalysis(latest);
      } catch (err) {
        if (!signal.aborted && !isAbortError(err) && err?.response?.status !== 404) {
          setAnalysisError(
            extractApiError(err, 'Unable to check repository analysis status.').message
          );
        }
      } finally {
        if (!signal.aborted) setLoadingAnalysis(false);
      }
    }

    load();
    loadAllFiles({ signal });
    loadAnalysis();

    return () => {
      controller.abort();
    };
  }, [id, loadAllFiles]);

  // Poll while repository is still synchronizing from GitHub (non-overlapping, pauses when hidden)
  useEffect(() => {
    if (repository?.status !== 'PROCESSING') return undefined;

    let active = true;
    let timerId = null;
    let pollController = null;

    const scheduleNext = () => {
      if (!active) return;
      timerId = setTimeout(async () => {
        if (!active) return;
        if (document.hidden) {
          scheduleNext();
          return;
        }
        pollController = new AbortController();
        try {
          const updated = await getRepository(id, { signal: pollController.signal });
          if (!active) return;
          setRepository(updated);
          if (updated.status !== 'PROCESSING') {
            return;
          }
        } catch {
          // Ignore transient/aborted poll errors
        }
        scheduleNext();
      }, 2500);
    };

    scheduleNext();

    return () => {
      active = false;
      if (timerId) clearTimeout(timerId);
      pollController?.abort();
    };
  }, [id, repository?.status]);

  // Reload file tree automatically without being aborted by polling teardown when ingestion completes
  useEffect(() => {
    if (repository?.status === 'PROCESSING') {
      wasProcessingRef.current = true;
      return undefined;
    }
    if (repository?.status === 'CONNECTED' && wasProcessingRef.current) {
      wasProcessingRef.current = false;
      const controller = new AbortController();
      loadAllFiles({ signal: controller.signal });
      return () => controller.abort();
    }
    return undefined;
  }, [id, repository?.status, loadAllFiles]);

  const isAnalysisRunning =
    analysis?.status === 'PENDING' || analysis?.status === 'IN_PROGRESS';

  // Poll while code analysis is running (non-overlapping, pauses when hidden)
  useEffect(() => {
    if (!isAnalysisRunning) return undefined;

    let active = true;
    let timerId = null;
    let pollController = null;

    const scheduleNext = () => {
      if (!active) return;
      timerId = setTimeout(async () => {
        if (!active) return;
        if (document.hidden) {
          scheduleNext();
          return;
        }
        pollController = new AbortController();
        try {
          const latest = await getLatestRepositoryAnalysis(id, { signal: pollController.signal });
          if (!active) return;
          setAnalysis(latest);
          if (latest?.status !== 'PENDING' && latest?.status !== 'IN_PROGRESS') {
            return;
          }
        } catch {
          // Ignore transient/aborted poll errors
        }
        scheduleNext();
      }, 2500);
    };

    scheduleNext();

    return () => {
      active = false;
      if (timerId) clearTimeout(timerId);
      pollController?.abort();
    };
  }, [id, isAnalysisRunning]);

  // Keep ArchitectureExplorer mounted once visited so filters/zoom/selection persist
  useEffect(() => {
    if (viewMode === 'architecture') {
      setArchitectureMounted(true);
    }
  }, [viewMode]);

  // Lazy-load and LRU-cache selected file content with clean AbortController cancellation
  useEffect(() => {
    const fileId = selectedFile?.id;
    if (!fileId) {
      setSelectedFileDetail(null);
      return undefined;
    }

    const cache = fileContentCacheRef.current;
    const cached = cache.get(fileId);
    if (cached) {
      // Refresh LRU recency
      cache.delete(fileId);
      cache.set(fileId, cached);
      setFileDetailError('');
      setLoadingFileDetail(false);
      setSelectedFileDetail(cached);
      return undefined;
    }

    const controller = new AbortController();

    async function loadContent() {
      try {
        setLoadingFileDetail(true);
        setFileDetailError('');
        const detail = await getRepositoryFile(id, fileId, { signal: controller.signal });
        if (controller.signal.aborted) return;

        if (cache.size >= MAX_CACHED_FILE_DETAILS) {
          const oldestKey = cache.keys().next().value;
          if (oldestKey !== undefined) {
            cache.delete(oldestKey);
          }
        }
        cache.set(fileId, detail);
        setSelectedFileDetail(detail);
      } catch (err) {
        if (controller.signal.aborted || isAbortError(err)) return;
        setFileDetailError(extractApiError(err, 'Unable to load file content.').message);
      } finally {
        if (!controller.signal.aborted) {
          setLoadingFileDetail(false);
        }
      }
    }

    loadContent();
    return () => {
      controller.abort();
    };
  }, [id, selectedFile?.id]);

  const handleSelectFile = useCallback((file) => {
    setNavigationNotice('');
    setSelectedFile(file);
    setSelectedSymbol(null);
    setHighlightLine(null);
    setHighlightEndLine(null);
    setCameFromArchitecture(false);
  }, []);

  const openLocationInCodeExplorer = useCallback(
    (target, { fromArchitecture = false } = {}) => {
      setNavigationNotice('');
      const matchedFile = files.find((f) => f.filePath === target?.filePath);
      if (!matchedFile) {
        setNavigationNotice(
          `Source file "${target?.filePath || target?.symbolName || 'target'}" is not available in the stored repository files.`
        );
        return;
      }

      setSelectedFile(matchedFile);
      setSelectedSymbol(target);
      if (target?.startLine && target.startLine > 0) {
        setHighlightLine(target.startLine);
        setHighlightEndLine(target.endLine >= target.startLine ? target.endLine : null);
      } else {
        setHighlightLine(null);
        setHighlightEndLine(null);
      }

      if (fromArchitecture) {
        setCameFromArchitecture(true);
      }
      setViewMode('files');
    },
    [files]
  );

  const handleSelectSymbol = useCallback(
    (symbol) => {
      openLocationInCodeExplorer(symbol, { fromArchitecture: false });
    },
    [openLocationInCodeExplorer]
  );

  const handleOpenArchNodeInCodeExplorer = useCallback(
    (archNode) => {
      openLocationInCodeExplorer(archNode, { fromArchitecture: true });
    },
    [openLocationInCodeExplorer]
  );

  const handleNavigateToDependency = useCallback(
    async (rawTargetSymbol) => {
      if (!rawTargetSymbol || !analysis?.id) return;
      setNavigationNotice('');

      const cleanTarget = rawTargetSymbol.includes('#')
        ? rawTargetSymbol.split('#')[0]
        : rawTargetSymbol;
      const simpleName = cleanTarget.includes('.')
        ? cleanTarget.split('.').pop()
        : cleanTarget;

      try {
        const res = await listCodeSymbols(id, analysis.id, {
          query: simpleName,
          page: 0,
          size: 50,
        });
        const items = res?.content || [];
        const matched =
          items.find((s) => s.qualifiedName === cleanTarget) ||
          items.find((s) => s.symbolName === simpleName && s.filePath);

        if (!matched) {
          setNavigationNotice(
            `No stored source file found for "${rawTargetSymbol}" (it may be an external library or JDK type).`
          );
          return;
        }

        openLocationInCodeExplorer(matched, { fromArchitecture: cameFromArchitecture });
      } catch (err) {
        setNavigationNotice(
          extractApiError(err, `Unable to resolve "${rawTargetSymbol}" location.`).message
        );
      }
    },
    [id, analysis?.id, openLocationInCodeExplorer, cameFromArchitecture]
  );

  const handleStartAnalysis = async () => {
    try {
      setStartingAnalysis(true);
      setAnalysisError('');
      const run = await startRepositoryAnalysis(id);
      setAnalysis(run);
      setViewMode('analysis');
    } catch (err) {
      setAnalysisError(extractApiError(err, 'Unable to start codebase analysis.').message);
    } finally {
      setStartingAnalysis(false);
    }
  };

  const handleDelete = async () => {
    try {
      setDeleting(true);
      await deleteRepository(id);
      navigate('/dashboard', { replace: true });
    } catch (err) {
      setRepoError(extractApiError(err, 'Unable to delete repository.').message);
      setConfirmDelete(false);
    } finally {
      setDeleting(false);
    }
  };

  if (loadingRepo) {
    return (
      <div className="flex min-h-[60vh] flex-col items-center justify-center px-4">
        <div className="h-7 w-7 animate-spin rounded-full border-2 border-slate-700 border-t-blue-400" />
        <p className="mt-4 text-sm text-slate-400">Loading repository...</p>
      </div>
    );
  }

  if (repoError || !repository) {
    return (
      <div className="mx-auto max-w-lg px-4 py-20 text-center">
        <AlertCircle className="mx-auto h-8 w-8 text-red-400" />
        <h1 className="mt-3 text-lg font-semibold text-slate-100">Repository unavailable</h1>
        <p className="mt-2 text-sm text-slate-400">
          {repoError || 'The requested repository could not be found.'}
        </p>
        <div className="mt-6">
          <Button to="/dashboard" variant="secondary">
            <ArrowLeft className="h-4 w-4" />
            Back to Dashboard
          </Button>
        </div>
      </div>
    );
  }

  const isFixedViewportMode = viewMode === 'files' || viewMode === 'architecture';

  return (
    <div
      className={`flex flex-col bg-atlas-bg ${
        isFixedViewportMode
          ? 'min-h-[calc(100vh-4rem)] lg:h-[calc(100vh-4rem)] lg:overflow-hidden'
          : 'min-h-[calc(100vh-4rem)]'
      }`}
    >
      {/* Repository Header & Navigation Tabs */}
      <div className="shrink-0 border-b border-atlas-border-subtle bg-atlas-surface/90 backdrop-blur-xl">
        <div className="mx-auto max-w-[1600px] px-4 py-4 sm:px-6">
          <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2.5">
                <Link
                  to="/dashboard"
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-[#04070D]/80 px-2.5 py-1 text-xs text-slate-300 transition-colors hover:border-cyan-500/40 hover:text-white"
                >
                  <ArrowLeft className="h-3.5 w-3.5" />
                  Dashboard
                </Link>

                <span className="font-mono text-sm font-semibold text-white">
                  {repository.fullName}
                </span>

                {repository.primaryLanguage && (
                  <Badge variant="cyan">{repository.primaryLanguage}</Badge>
                )}
                <Badge
                  variant={
                    repository.status === 'CONNECTED'
                      ? 'emerald'
                      : repository.status === 'FAILED'
                        ? 'amber'
                        : 'accent'
                  }
                >
                  {repository.status}
                </Badge>
              </div>

              <p className="mt-2 max-w-4xl text-xs leading-relaxed text-slate-400 sm:text-sm">
                {repository.description || 'No description provided for this repository.'}
              </p>
            </div>

            <div className="flex flex-wrap items-center gap-2.5">
              <Button
                variant="primary"
                size="sm"
                disabled={
                  isAnalysisRunning ||
                  startingAnalysis ||
                  repository.status !== 'CONNECTED'
                }
                onClick={handleStartAnalysis}
              >
                {isAnalysisRunning || startingAnalysis ? (
                  <>
                    <Loader2 className="h-3.5 w-3.5 animate-spin" />
                    <span>Analyzing...</span>
                  </>
                ) : (
                  <>
                    <Cpu className="h-3.5 w-3.5" />
                    <span>{analysis ? 'Re-analyze Codebase' : 'Analyze Codebase'}</span>
                  </>
                )}
              </Button>

              <a
                href={repository.htmlUrl}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1.5 rounded-md border border-slate-800 bg-atlas-bg px-3 py-1.5 text-xs font-medium text-slate-300 hover:border-slate-700 hover:text-white"
              >
                <span>GitHub</span>
                <ExternalLink className="h-3.5 w-3.5" />
              </a>

              {confirmDelete ? (
                <div className="flex items-center gap-2 rounded-md border border-red-500/30 bg-red-500/10 px-2.5 py-1">
                  <span className="text-xs text-red-200">Delete repo?</span>
                  <button
                    type="button"
                    disabled={deleting}
                    onClick={handleDelete}
                    className="atlas-solid-cta rounded bg-red-600 px-2 py-0.5 text-xs font-medium text-white hover:bg-red-500"
                  >
                    {deleting ? 'Deleting...' : 'Yes'}
                  </button>
                  <button
                    type="button"
                    disabled={deleting}
                    onClick={() => setConfirmDelete(false)}
                    className="rounded border border-slate-700 bg-atlas-bg px-2 py-0.5 text-xs text-slate-300"
                  >
                    No
                  </button>
                </div>
              ) : (
                <button
                  type="button"
                  onClick={() => setConfirmDelete(true)}
                  className="inline-flex items-center gap-1.5 rounded-md border border-slate-800 bg-atlas-bg px-3 py-1.5 text-xs font-medium text-slate-300 transition-colors hover:border-red-500/40 hover:text-red-300"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  <span>Remove</span>
                </button>
              )}
            </div>
          </div>

          <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 font-mono text-xs text-slate-400">
            <span className="inline-flex items-center gap-1.5">
              <GitBranch className="h-3.5 w-3.5 text-blue-400" />
              Branch: <strong className="text-slate-200">{repository.defaultBranch}</strong>
            </span>
            <span className="inline-flex items-center gap-1.5">
              <FileCode2 className="h-3.5 w-3.5 text-indigo-400" />
              Indexed files: <strong className="text-slate-200">{repository.fileCount}</strong>
            </span>
            <span className="inline-flex items-center gap-1.5">
              <Star className="h-3.5 w-3.5 text-amber-400" />
              {repository.starsCount} stars
            </span>
            <span className="inline-flex items-center gap-1.5">
              <Clock className="h-3.5 w-3.5 text-slate-500" />
              Synced {formatDateTime(repository.lastSynchronizedAt)}
            </span>
          </div>

          {/* Navigation Tabs: Overview / Files / Analysis / Architecture / Documentation */}
          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-800/80 pt-3">
            <div className="inline-flex flex-wrap gap-1 rounded-xl border border-slate-800 bg-[#04070D]/90 p-1">
              <button
                type="button"
                onClick={() => setViewMode('overview')}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium transition-all ${
                  viewMode === 'overview'
                    ? 'bg-gradient-to-r from-cyan-500/20 to-violet-500/20 text-white ring-1 ring-cyan-500/35'
                    : 'text-slate-400 hover:bg-slate-800/50 hover:text-slate-100'
                }`}
              >
                <LayoutDashboard className="h-3.5 w-3.5 text-cyan-400" />
                <span>Overview</span>
              </button>
              <button
                type="button"
                onClick={() => setViewMode('files')}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium transition-all ${
                  viewMode === 'files'
                    ? 'bg-gradient-to-r from-cyan-500/20 to-violet-500/20 text-white ring-1 ring-cyan-500/35'
                    : 'text-slate-400 hover:bg-slate-800/50 hover:text-slate-100'
                }`}
              >
                <FolderTree className="h-3.5 w-3.5 text-blue-400" />
                <span>Code Explorer ({files.length})</span>
              </button>
              <button
                type="button"
                onClick={() => setViewMode('analysis')}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium transition-all ${
                  viewMode === 'analysis'
                    ? 'bg-gradient-to-r from-cyan-500/20 to-violet-500/20 text-white ring-1 ring-cyan-500/35'
                    : 'text-slate-400 hover:bg-slate-800/50 hover:text-slate-100'
                }`}
              >
                <Cpu className="h-3.5 w-3.5 text-violet-400" />
                <span>Analysis</span>
                {analysis && (
                  <Badge
                    variant={ANALYSIS_STATUS_META[analysis.status]?.variant || 'neutral'}
                    className="ml-1"
                  >
                    {ANALYSIS_STATUS_META[analysis.status]?.label || analysis.status}
                  </Badge>
                )}
              </button>
              <button
                type="button"
                onClick={() => {
                  setArchitectureMounted(true);
                  setViewMode('architecture');
                }}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium transition-all ${
                  viewMode === 'architecture'
                    ? 'bg-gradient-to-r from-cyan-500/20 to-violet-500/20 text-white ring-1 ring-cyan-500/35'
                    : 'text-slate-400 hover:bg-slate-800/50 hover:text-slate-100'
                }`}
              >
                <Network className="h-3.5 w-3.5 text-emerald-400" />
                <span>Architecture</span>
              </button>
              <button
                type="button"
                onClick={() => setViewMode('documentation')}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium transition-all ${
                  viewMode === 'documentation'
                    ? 'bg-gradient-to-r from-cyan-500/20 to-violet-500/20 text-white ring-1 ring-cyan-500/35'
                    : 'text-slate-400 hover:bg-slate-800/50 hover:text-slate-100'
                }`}
              >
                <BookOpen className="h-3.5 w-3.5 text-amber-400" />
                <span>Documentation</span>
              </button>
            </div>

            {navigationNotice && (
              <div className="flex items-center gap-2 rounded-md border border-amber-500/30 bg-amber-500/10 px-3 py-1 text-xs text-amber-200">
                <span>{navigationNotice}</span>
                <button
                  type="button"
                  onClick={() => setNavigationNotice('')}
                  className="text-amber-300 hover:text-white"
                >
                  Dismiss
                </button>
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Overview Tab */}
      {viewMode === 'overview' && (
        <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6">
          <div className="grid gap-6 md:grid-cols-2">
            <div className="atlas-glass rounded-2xl p-6">
              <h2 className="font-mono text-xs font-semibold uppercase tracking-widest text-cyan-400">
                Repository Metadata
              </h2>
              <dl className="mt-4 space-y-3 text-xs">
                <div className="flex justify-between gap-4 border-b border-atlas-border-subtle pb-2">
                  <dt className="text-slate-500">Full Name</dt>
                  <dd className="font-mono text-slate-200">{repository.fullName}</dd>
                </div>
                <div className="flex justify-between gap-4 border-b border-atlas-border-subtle pb-2">
                  <dt className="text-slate-500">Default Branch</dt>
                  <dd className="font-mono text-slate-200">{repository.defaultBranch}</dd>
                </div>
                <div className="flex justify-between gap-4 border-b border-atlas-border-subtle pb-2">
                  <dt className="text-slate-500">Primary Language</dt>
                  <dd className="font-mono text-slate-200">
                    {repository.primaryLanguage || '—'}
                  </dd>
                </div>
                <div className="flex justify-between gap-4 border-b border-atlas-border-subtle pb-2">
                  <dt className="text-slate-500">Visibility</dt>
                  <dd className="font-mono uppercase text-slate-200">{repository.visibility}</dd>
                </div>
                <div className="flex justify-between gap-4 border-b border-atlas-border-subtle pb-2">
                  <dt className="text-slate-500">Stars / Forks</dt>
                  <dd className="font-mono text-slate-200">
                    {repository.starsCount} / {repository.forksCount}
                  </dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-slate-500">Last Synchronized</dt>
                  <dd className="font-mono text-slate-200">
                    {formatDateTime(repository.lastSynchronizedAt)}
                  </dd>
                </div>
              </dl>
            </div>

            <div className="atlas-glass flex flex-col justify-between rounded-2xl p-6">
              <div>
                <h2 className="font-mono text-xs font-semibold uppercase tracking-widest text-violet-400">
                  Workspace Actions
                </h2>
                <p className="mt-2 text-sm text-slate-300">
                  {analysis
                    ? `Latest Java AST analysis status: ${
                        ANALYSIS_STATUS_META[analysis.status]?.label || analysis.status
                      } (${analysis.totalTypes} types, ${analysis.totalMethods} methods).`
                    : 'Run JavaParser static analysis to inspect classes, interfaces, symbols, and interactive architecture graphs.'}
                </p>
              </div>

              <div className="mt-6 flex flex-wrap gap-2.5">
                <Button variant="secondary" size="sm" onClick={() => setViewMode('files')}>
                  <FolderTree className="h-3.5 w-3.5" />
                  Open Code Explorer
                </Button>
                <Button variant="secondary" size="sm" onClick={() => setViewMode('analysis')}>
                  <Cpu className="h-3.5 w-3.5" />
                  View Analysis
                </Button>
                <Button
                  variant="primary"
                  size="sm"
                  onClick={() => {
                    setArchitectureMounted(true);
                    setViewMode('architecture');
                  }}
                >
                  <Network className="h-3.5 w-3.5" />
                  Open Architecture Explorer
                </Button>
                <Button variant="secondary" size="sm" onClick={() => setViewMode('documentation')}>
                  <BookOpen className="h-3.5 w-3.5" />
                  Generate Documentation
                </Button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Integrated Code Explorer Tab */}
      {viewMode === 'files' && (
        <div className="flex min-h-0 flex-1 flex-col overflow-hidden">
          <CodeExplorer
            repositoryId={id}
            repositoryStatus={repository.status}
            repositorySyncError={repository.syncError}
            files={files}
            loadingFiles={loadingFiles}
            filesError={filesError}
            selectedFile={selectedFile}
            selectedFileDetail={selectedFileDetail}
            loadingFileDetail={loadingFileDetail}
            fileDetailError={fileDetailError}
            highlightLine={highlightLine}
            highlightEndLine={highlightEndLine}
            selectedSymbol={selectedSymbol}
            analysis={analysis}
            onSelectFile={handleSelectFile}
            onSelectSymbol={handleSelectSymbol}
            onNavigateToDependency={handleNavigateToDependency}
            cameFromArchitecture={cameFromArchitecture}
            onBackToArchitecture={() => {
              setArchitectureMounted(true);
              setViewMode('architecture');
            }}
          />
        </div>
      )}

      {/* Analysis Tab */}
      {viewMode === 'analysis' && (
        <div className="flex-1">
          <RepositoryAnalysisPanel
            repositoryId={id}
            repositoryStatus={repository.status}
            analysis={analysis}
            loadingAnalysis={loadingAnalysis}
            startingAnalysis={startingAnalysis}
            analysisError={analysisError}
            onStartAnalysis={handleStartAnalysis}
          />
        </div>
      )}

      {/* Documentation Tab */}
      {viewMode === 'documentation' && (
        <div className="flex-1">
          <RepositoryDocumentationPanel
            repositoryId={id}
            repositoryFullName={repository.fullName}
            repositoryStatus={repository.status}
            analysis={analysis}
            onOpenCitationInExplorer={(citation) => openLocationInCodeExplorer(citation)}
          />
        </div>
      )}

      {/* Architecture Explorer Tab (lazy-loaded and kept mounted once visited to preserve graph state) */}
      {architectureMounted && (
        <div className={viewMode === 'architecture' ? 'flex min-h-0 flex-1 flex-col overflow-hidden' : 'hidden'}>
          <Suspense
            fallback={
              <div className="flex min-h-[55vh] items-center justify-center">
                <Loader2 className="mr-2 h-5 w-5 animate-spin text-cyan-400" />
                <span className="text-xs text-slate-400">Loading Architecture Explorer...</span>
              </div>
            }
          >
            <ArchitectureExplorer
              repositoryId={id}
              repositoryStatus={repository.status}
              analysis={analysis}
              loadingAnalysis={loadingAnalysis}
              startingAnalysis={startingAnalysis}
              onStartAnalysis={handleStartAnalysis}
              onOpenNodeInCodeExplorer={handleOpenArchNodeInCodeExplorer}
            />
          </Suspense>
        </div>
      )}
    </div>
  );
}
