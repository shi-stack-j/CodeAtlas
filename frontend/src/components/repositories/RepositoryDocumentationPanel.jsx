import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  BookOpen,
  Check,
  Compass,
  Copy,
  Database,
  Download,
  Eye,
  EyeOff,
  FileCode2,
  KeyRound,
  Layers,
  Loader2,
  RefreshCw,
  Server,
  Settings,
  ShieldCheck,
  Sparkles,
  Wrench,
} from 'lucide-react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import MarkdownMessage from '../chat/MarkdownMessage';
import { useAiSession } from '../../context/AiSessionContext';
import { listAiConfigurations } from '../../services/aiService';
import {
  generateRepositoryDocument,
  listRepositoryDocuments,
} from '../../services/documentationService';
import { extractApiError } from '../../services/authService';
import { formatDateTime } from '../../utils/formatters';

const DOCUMENT_CATEGORIES = [
  {
    id: 'PROJECT_OVERVIEW',
    label: 'Project Overview',
    shortDesc: 'Purpose, languages, tech stack & structure',
    icon: BookOpen,
  },
  {
    id: 'ARCHITECTURE',
    label: 'Architecture Documentation',
    shortDesc: 'Packages, layers, key classes & dependencies',
    icon: Layers,
  },
  {
    id: 'API_DOCUMENTATION',
    label: 'API Documentation',
    shortDesc: 'Controllers, endpoints, DTOs & responses',
    icon: Server,
  },
  {
    id: 'DATABASE_DOCUMENTATION',
    label: 'Database Documentation',
    shortDesc: 'Entities, fields, relationships & repositories',
    icon: Database,
  },
  {
    id: 'SETUP_GUIDE',
    label: 'Setup & Installation Guide',
    shortDesc: 'Requirements, env vars, database & run steps',
    icon: Wrench,
  },
  {
    id: 'ONBOARDING_GUIDE',
    label: 'Developer Onboarding Guide',
    shortDesc: 'Entry points, request flow & reading order',
    icon: Compass,
  },
];

const PROVIDER_LABELS = {
  GEMINI: 'Google Gemini',
  OPENAI: 'OpenAI',
  GROQ: 'Groq',
  CUSTOM_OPENAI_COMPATIBLE: 'Custom OpenAI-Compatible',
};

/**
 * Repository Documentation Generator workspace panel.
 */
export default function RepositoryDocumentationPanel({
  repositoryId,
  repositoryFullName,
  repositoryStatus,
  analysis,
  onOpenCitationInExplorer,
}) {
  const { getSessionKey, setSessionKey, clearSessionKey } = useAiSession();

  const [selectedCategory, setSelectedCategory] = useState(DOCUMENT_CATEGORIES[0].id);
  const [documentsByCategory, setDocumentsByCategory] = useState({});
  const [configurations, setConfigurations] = useState([]);
  const [selectedConfigId, setSelectedConfigId] = useState('');

  const [loading, setLoading] = useState(true);
  const [generatingCategory, setGeneratingCategory] = useState(null);
  const [errorMessage, setErrorMessage] = useState('');
  const [copied, setCopied] = useState(false);

  const [sessionKeyDraft, setSessionKeyDraft] = useState('');
  const [showSessionKey, setShowSessionKey] = useState(false);

  const loadInitial = useCallback(
    async ({ signal } = {}) => {
      setLoading(true);
      setErrorMessage('');
      try {
        const [docs, configs] = await Promise.all([
          listRepositoryDocuments(repositoryId, { signal }),
          listAiConfigurations({ signal }),
        ]);
        if (signal?.aborted) return;

        const mapped = {};
        for (const doc of docs || []) {
          mapped[doc.category] = doc;
        }
        setDocumentsByCategory(mapped);
        setConfigurations(configs || []);

        if (configs && configs.length > 0) {
          setSelectedConfigId((prev) =>
            configs.some((c) => c.id === prev) ? prev : configs[0].id
          );
        }
      } catch (err) {
        if (signal?.aborted || err?.name === 'AbortError' || err?.code === 'ERR_CANCELED') return;
        setErrorMessage(extractApiError(err, 'Unable to load repository documentation.').message);
      } finally {
        if (!signal?.aborted) setLoading(false);
      }
    },
    [repositoryId]
  );

  useEffect(() => {
    const controller = new AbortController();
    loadInitial({ signal: controller.signal });
    return () => controller.abort();
  }, [loadInitial]);

  const selectedConfig = useMemo(
    () => configurations.find((cfg) => cfg.id === selectedConfigId) || configurations[0] || null,
    [configurations, selectedConfigId]
  );

  const activeCategoryMeta = useMemo(
    () => DOCUMENT_CATEGORIES.find((c) => c.id === selectedCategory) || DOCUMENT_CATEGORIES[0],
    [selectedCategory]
  );

  const activeDocument = documentsByCategory[selectedCategory] || null;
  const activeSessionKey = selectedConfig ? getSessionKey(selectedConfig.providerId) : '';
  const needsSessionKey =
    selectedConfig?.credentialMode === 'SESSION_ONLY' && !activeSessionKey;
  const isGeneratingCurrent = generatingCategory === selectedCategory;
  const isGeneratingAny = generatingCategory !== null;

  const handleApplySessionKey = (event) => {
    event.preventDefault();
    if (!selectedConfig || !sessionKeyDraft.trim()) return;
    setSessionKey(selectedConfig.providerId, sessionKeyDraft.trim());
    setSessionKeyDraft('');
    setShowSessionKey(false);
    setErrorMessage('');
  };

  const handleGenerate = async () => {
    if (!selectedConfig || isGeneratingAny || repositoryStatus !== 'CONNECTED') {
      return;
    }

    if (selectedConfig.credentialMode === 'SESSION_ONLY' && !activeSessionKey) {
      setErrorMessage(
        `Enter your session-only API key for ${PROVIDER_LABELS[selectedConfig.providerId] || selectedConfig.providerId} first.`
      );
      return;
    }

    setErrorMessage('');
    setGeneratingCategory(selectedCategory);
    try {
      const generated = await generateRepositoryDocument(repositoryId, {
        category: selectedCategory,
        configurationId: selectedConfig.id,
        providerId: selectedConfig.providerId,
        sessionApiKey:
          selectedConfig.credentialMode === 'SESSION_ONLY' ? activeSessionKey : undefined,
      });
      setDocumentsByCategory((prev) => ({
        ...prev,
        [generated.category]: generated,
      }));
    } catch (err) {
      setErrorMessage(
        extractApiError(err, 'Failed to generate documentation for this repository.').message
      );
    } finally {
      setGeneratingCategory(null);
    }
  };

  const handleCopyMarkdown = async () => {
    if (!activeDocument?.content) return;
    try {
      await navigator.clipboard.writeText(activeDocument.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard write unavailable
    }
  };

  const handleDownloadMarkdown = () => {
    if (!activeDocument?.content) return;
    const safeRepo = (repositoryFullName || 'repository').replace(/[^a-zA-Z0-9._-]+/g, '-');
    const safeCat = activeCategoryMeta.id.toLowerCase().replace(/_/g, '-');
    const filename = `${safeRepo}-${safeCat}.md`;

    const blob = new Blob([activeDocument.content], { type: 'text/markdown;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  };

  if (loading) {
    return (
      <div className="mx-auto flex w-full max-w-6xl items-center justify-center px-4 py-16 text-sm text-slate-400">
        <Loader2 className="mr-2.5 h-5 w-5 animate-spin text-indigo-400" />
        Loading persisted repository documentation...
      </div>
    );
  }

  return (
    <div className="mx-auto w-full max-w-6xl px-4 py-6 sm:px-6">
      <div className="grid gap-6 lg:grid-cols-[290px_1fr]">
        {/* Left column: Documentation categories */}
        <aside className="space-y-2">
          <div className="atlas-glass rounded-2xl p-4">
            <h2 className="font-mono text-xs font-semibold uppercase tracking-widest text-cyan-400">
              Documentation Categories
            </h2>
            <p className="mt-1 text-xs text-slate-500">
              Generated directly from indexed repository files, AST symbols, and code relationships.
            </p>

            <div className="mt-3 space-y-1.5">
              {DOCUMENT_CATEGORIES.map((category) => {
                const Icon = category.icon;
                const persisted = documentsByCategory[category.id];
                const isSelected = selectedCategory === category.id;
                const isGeneratingThis = generatingCategory === category.id;

                return (
                  <button
                    key={category.id}
                    type="button"
                    onClick={() => {
                      setSelectedCategory(category.id);
                      setErrorMessage('');
                    }}
                    className={`w-full rounded-lg border px-3 py-2.5 text-left transition ${
                      isSelected
                        ? 'border-indigo-500/40 bg-indigo-500/10 text-white'
                        : 'border-slate-800/70 bg-atlas-bg/60 text-slate-300 hover:border-slate-700 hover:bg-slate-900/70'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex min-w-0 items-center gap-2">
                        <Icon
                          className={`h-4 w-4 shrink-0 ${
                            isSelected ? 'text-indigo-400' : 'text-slate-400'
                          }`}
                        />
                        <span className="truncate text-xs font-semibold">{category.label}</span>
                      </div>
                      {isGeneratingThis ? (
                        <Loader2 className="h-3.5 w-3.5 shrink-0 animate-spin text-indigo-400" />
                      ) : persisted ? (
                        <Badge variant="success">v{persisted.version}</Badge>
                      ) : (
                        <Badge variant="neutral">Empty</Badge>
                      )}
                    </div>
                    <p className="mt-1 pl-6 text-[11px] leading-snug text-slate-500">
                      {category.shortDesc}
                    </p>
                  </button>
                );
              })}
            </div>
          </div>

          {!analysis && (
            <div className="rounded-xl border border-amber-500/30 bg-amber-500/5 p-3.5 text-xs text-amber-200">
              Java AST analysis has not completed yet. Documentation will still use indexed files,
              but running <strong>Analyze Codebase</strong> improves API, Entity, and Architecture
              accuracy.
            </div>
          )}
        </aside>

        {/* Right column: Provider toolbar + Markdown preview */}
        <section className="min-w-0 space-y-4">
          {/* Control bar */}
          <div className="atlas-glass rounded-2xl p-4 sm:p-5">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <div className="flex items-center gap-2">
                  <h2 className="text-base font-semibold text-white">
                    {activeCategoryMeta.label}
                  </h2>
                  {activeDocument && (
                    <Badge variant="accent">Version {activeDocument.version}</Badge>
                  )}
                </div>
                <p className="mt-1 text-xs text-slate-400">{activeCategoryMeta.shortDesc}</p>
              </div>

              {configurations.length > 0 ? (
                <div className="flex flex-wrap items-center gap-2">
                  <label htmlFor="doc-provider-select" className="sr-only">
                    AI Provider
                  </label>
                  <select
                    id="doc-provider-select"
                    value={selectedConfig?.id || ''}
                    onChange={(e) => setSelectedConfigId(e.target.value)}
                    disabled={isGeneratingAny}
                    className="rounded-md border border-slate-700/80 bg-atlas-bg px-2.5 py-1.5 text-xs text-slate-200 focus:border-indigo-500 focus:outline-none disabled:opacity-60"
                  >
                    {configurations.map((cfg) => (
                      <option key={cfg.id} value={cfg.id}>
                        {(PROVIDER_LABELS[cfg.providerId] || cfg.providerId)} ({cfg.selectedModelId})
                      </option>
                    ))}
                  </select>

                  <Button
                    type="button"
                    variant="primary"
                    size="sm"
                    disabled={
                      isGeneratingAny ||
                      needsSessionKey ||
                      repositoryStatus !== 'CONNECTED'
                    }
                    onClick={handleGenerate}
                  >
                    {isGeneratingCurrent ? (
                      <>
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                        <span>Generating...</span>
                      </>
                    ) : activeDocument ? (
                      <>
                        <RefreshCw className="h-3.5 w-3.5" />
                        <span>Regenerate</span>
                      </>
                    ) : (
                      <>
                        <Sparkles className="h-3.5 w-3.5" />
                        <span>Generate</span>
                      </>
                    )}
                  </Button>
                </div>
              ) : (
                <Button to="/settings/ai" variant="primary" size="sm">
                  <Settings className="h-3.5 w-3.5" />
                  Configure AI Provider
                </Button>
              )}
            </div>

            {/* Session-only key prompt when required */}
            {selectedConfig?.credentialMode === 'SESSION_ONLY' && (
              <div className="mt-3 rounded-lg border border-amber-500/30 bg-amber-500/5 px-3 py-2 text-xs">
                {needsSessionKey ? (
                  <form
                    onSubmit={handleApplySessionKey}
                    className="flex flex-col gap-2 sm:flex-row sm:items-center"
                  >
                    <div className="flex flex-1 items-center gap-2 text-amber-200">
                      <KeyRound className="h-4 w-4 shrink-0 text-amber-400" />
                      <span>
                        Session-only provider: enter your{' '}
                        <strong>{PROVIDER_LABELS[selectedConfig.providerId]}</strong> API key in
                        memory (never stored in MySQL).
                      </span>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <div className="relative">
                        <input
                          type={showSessionKey ? 'text' : 'password'}
                          value={sessionKeyDraft}
                          onChange={(e) => setSessionKeyDraft(e.target.value)}
                          placeholder="Paste session API key..."
                          className="w-48 rounded-md border border-slate-700 bg-atlas-bg py-1 pl-2.5 pr-8 text-xs text-white placeholder-slate-500 focus:border-indigo-500 focus:outline-none"
                        />
                        <button
                          type="button"
                          onClick={() => setShowSessionKey((prev) => !prev)}
                          className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white"
                          aria-label={showSessionKey ? 'Hide key' : 'Show key'}
                        >
                          {showSessionKey ? (
                            <EyeOff className="h-3.5 w-3.5" />
                          ) : (
                            <Eye className="h-3.5 w-3.5" />
                          )}
                        </button>
                      </div>
                      <Button type="submit" size="sm" variant="primary" disabled={!sessionKeyDraft.trim()}>
                        Use Key
                      </Button>
                    </div>
                  </form>
                ) : (
                  <div className="flex flex-wrap items-center justify-between gap-2 text-slate-300">
                    <div className="flex items-center gap-2">
                      <ShieldCheck className="h-4 w-4 text-emerald-400" />
                      <span>
                        Session-only key active in memory for{' '}
                        <strong className="text-white">
                          {PROVIDER_LABELS[selectedConfig.providerId]}
                        </strong>
                        .
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() => clearSessionKey(selectedConfig.providerId)}
                      className="text-amber-300 underline-offset-2 hover:underline"
                    >
                      Clear key
                    </button>
                  </div>
                )}
              </div>
            )}

            {errorMessage && (
              <div className="mt-3 flex items-start gap-2 rounded-lg border border-rose-500/30 bg-rose-500/10 px-3 py-2.5 text-xs text-rose-200">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
                <span>{errorMessage}</span>
              </div>
            )}
          </div>

          {/* Document Body / Progress / Empty State */}
          {isGeneratingCurrent ? (
            <div className="rounded-xl border border-indigo-500/30 bg-atlas-surface p-10 text-center">
              <Loader2 className="mx-auto mb-3 h-7 w-7 animate-spin text-indigo-400" />
              <h3 className="text-sm font-semibold text-white">
                Generating {activeCategoryMeta.label}...
              </h3>
              <p className="mt-1.5 text-xs text-slate-400">
                Inspecting indexed repository files, AST symbols, and relationships via{' '}
                {PROVIDER_LABELS[selectedConfig?.providerId] || 'AI'} ({selectedConfig?.selectedModelId}
                ).
              </p>
            </div>
          ) : activeDocument ? (
            <div className="atlas-glass rounded-2xl">
              {/* Document metadata & export bar */}
              <div className="flex flex-wrap items-center justify-between gap-3 border-b border-atlas-border-subtle px-5 py-3">
                <div className="flex flex-wrap items-center gap-2 text-[11px] text-slate-400">
                  <span>
                    Model:{' '}
                    <strong className="font-mono text-slate-200">{activeDocument.modelId}</strong>
                  </span>
                  <span>·</span>
                  <span>Updated {formatDateTime(activeDocument.updatedAt)}</span>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={handleCopyMarkdown}
                    className="inline-flex items-center gap-1.5 rounded-md border border-slate-700/80 bg-atlas-bg px-2.5 py-1 text-xs font-medium text-slate-200 transition hover:border-slate-600 hover:text-white"
                  >
                    {copied ? (
                      <>
                        <Check className="h-3.5 w-3.5 text-emerald-400" />
                        <span className="text-emerald-400">Copied</span>
                      </>
                    ) : (
                      <>
                        <Copy className="h-3.5 w-3.5" />
                        <span>Copy Markdown</span>
                      </>
                    )}
                  </button>
                  <button
                    type="button"
                    onClick={handleDownloadMarkdown}
                    className="inline-flex items-center gap-1.5 rounded-md border border-slate-700/80 bg-atlas-bg px-2.5 py-1 text-xs font-medium text-slate-200 transition hover:border-indigo-500/40 hover:text-indigo-300"
                  >
                    <Download className="h-3.5 w-3.5" />
                    <span>Download .md</span>
                  </button>
                </div>
              </div>

              {/* Rendered Markdown */}
              <div className="p-5 sm:p-6">
                <MarkdownMessage content={activeDocument.content} />

                {/* Source citations */}
                {activeDocument.citations?.length > 0 && (
                  <div className="mt-6 border-t border-atlas-border-subtle pt-4">
                    <p className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                      Source Files Used ({activeDocument.citations.length})
                    </p>
                    <div className="flex flex-wrap gap-2">
                      {activeDocument.citations.map((cit, idx) => (
                        <button
                          key={`${cit.fileId || cit.filePath}-${idx}`}
                          type="button"
                          onClick={() => onOpenCitationInExplorer?.(cit)}
                          className="inline-flex items-center gap-1.5 rounded-md border border-slate-800 bg-atlas-bg px-2.5 py-1 font-mono text-[11px] text-slate-300 transition hover:border-indigo-500/40 hover:text-indigo-300"
                        >
                          <FileCode2 className="h-3 w-3 text-indigo-400" />
                          <span>{cit.filePath}</span>
                          {cit.startLine > 0 && (
                            <span className="text-slate-500">
                              L{cit.startLine}
                              {cit.endLine > cit.startLine ? `-L${cit.endLine}` : ''}
                            </span>
                          )}
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            </div>
          ) : (
            <div className="rounded-xl border border-dashed border-slate-800 bg-atlas-surface/60 p-10 text-center">
              <BookOpen className="mx-auto mb-3 h-7 w-7 text-slate-500" />
              <h3 className="text-sm font-semibold text-white">
                No {activeCategoryMeta.label} generated yet
              </h3>
              <p className="mx-auto mt-1.5 max-w-md text-xs leading-relaxed text-slate-400">
                {configurations.length > 0
                  ? 'Click Generate above to synthesize repository-accurate Markdown documentation persisted in MySQL for this codebase.'
                  : 'Configure an AI provider in AI Settings first, then return here to generate documentation.'}
              </p>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
