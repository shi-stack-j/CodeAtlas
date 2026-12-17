import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Activity,
  AlertCircle,
  CheckCircle2,
  FileCode2,
  FolderGit2,
  KeyRound,
  MessageSquare,
  RefreshCw,
  Sparkles,
  User,
} from 'lucide-react';
import Button from '../components/common/Button';
import {
  PageTransition,
  SkeletonBlock,
  StaggerContainer,
  StaggerItem,
} from '../components/common/MotionPrimitives';
import ConnectRepositoryForm from '../components/repositories/ConnectRepositoryForm';
import RepositoryCard from '../components/repositories/RepositoryCard';
import { useAuth } from '../hooks/useAuth';
import { extractApiError } from '../services/authService';
import { deleteRepository, listRepositories } from '../services/repositoryService';

const POLL_INTERVAL_MS = 2000;

export default function DashboardPage() {
  const { user } = useAuth();
  const [searchParams] = useSearchParams();
  const initialRepoUrl = searchParams.get('repoUrl') || '';

  const [repositories, setRepositories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [feedbackMessage, setFeedbackMessage] = useState('');
  const [deletingId, setDeletingId] = useState(null);

  const processingIdsRef = useRef(new Set());

  const applyRepositorySnapshot = useCallback((nextList) => {
    const previouslyProcessing = processingIdsRef.current;

    for (const repo of nextList) {
      if (previouslyProcessing.has(repo.id) && repo.status !== 'PROCESSING') {
        if (repo.status === 'CONNECTED') {
          setFeedbackMessage(
            `${repo.fullName} finished indexing (${repo.fileCount} source files).`
          );
        } else if (repo.status === 'FAILED') {
          setErrorMessage(
            `${repo.fullName} failed to sync: ${repo.syncError || 'Unexpected ingestion error.'}`
          );
        }
      }
    }

    processingIdsRef.current = new Set(
      nextList.filter((r) => r.status === 'PROCESSING').map((r) => r.id)
    );
    setRepositories(nextList);
  }, []);

  const loadRepositories = useCallback(
    async ({ silent = false, signal } = {}) => {
      try {
        if (!silent) {
          setLoading(true);
          setErrorMessage('');
        }
        const data = await listRepositories({ signal });
        if (signal?.aborted) return [];
        applyRepositorySnapshot(data);
        return data;
      } catch (err) {
        if (signal?.aborted || err?.name === 'AbortError' || err?.code === 'ERR_CANCELED') {
          return null;
        }
        if (!silent) {
          const parsed = extractApiError(err, 'Unable to load connected repositories.');
          setErrorMessage(parsed.message);
        }
        return null;
      } finally {
        if (!silent && !signal?.aborted) {
          setLoading(false);
        }
      }
    },
    [applyRepositorySnapshot]
  );

  useEffect(() => {
    const controller = new AbortController();
    loadRepositories({ signal: controller.signal });
    return () => controller.abort();
  }, [loadRepositories]);

  const hasProcessingRepo = repositories.some((repo) => repo.status === 'PROCESSING');

  useEffect(() => {
    if (!hasProcessingRepo) return undefined;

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
        await loadRepositories({ silent: true, signal: pollController.signal });
        scheduleNext();
      }, POLL_INTERVAL_MS);
    };

    scheduleNext();

    return () => {
      active = false;
      if (timerId) clearTimeout(timerId);
      pollController?.abort();
    };
  }, [hasProcessingRepo, loadRepositories]);

  const stats = useMemo(() => {
    const totalFiles = repositories.reduce((sum, r) => sum + (r.fileCount || 0), 0);
    const readyCount = repositories.filter((r) => r.status === 'CONNECTED').length;
    const syncingCount = repositories.filter((r) => r.status === 'PROCESSING').length;
    return { totalFiles, readyCount, syncingCount };
  }, [repositories]);

  const handleConnected = (newRepo) => {
    setFeedbackMessage('');
    setErrorMessage('');
    if (newRepo.status === 'PROCESSING') {
      processingIdsRef.current.add(newRepo.id);
    }
    setRepositories((prev) => [newRepo, ...prev.filter((r) => r.id !== newRepo.id)]);
  };

  const handleReconcileTimeout = useCallback(
    async (submittedUrl) => {
      const match = /github\.com\/([^/\s]+)\/([^/?#\s]+)/i.exec(submittedUrl || '');
      const targetFullName = match
        ? `${match[1]}/${match[2].replace(/\.git$/i, '')}`.toLowerCase()
        : null;
      const latest = await loadRepositories({ silent: true });
      if (!Array.isArray(latest) || !targetFullName) return null;
      return latest.find((r) => r.fullName?.toLowerCase() === targetFullName) || null;
    },
    [loadRepositories]
  );

  const handleDelete = async (repositoryId) => {
    try {
      setDeletingId(repositoryId);
      setErrorMessage('');
      setFeedbackMessage('');
      await deleteRepository(repositoryId);
      processingIdsRef.current.delete(repositoryId);
      setRepositories((prev) => prev.filter((r) => r.id !== repositoryId));
      setFeedbackMessage('Repository removed successfully.');
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to delete repository.');
      setErrorMessage(parsed.message);
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <PageTransition className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      {/* Command Center Header */}
      <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-800/80 pb-6">
        <div>
          <div className="inline-flex items-center gap-2 rounded-full border border-cyan-500/30 bg-cyan-500/10 px-3 py-0.5 font-mono text-[11px] uppercase tracking-wider text-cyan-300">
            <Sparkles className="h-3 w-3" />
            Command Center
          </div>
          <h1 className="mt-3 font-display text-2xl font-bold tracking-tight text-white sm:text-3xl">
            Connected Repositories
          </h1>
          <p className="mt-1 text-sm text-slate-400">
            Welcome back, <span className="font-medium text-slate-100">{user?.name}</span>. Manage
            codebases, launch Java AST analysis, explore graphs, and query RAG AI.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button to="/ai/chat" variant="primary" size="sm">
            <MessageSquare className="h-3.5 w-3.5" />
            AI Chat
          </Button>
          <Button to="/settings/ai" variant="secondary" size="sm">
            <KeyRound className="h-3.5 w-3.5 text-violet-400" />
            AI Settings
          </Button>
          <Button to="/workspace/sample" variant="ghost" size="sm">
            Sample Demo
          </Button>
          <Button to="/profile" variant="ghost" size="sm">
            <User className="h-3.5 w-3.5" />
            Profile
          </Button>
        </div>
      </div>

      {/* Telemetry KPI Strip */}
      <div className="mt-6 grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="atlas-glass rounded-2xl p-4">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Connected Repositories</span>
            <FolderGit2 className="h-4 w-4 text-cyan-400" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-white">{repositories.length}</p>
          <p className="mt-0.5 font-mono text-[11px] text-slate-500">
            {stats.readyCount} ready for exploration
          </p>
        </div>

        <div className="atlas-glass rounded-2xl p-4">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Indexed Source Files</span>
            <FileCode2 className="h-4 w-4 text-violet-400" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-white">
            {stats.totalFiles.toLocaleString()}
          </p>
          <p className="mt-0.5 font-mono text-[11px] text-slate-500">
            Stored &amp; searchable in MySQL
          </p>
        </div>

        <div className="atlas-glass rounded-2xl p-4">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Ingestion Pipeline</span>
            <Activity className="h-4 w-4 text-emerald-400" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-white">
            {stats.syncingCount > 0 ? `${stats.syncingCount} Active` : 'Idle'}
          </p>
          <p className="mt-0.5 font-mono text-[11px] text-slate-500">
            {stats.syncingCount > 0 ? 'Auto-polling every 2s' : 'Ready to ingest GitHub URL'}
          </p>
        </div>
      </div>

      {/* Connect Form */}
      <div className="mt-6">
        <ConnectRepositoryForm
          onConnected={handleConnected}
          onReconcileTimeout={handleReconcileTimeout}
          initialUrl={initialRepoUrl}
        />
      </div>

      {/* Repository Grid */}
      <div className="mt-10">
        <div className="mb-4 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <FolderGit2 className="h-4 w-4 text-cyan-400" />
            <h2 className="font-display text-sm font-semibold text-slate-100">
              Your Repositories ({repositories.length})
            </h2>
          </div>

          <button
            type="button"
            onClick={() => loadRepositories()}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-atlas-surface/90 px-3 py-1.5 text-xs text-slate-300 transition-colors hover:border-cyan-500/40 hover:text-white disabled:opacity-60"
          >
            <RefreshCw className={`h-3 w-3 ${loading || hasProcessingRepo ? 'animate-spin text-cyan-400' : ''}`} />
            <span>{hasProcessingRepo ? 'Syncing...' : 'Refresh'}</span>
          </button>
        </div>

        {feedbackMessage && (
          <div
            role="status"
            className="mb-4 flex items-center gap-2 rounded-xl border border-emerald-500/35 bg-emerald-500/10 px-4 py-2.5 text-xs text-emerald-200"
          >
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-400" />
            <span>{feedbackMessage}</span>
          </div>
        )}

        {errorMessage && (
          <div
            role="alert"
            className="mb-4 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 px-4 py-2.5 text-xs text-rose-200"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
            <span>{errorMessage}</span>
          </div>
        )}

        {loading ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {[1, 2, 3].map((item) => (
              <SkeletonBlock key={item} className="h-56 rounded-2xl" />
            ))}
          </div>
        ) : repositories.length === 0 ? (
          <div className="atlas-glass rounded-2xl border-dashed border-slate-700/80 px-6 py-14 text-center">
            <FolderGit2 className="mx-auto h-10 w-10 text-cyan-400/60" />
            <h3 className="mt-3 font-display text-base font-semibold text-white">
              No connected repositories yet
            </h3>
            <p className="mx-auto mt-1.5 max-w-md text-xs leading-relaxed text-slate-400">
              Connect a public GitHub repository above (such as{' '}
              <code className="rounded bg-slate-900 px-1.5 py-0.5 font-mono text-cyan-300">
                https://github.com/spring-projects/spring-petclinic
              </code>
              ) to index source files, run Java AST analysis, and explore its architecture.
            </p>
          </div>
        ) : (
          <StaggerContainer immediate className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {repositories.map((repo) => (
              <StaggerItem key={repo.id}>
                <RepositoryCard
                  repository={repo}
                  onDelete={handleDelete}
                  deleting={deletingId === repo.id}
                />
              </StaggerItem>
            ))}
          </StaggerContainer>
        )}
      </div>
    </PageTransition>
  );
}
