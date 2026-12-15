import { useState } from 'react';
import {
  AlertCircle,
  ArrowRight,
  Clock,
  FileCode2,
  GitBranch,
  Loader2,
  Star,
  Trash2,
} from 'lucide-react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import { formatDateTime } from '../../utils/formatters';

export default function RepositoryCard({ repository, onDelete, deleting = false }) {
  const [confirmDelete, setConfirmDelete] = useState(false);

  const isProcessing = repository.status === 'PROCESSING';
  const isFailed = repository.status === 'FAILED';

  return (
    <div className="atlas-glass atlas-glass-hover group flex h-full flex-col justify-between rounded-2xl p-5">
      <div>
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <p className="font-mono text-[11px] text-cyan-400/80">{repository.ownerUsername}</p>
            <h3 className="mt-0.5 truncate font-display text-base font-semibold text-white transition-colors group-hover:text-cyan-200">
              {repository.name}
            </h3>
          </div>

          <div className="flex shrink-0 items-center gap-1.5">
            {isProcessing && (
              <Badge variant="cyan">
                <Loader2 className="h-3 w-3 animate-spin" />
                Syncing
              </Badge>
            )}
            {isFailed && <Badge variant="danger">Failed</Badge>}
            {!isProcessing && !isFailed && repository.primaryLanguage && (
              <Badge variant="accent">{repository.primaryLanguage}</Badge>
            )}
          </div>
        </div>

        <p className="mt-2.5 line-clamp-2 min-h-[2.5rem] text-xs leading-relaxed text-slate-400">
          {repository.description || 'No repository description provided.'}
        </p>

        {isProcessing && (
          <div className="mt-3 flex items-center gap-2 rounded-xl border border-cyan-500/25 bg-cyan-500/10 px-3 py-2 text-xs text-cyan-200">
            <Loader2 className="h-3.5 w-3.5 shrink-0 animate-spin text-cyan-400" />
            <span>Indexing eligible source files from GitHub...</span>
          </div>
        )}

        {isFailed && (
          <div className="mt-3 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 px-3 py-2 text-xs text-rose-200">
            <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-rose-400" />
            <span className="line-clamp-2">
              {repository.syncError || 'Repository synchronization failed.'}
            </span>
          </div>
        )}

        <div className="mt-4 flex flex-wrap items-center gap-x-4 gap-y-2 border-t border-slate-800/80 pt-3 font-mono text-[11px] text-slate-400">
          <span className="inline-flex items-center gap-1">
            <Star className="h-3.5 w-3.5 text-amber-400" />
            {repository.starsCount}
          </span>
          <span className="inline-flex items-center gap-1">
            <GitBranch className="h-3.5 w-3.5 text-cyan-400" />
            {repository.defaultBranch}
          </span>
          <span className="inline-flex items-center gap-1">
            <FileCode2 className="h-3.5 w-3.5 text-violet-400" />
            {isProcessing ? 'Indexing...' : `${repository.fileCount} files`}
          </span>
        </div>

        <div className="mt-2 flex items-center gap-1.5 text-[11px] text-slate-500">
          <Clock className="h-3 w-3 shrink-0" />
          <span>
            {isProcessing
              ? 'Synchronizing now'
              : `Synced ${formatDateTime(repository.lastSynchronizedAt)}`}
          </span>
        </div>
      </div>

      <div className="mt-5 border-t border-slate-800/80 pt-3.5">
        {confirmDelete ? (
          <div className="flex flex-col gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3">
            <p className="text-xs text-rose-200">
              Remove <span className="font-mono font-semibold">{repository.fullName}</span> and all
              indexed files?
            </p>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={deleting}
                onClick={() => onDelete(repository.id)}
                className="atlas-solid-cta inline-flex flex-1 items-center justify-center rounded-lg bg-rose-600 px-2.5 py-1.5 text-xs font-medium text-white hover:bg-rose-500 disabled:opacity-60"
              >
                {deleting ? 'Removing...' : 'Confirm Delete'}
              </button>
              <button
                type="button"
                disabled={deleting}
                onClick={() => setConfirmDelete(false)}
                className="inline-flex items-center justify-center rounded-lg border border-slate-700 bg-[#04070D] px-2.5 py-1.5 text-xs text-slate-300 hover:text-white"
              >
                Cancel
              </button>
            </div>
          </div>
        ) : (
          <div className="flex items-center justify-between gap-2">
            {isProcessing ? (
              <Button variant="secondary" size="sm" disabled className="flex-1 rounded-xl">
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
                <span>Indexing files...</span>
              </Button>
            ) : (
              <Button
                to={`/repositories/${repository.id}`}
                variant={isFailed ? 'secondary' : 'primary'}
                size="sm"
                className="flex-1 rounded-xl"
              >
                <span>{isFailed ? 'View Details' : 'Open Workspace'}</span>
                <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" />
              </Button>
            )}

            <button
              type="button"
              onClick={() => setConfirmDelete(true)}
              aria-label={`Remove ${repository.fullName}`}
              title="Remove repository"
              className="inline-flex h-8 w-8 items-center justify-center rounded-lg border border-slate-800 bg-[#04070D]/80 text-slate-400 transition-colors hover:border-rose-500/40 hover:text-rose-300"
            >
              <Trash2 className="h-3.5 w-3.5" />
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
