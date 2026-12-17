import { useEffect, useState } from 'react';
import { AlertCircle, CheckCircle2, GitBranch, Loader2, Plus } from 'lucide-react';
import Button from '../common/Button';
import { connectRepository } from '../../services/repositoryService';
import { extractApiError } from '../../services/authService';
import { isValidGitHubRepoUrl } from '../../utils/formatters';

export default function ConnectRepositoryForm({ onConnected, onReconcileTimeout, initialUrl = '' }) {
  const [url, setUrl] = useState(initialUrl);
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const [successMessage, setSuccessMessage] = useState('');

  useEffect(() => {
    if (initialUrl) {
      setUrl(initialUrl);
    }
  }, [initialUrl]);

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) return;
    setErrorMessage('');
    setSuccessMessage('');

    const trimmed = url.trim();
    if (!trimmed) {
      setErrorMessage('Enter a public GitHub repository URL.');
      return;
    }

    if (!isValidGitHubRepoUrl(trimmed)) {
      setErrorMessage(
        'Enter a valid HTTPS GitHub repository URL (for example: https://github.com/spring-projects/spring-petclinic).'
      );
      return;
    }

    try {
      setSubmitting(true);
      const created = await connectRepository(trimmed);
      setUrl('');
      if (created.status === 'PROCESSING') {
        setSuccessMessage(
          `Connection active for ${created.fullName}. Indexing source files in the background...`
        );
      } else {
        setSuccessMessage(
          `Connected ${created.fullName} (${created.fileCount} source files indexed).`
        );
      }
      if (onConnected) {
        onConnected(created);
      }
    } catch (err) {
      if (err?.code === 'ECONNABORTED' && onReconcileTimeout) {
        const reconciled = await onReconcileTimeout(trimmed);
        if (reconciled) {
          setUrl('');
          if (reconciled.status === 'PROCESSING') {
            setSuccessMessage(
              `Connection started for ${reconciled.fullName}. Indexing source files in the background...`
            );
          } else if (reconciled.status === 'CONNECTED') {
            setSuccessMessage(
              `Connected ${reconciled.fullName} (${reconciled.fileCount} source files indexed).`
            );
          } else {
            setErrorMessage(
              `${reconciled.fullName} failed to sync: ${reconciled.syncError || 'Unexpected ingestion error.'}`
            );
          }
          return;
        }
      }
      const parsed = extractApiError(err, 'Unable to connect GitHub repository.');
      setErrorMessage(parsed.message);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="atlas-glass rounded-2xl p-6">
      <div className="flex flex-col gap-1">
        <div className="flex items-center justify-between gap-2">
          <h2 className="font-display text-base font-semibold text-white">
            Connect GitHub Repository
          </h2>
          <span className="hidden rounded-md border border-cyan-500/25 bg-cyan-500/10 px-2 py-0.5 font-mono text-[10px] text-cyan-300 sm:inline">
            Public HTTPS · Max 300 files
          </span>
        </div>
        <p className="text-xs text-slate-400">
          Paste a public GitHub repository URL to index eligible source files (up to 256 KB per
          file) for AST analysis, Architecture Explorer, RAG chat, and documentation.
        </p>
      </div>

      <form onSubmit={handleSubmit} className="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center">
        <div className="relative flex-1">
          <GitBranch className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-cyan-400/80" />
          <input
            type="url"
            value={url}
            disabled={submitting}
            onChange={(e) => {
              setUrl(e.target.value);
              if (errorMessage) setErrorMessage('');
              if (successMessage) setSuccessMessage('');
            }}
            placeholder="https://github.com/spring-projects/spring-petclinic"
            aria-label="Public GitHub repository URL"
            className="h-11 w-full rounded-xl border border-slate-800 bg-[#04070D]/80 pl-10 pr-3 font-mono text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-500/60 focus:outline-none disabled:opacity-60 sm:text-sm"
          />
        </div>

        <Button
          type="submit"
          variant="primary"
          size="lg"
          disabled={submitting}
          className="h-11 shrink-0 rounded-xl"
        >
          {submitting ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" />
              <span>Connecting...</span>
            </>
          ) : (
            <>
              <Plus className="h-4 w-4" />
              <span>Connect Repository</span>
            </>
          )}
        </Button>
      </form>

      {errorMessage && (
        <div
          role="alert"
          className="mt-3 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 px-3.5 py-2.5 text-xs text-rose-200"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
          <span>{errorMessage}</span>
        </div>
      )}

      {successMessage && (
        <div
          role="status"
          className="mt-3 flex items-start gap-2 rounded-xl border border-emerald-500/35 bg-emerald-500/10 px-3.5 py-2.5 text-xs text-emerald-200"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
          <span>{successMessage}</span>
        </div>
      )}
    </div>
  );
}
