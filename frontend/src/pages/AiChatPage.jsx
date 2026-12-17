import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  Bot,
  Check,
  Copy,
  ExternalLink,
  Eye,
  EyeOff,
  FileCode2,
  FolderGit2,
  KeyRound,
  Loader2,
  Menu,
  MessageSquarePlus,
  Search,
  Send,
  Settings,
  ShieldCheck,
  Square,
  User,
} from 'lucide-react';
import Badge from '../components/common/Badge';
import Button from '../components/common/Button';
import ConversationSidebar from '../components/chat/ConversationSidebar';
import MarkdownMessage from '../components/chat/MarkdownMessage';
import { useAiSession } from '../context/AiSessionContext';
import { listAiConfigurations } from '../services/aiService';
import {
  createConversation,
  deleteConversation,
  listAiRepositories,
  listConversationMessages,
  listConversations,
  renameConversation,
  streamConversationMessage,
  updateConversationRepositoryContext,
} from '../services/aiChatService';
import { extractApiError } from '../services/authService';
import { formatDateTime } from '../utils/formatters';

const PROVIDER_LABELS = {
  GEMINI: 'Google Gemini',
  OPENAI: 'OpenAI',
  GROQ: 'Groq',
  CUSTOM_OPENAI_COMPATIBLE: 'Custom OpenAI-Compatible',
};

function CopyMessageButton({ text }) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard unavailable
    }
  };

  return (
    <button
      type="button"
      onClick={handleCopy}
      className="inline-flex items-center gap-1 rounded px-2 py-0.5 text-[11px] text-slate-400 transition hover:bg-slate-800 hover:text-slate-100"
      title="Copy response"
    >
      {copied ? (
        <>
          <Check className="h-3 w-3 text-emerald-400" />
          <span className="text-emerald-400">Copied</span>
        </>
      ) : (
        <>
          <Copy className="h-3 w-3" />
          <span>Copy</span>
        </>
      )}
    </button>
  );
}

function buildCitationHref(citation) {
  const params = new URLSearchParams({ tab: 'files' });
  if (citation.fileId) {
    params.set('fileId', citation.fileId);
  }
  if (citation.filePath) {
    params.set('filePath', citation.filePath);
  }
  if (citation.startLine && citation.startLine > 0) {
    params.set('line', String(citation.startLine));
  }
  if (citation.endLine && citation.endLine >= (citation.startLine || 1)) {
    params.set('endLine', String(citation.endLine));
  }
  return `/repositories/${citation.repositoryId}?${params.toString()}`;
}

function SourceCitationsList({ citations, repositoryId }) {
  if (!repositoryId) {
    return null;
  }

  if (!citations || citations.length === 0) {
    return (
      <div className="mt-3 rounded-lg border border-slate-800/80 bg-slate-900/40 px-3 py-2 text-[11px] text-slate-400">
        No matching repository source code files were retrieved for this query; answered without code
        citations.
      </div>
    );
  }

  return (
    <div className="mt-3 border-t border-slate-800/80 pt-2.5">
      <p className="mb-2 text-[11px] font-medium uppercase tracking-wider text-slate-400">
        Source References ({citations.length})
      </p>
      <div className="grid gap-1.5 sm:grid-cols-2">
        {citations.map((citation, idx) => (
          <Link
            key={`${citation.fileId || citation.filePath}-${idx}`}
            to={buildCitationHref(citation)}
            className="group flex items-start justify-between gap-2 rounded-lg border border-slate-800 bg-[#0B0F17] px-2.5 py-2 text-left transition hover:border-indigo-500/40 hover:bg-indigo-500/5"
          >
            <div className="min-w-0 flex-1">
              <div className="flex items-center gap-1.5 text-xs font-medium text-slate-200 group-hover:text-indigo-300">
                <FileCode2 className="h-3.5 w-3.5 shrink-0 text-indigo-400" />
                <span className="truncate font-mono">{citation.fileName || citation.filePath}</span>
              </div>
              <p className="mt-0.5 truncate font-mono text-[10px] text-slate-500">
                {citation.filePath}
              </p>
              <div className="mt-1 flex flex-wrap items-center gap-1.5 text-[10px] text-slate-400">
                {citation.symbolName && (
                  <span className="rounded bg-slate-800/90 px-1.5 py-0.5 font-mono text-indigo-300">
                    {citation.symbolName}
                  </span>
                )}
                {citation.startLine > 0 && (
                  <span className="rounded bg-slate-800/70 px-1.5 py-0.5 font-mono text-slate-300">
                    L{citation.startLine}
                    {citation.endLine && citation.endLine > citation.startLine
                      ? `-L${citation.endLine}`
                      : ''}
                  </span>
                )}
                {citation.matchReason && (
                  <span className="truncate text-slate-500">{citation.matchReason}</span>
                )}
              </div>
            </div>
            <ExternalLink className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-500 group-hover:text-indigo-300" />
          </Link>
        ))}
      </div>
    </div>
  );
}

/**
 * AI Conversation & Repository-Aware RAG Chat workspace.
 */
export default function AiChatPage() {
  const { getSessionKey, setSessionKey, clearSessionKey } = useAiSession();

  const [configurations, setConfigurations] = useState([]);
  const [repositories, setRepositories] = useState([]);
  const [conversations, setConversations] = useState([]);
  const [activeConversationId, setActiveConversationId] = useState(null);
  const [selectedConfigId, setSelectedConfigId] = useState('');
  const [selectedRepositoryId, setSelectedRepositoryId] = useState('');
  const [messages, setMessages] = useState([]);

  const [initialLoading, setInitialLoading] = useState(true);
  const [messagesLoading, setMessagesLoading] = useState(false);
  const [creatingConversation, setCreatingConversation] = useState(false);
  const [updatingRepoContext, setUpdatingRepoContext] = useState(false);
  const [isRetrieving, setIsRetrieving] = useState(false);
  const [isStreaming, setIsStreaming] = useState(false);
  const [streamingContent, setStreamingContent] = useState('');
  const [streamingCitations, setStreamingCitations] = useState([]);
  const [streamingRepoId, setStreamingRepoId] = useState(null);

  const [promptInput, setPromptInput] = useState('');
  const [sessionKeyDraft, setSessionKeyDraft] = useState('');
  const [showSessionKey, setShowSessionKey] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const [mobileSidebarOpen, setMobileSidebarOpen] = useState(false);

  const abortControllerRef = useRef(null);
  const messagesAbortRef = useRef(null);
  const streamBufferRef = useRef('');
  const streamRafRef = useRef(null);
  const messagesEndRef = useRef(null);

  const selectedConfig = useMemo(
    () => configurations.find((cfg) => cfg.id === selectedConfigId) || configurations[0] || null,
    [configurations, selectedConfigId]
  );

  const selectedRepository = useMemo(
    () => repositories.find((repo) => repo.id === selectedRepositoryId) || null,
    [repositories, selectedRepositoryId]
  );

  const activeConversation = useMemo(
    () => conversations.find((conv) => conv.id === activeConversationId) || null,
    [conversations, activeConversationId]
  );

  const activeSessionKey = selectedConfig ? getSessionKey(selectedConfig.providerId) : '';
  const needsSessionKey =
    selectedConfig?.credentialMode === 'SESSION_ONLY' && !activeSessionKey;

  const scrollToBottom = useCallback((behavior = 'smooth') => {
    messagesEndRef.current?.scrollIntoView({ behavior, block: 'end' });
  }, []);

  useEffect(() => {
    scrollToBottom(isStreaming ? 'auto' : 'smooth');
  }, [messages.length, streamingContent, isStreaming, isRetrieving, scrollToBottom]);

  useEffect(() => {
    return () => {
      abortControllerRef.current?.abort();
      messagesAbortRef.current?.abort();
      if (streamRafRef.current != null) {
        cancelAnimationFrame(streamRafRef.current);
      }
    };
  }, []);

  const loadWorkspace = useCallback(async () => {
    const controller = new AbortController();
    setInitialLoading(true);
    setErrorMessage('');
    try {
      const [configsData, convsData, reposData] = await Promise.all([
        listAiConfigurations({ signal: controller.signal }),
        listConversations({ signal: controller.signal }),
        listAiRepositories({ signal: controller.signal }),
      ]);
      setConfigurations(configsData);
      setConversations(convsData);
      setRepositories(reposData);

      if (configsData.length > 0) {
        setSelectedConfigId((prev) =>
          configsData.some((c) => c.id === prev) ? prev : configsData[0].id
        );
      }
      if (convsData.length > 0) {
        setActiveConversationId((prev) =>
          convsData.some((c) => c.id === prev) ? prev : convsData[0].id
        );
      }
    } catch (err) {
      if (err?.name !== 'AbortError' && err?.code !== 'ERR_CANCELED') {
        setErrorMessage(extractApiError(err, 'Unable to load AI chat workspace.').message);
      }
    } finally {
      setInitialLoading(false);
    }
  }, []);

  useEffect(() => {
    loadWorkspace();
  }, [loadWorkspace]);

  const loadMessagesForConversation = useCallback(async (convId) => {
    messagesAbortRef.current?.abort();
    if (!convId) {
      setMessages([]);
      return;
    }
    const controller = new AbortController();
    messagesAbortRef.current = controller;
    setMessagesLoading(true);
    try {
      const page = await listConversationMessages(convId, 0, 100, { signal: controller.signal });
      if (!controller.signal.aborted) {
        setMessages(page?.content || []);
      }
    } catch (err) {
      if (!controller.signal.aborted && err?.name !== 'AbortError' && err?.code !== 'ERR_CANCELED') {
        setErrorMessage(extractApiError(err, 'Unable to load conversation messages.').message);
      }
    } finally {
      if (!controller.signal.aborted) {
        setMessagesLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!activeConversationId) {
      setMessages([]);
      return;
    }
    loadMessagesForConversation(activeConversationId);
  }, [activeConversationId, loadMessagesForConversation]);

  // Sync provider & repository selectors when switching conversations
  useEffect(() => {
    if (!activeConversation) {
      return;
    }
    if (configurations.length > 0) {
      const matchedConfig =
        configurations.find((c) => c.id === activeConversation.configurationId) ||
        configurations.find((c) => c.providerId === activeConversation.providerId);
      if (matchedConfig) {
        setSelectedConfigId(matchedConfig.id);
      }
    }
    setSelectedRepositoryId(activeConversation.repositoryId || '');
  }, [activeConversation, configurations]);

  const handleCreateConversation = async () => {
    if (!selectedConfig || creatingConversation || isStreaming) {
      return;
    }
    setCreatingConversation(true);
    setErrorMessage('');
    try {
      const created = await createConversation({
        configurationId: selectedConfig.id,
        providerId: selectedConfig.providerId,
        repositoryId: selectedRepositoryId || null,
      });
      setConversations((prev) => [created, ...prev]);
      setActiveConversationId(created.id);
      setMessages([]);
      setMobileSidebarOpen(false);
    } catch (err) {
      setErrorMessage(extractApiError(err, 'Failed to create conversation.').message);
    } finally {
      setCreatingConversation(false);
    }
  };

  const handleRepositoryChange = async (nextRepoId) => {
    setSelectedRepositoryId(nextRepoId);
    if (!activeConversationId) {
      return;
    }
    setUpdatingRepoContext(true);
    setErrorMessage('');
    try {
      const updated = await updateConversationRepositoryContext(
        activeConversationId,
        nextRepoId || null
      );
      setConversations((prev) => prev.map((c) => (c.id === updated.id ? updated : c)));
    } catch (err) {
      setErrorMessage(
        extractApiError(err, 'Unable to update repository context for conversation.').message
      );
    } finally {
      setUpdatingRepoContext(false);
    }
  };

  const handleRenameConversation = async (convId, newTitle) => {
    try {
      const updated = await renameConversation(convId, newTitle);
      setConversations((prev) => prev.map((c) => (c.id === convId ? updated : c)));
    } catch (err) {
      setErrorMessage(extractApiError(err, 'Failed to rename conversation.').message);
    }
  };

  const handleDeleteConversation = async (convId) => {
    try {
      await deleteConversation(convId);
      setConversations((prev) => {
        const remaining = prev.filter((c) => c.id !== convId);
        if (activeConversationId === convId) {
          setActiveConversationId(remaining[0]?.id || null);
        }
        return remaining;
      });
      if (activeConversationId === convId) {
        setMessages([]);
      }
    } catch (err) {
      setErrorMessage(extractApiError(err, 'Failed to delete conversation.').message);
    }
  };

  const handleApplySessionKey = (event) => {
    event.preventDefault();
    if (!selectedConfig || !sessionKeyDraft.trim()) {
      return;
    }
    setSessionKey(selectedConfig.providerId, sessionKeyDraft.trim());
    setSessionKeyDraft('');
    setShowSessionKey(false);
    setErrorMessage('');
  };

  const handleStopStreaming = () => {
    abortControllerRef.current?.abort();
    setIsStreaming(false);
    setIsRetrieving(false);
  };

  const handleSendPrompt = async (event) => {
    event?.preventDefault();
    const trimmedPrompt = promptInput.trim();
    if (!trimmedPrompt || isStreaming || !selectedConfig) {
      return;
    }

    if (selectedConfig.credentialMode === 'SESSION_ONLY' && !activeSessionKey) {
      setErrorMessage(
        `Enter your session-only API key for ${PROVIDER_LABELS[selectedConfig.providerId] || selectedConfig.providerId} before sending a message.`
      );
      return;
    }

    setErrorMessage('');
    let targetConversationId = activeConversationId;
    const targetRepoId = selectedRepositoryId || null;

    if (!targetConversationId) {
      try {
        setCreatingConversation(true);
        const created = await createConversation({
          configurationId: selectedConfig.id,
          providerId: selectedConfig.providerId,
          repositoryId: targetRepoId,
        });
        targetConversationId = created.id;
        setConversations((prev) => [created, ...prev]);
        setActiveConversationId(created.id);
      } catch (err) {
        setErrorMessage(extractApiError(err, 'Unable to start conversation.').message);
        return;
      } finally {
        setCreatingConversation(false);
      }
    }

    const optimisticUserId = `temp-user-${Date.now()}`;
    const optimisticUserMessage = {
      id: optimisticUserId,
      conversationId: targetConversationId,
      role: 'USER',
      content: trimmedPrompt,
      providerId: selectedConfig.providerId,
      modelId: selectedConfig.selectedModelId,
      repositoryId: targetRepoId,
      citations: [],
      status: 'COMPLETED',
      createdAt: new Date().toISOString(),
    };

    setPromptInput('');
    setMessages((prev) => [...prev, optimisticUserMessage]);
    setStreamingContent('');
    setStreamingCitations([]);
    setStreamingRepoId(targetRepoId);
    setIsRetrieving(Boolean(targetRepoId));
    setIsStreaming(true);

    const controller = new AbortController();
    abortControllerRef.current = controller;
    streamBufferRef.current = '';
    let handledStreamError = false;

    const flushPendingDeltas = () => {
      if (streamRafRef.current != null) {
        cancelAnimationFrame(streamRafRef.current);
        streamRafRef.current = null;
      }
      if (streamBufferRef.current) {
        const chunk = streamBufferRef.current;
        streamBufferRef.current = '';
        setStreamingContent((prev) => prev + chunk);
      }
    };

    try {
      await streamConversationMessage(
        targetConversationId,
        {
          content: trimmedPrompt,
          configurationId: selectedConfig.id,
          providerId: selectedConfig.providerId,
          repositoryId: targetRepoId,
          sessionApiKey:
            selectedConfig.credentialMode === 'SESSION_ONLY' ? activeSessionKey : undefined,
        },
        {
          signal: controller.signal,
          onRetrieving: () => {
            setIsRetrieving(true);
          },
          onStart: (data) => {
            setIsRetrieving(false);
            if (Array.isArray(data?.citations)) {
              setStreamingCitations(data.citations);
            }
            if (data?.conversation) {
              setConversations((prev) => {
                const rest = prev.filter((c) => c.id !== data.conversation.id);
                return [data.conversation, ...rest];
              });
            }
            if (data?.userMessage) {
              setMessages((prev) =>
                prev.map((m) => (m.id === optimisticUserId ? data.userMessage : m))
              );
            }
          },
          onDelta: (deltaText) => {
            setIsRetrieving(false);
            if (!deltaText) return;
            streamBufferRef.current += deltaText;
            if (streamRafRef.current == null) {
              streamRafRef.current = requestAnimationFrame(() => {
                streamRafRef.current = null;
                const chunk = streamBufferRef.current;
                if (chunk) {
                  streamBufferRef.current = '';
                  setStreamingContent((prev) => prev + chunk);
                }
              });
            }
          },
          onDone: (data) => {
            flushPendingDeltas();
            setIsRetrieving(false);
            setStreamingContent('');
            setStreamingCitations([]);
            setStreamingRepoId(null);
            setIsStreaming(false);
            if (data?.conversation) {
              setConversations((prev) => {
                const rest = prev.filter((c) => c.id !== data.conversation.id);
                return [data.conversation, ...rest];
              });
            }
            if (data?.assistantMessage) {
              setMessages((prev) => [...prev, data.assistantMessage]);
            }
          },
          onError: (streamErr) => {
            handledStreamError = true;
            flushPendingDeltas();
            setIsRetrieving(false);
            setStreamingContent('');
            setStreamingCitations([]);
            setStreamingRepoId(null);
            setIsStreaming(false);
            setErrorMessage(streamErr?.message || 'AI provider failed while streaming.');
            loadMessagesForConversation(targetConversationId);
          },
        }
      );
    } catch (err) {
      flushPendingDeltas();
      if (err?.name !== 'AbortError') {
        setErrorMessage(err?.message || 'Unable to generate AI response.');
      }
      setIsRetrieving(false);
      setStreamingContent('');
      setStreamingCitations([]);
      setStreamingRepoId(null);
      if (!handledStreamError) {
        loadMessagesForConversation(targetConversationId);
      }
    } finally {
      flushPendingDeltas();
      setIsRetrieving(false);
      setIsStreaming(false);
      abortControllerRef.current = null;
    }
  };

  const handleComposerKeyDown = (event) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      handleSendPrompt();
    }
  };

  if (initialLoading) {
    return (
      <div className="flex h-[calc(100vh-4rem)] items-center justify-center bg-[#0B0F17] text-slate-400">
        <Loader2 className="mr-2.5 h-5 w-5 animate-spin text-indigo-400" />
        <span className="text-sm">Loading AI Chat workspace...</span>
      </div>
    );
  }

  if (configurations.length === 0) {
    return (
      <div className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-2xl items-center justify-center px-4 py-12">
        <div className="w-full rounded-xl border border-slate-800/80 bg-[#111622] p-8 text-center">
          <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-xl border border-indigo-500/30 bg-indigo-500/10 text-indigo-400">
            <KeyRound className="h-6 w-6" />
          </div>
          <h1 className="text-xl font-semibold text-white">Configure an AI Provider to Start Chatting</h1>
          <p className="mt-2 text-sm leading-relaxed text-slate-400">
            CODEATLAS AI uses Bring Your Own Key (BYOK). Add a Google Gemini, OpenAI, Groq, or
            Custom OpenAI-compatible provider key in AI Settings to start repository-aware chats.
          </p>
          <div className="mt-6 flex flex-wrap items-center justify-center gap-3">
            <Button to="/settings/ai" variant="primary" size="md">
              <Settings className="h-4 w-4" />
              Configure AI Settings
            </Button>
            <Button to="/dashboard" variant="secondary" size="md">
              Back to Dashboard
            </Button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="relative flex h-[calc(100vh-4rem)] overflow-hidden bg-[#04070D]">
      {/* Desktop sidebar */}
      <aside className="hidden w-72 shrink-0 border-r border-slate-800/80 lg:block">
        <ConversationSidebar
          conversations={conversations}
          activeConversationId={activeConversationId}
          loading={initialLoading}
          creating={creatingConversation}
          hasConfiguredProviders={configurations.length > 0}
          onSelectConversation={(id) => {
            setErrorMessage('');
            setActiveConversationId(id);
          }}
          onCreateConversation={handleCreateConversation}
          onRenameConversation={handleRenameConversation}
          onDeleteConversation={handleDeleteConversation}
        />
      </aside>

      {/* Mobile slide-over sidebar */}
      {mobileSidebarOpen && (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div
            className="fixed inset-0 bg-black/60 backdrop-blur-sm"
            onClick={() => setMobileSidebarOpen(false)}
          />
          <aside className="relative z-10 w-72 max-w-[85vw] border-r border-slate-800 bg-[#0D121C]">
            <ConversationSidebar
              conversations={conversations}
              activeConversationId={activeConversationId}
              loading={initialLoading}
              creating={creatingConversation}
              hasConfiguredProviders={configurations.length > 0}
              onSelectConversation={(id) => {
                setErrorMessage('');
                setActiveConversationId(id);
              }}
              onCreateConversation={handleCreateConversation}
              onRenameConversation={handleRenameConversation}
              onDeleteConversation={handleDeleteConversation}
              onCloseMobile={() => setMobileSidebarOpen(false)}
            />
          </aside>
        </div>
      )}

      {/* Main chat pane */}
      <div className="flex min-w-0 flex-1 flex-col">
        {/* Chat header */}
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-800/80 bg-[#080E1C]/85 px-4 py-3 backdrop-blur-xl sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileSidebarOpen(true)}
              aria-label="Open conversations"
              className="inline-flex h-9 w-9 items-center justify-center rounded-md border border-slate-800 bg-slate-900/60 text-slate-300 hover:bg-slate-800 hover:text-white lg:hidden"
            >
              <Menu className="h-4 w-4" />
            </button>
            <div className="min-w-0">
              <h1 className="truncate text-sm font-semibold text-white">
                {activeConversation ? activeConversation.title : 'AI Assistant Chat'}
              </h1>
              <p className="text-[11px] text-slate-400">
                {selectedRepository
                  ? `Repository-grounded RAG active: ${selectedRepository.fullName}`
                  : 'General BYOK chat · Select a repository to ask codebase questions'}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {/* Repository context selector */}
            <div className="flex items-center gap-1.5">
              <FolderGit2 className="hidden h-3.5 w-3.5 text-indigo-400 sm:block" />
              <label htmlFor="chat-repository-select" className="sr-only">
                Repository context
              </label>
              <select
                id="chat-repository-select"
                value={selectedRepositoryId}
                onChange={(e) => handleRepositoryChange(e.target.value)}
                disabled={isStreaming || updatingRepoContext}
                className="max-w-[210px] rounded-md border border-slate-700/80 bg-[#111622] px-2.5 py-1.5 text-xs text-slate-200 focus:border-indigo-500 focus:outline-none disabled:opacity-60"
              >
                <option value="">General Chat (No Repository)</option>
                {repositories.map((repo) => (
                  <option key={repo.id} value={repo.id}>
                    {repo.fullName} ({repo.fileCount} files)
                  </option>
                ))}
              </select>
            </div>

            <label htmlFor="chat-provider-select" className="sr-only">
              Active AI provider
            </label>
            <select
              id="chat-provider-select"
              value={selectedConfig?.id || ''}
              onChange={(e) => setSelectedConfigId(e.target.value)}
              disabled={isStreaming}
              className="max-w-full rounded-md border border-slate-700/80 bg-[#111622] px-2.5 py-1.5 text-xs text-slate-200 focus:border-indigo-500 focus:outline-none disabled:opacity-60 sm:max-w-[230px]"
            >
              {configurations.map((cfg) => (
                <option key={cfg.id} value={cfg.id}>
                  {(PROVIDER_LABELS[cfg.providerId] || cfg.providerId)} ({cfg.selectedModelId})
                </option>
              ))}
            </select>

            {selectedConfig && (
              <Badge variant={selectedConfig.credentialMode === 'SAVED' ? 'success' : 'accent'}>
                {selectedConfig.credentialMode === 'SAVED' ? 'Saved Key' : 'Session Key'}
              </Badge>
            )}

            <Button to="/settings/ai" variant="ghost" size="sm">
              <Settings className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">AI Settings</span>
            </Button>
          </div>
        </header>

        {/* Active repository indicator strip */}
        {selectedRepository && (
          <div className="border-b border-indigo-500/20 bg-indigo-500/5 px-4 py-2 sm:px-6">
            <div className="mx-auto flex max-w-4xl flex-wrap items-center justify-between gap-2 text-xs">
              <div className="flex flex-wrap items-center gap-2 text-slate-300">
                <FolderGit2 className="h-3.5 w-3.5 text-indigo-400" />
                <span className="font-mono font-medium text-white">
                  {selectedRepository.fullName}
                </span>
                <Badge variant="default">{selectedRepository.fileCount} files indexed</Badge>
                {selectedRepository.primaryLanguage && (
                  <Badge variant="accent">{selectedRepository.primaryLanguage}</Badge>
                )}
                {selectedRepository.analysisStatus ? (
                  <Badge
                    variant={
                      selectedRepository.analysisStatus === 'COMPLETED' ||
                      selectedRepository.analysisStatus === 'COMPLETED_WITH_ERRORS'
                        ? 'success'
                        : 'warning'
                    }
                  >
                    Analysis: {selectedRepository.analysisStatus}
                  </Badge>
                ) : (
                  <span className="text-[11px] text-amber-300">
                    Tip: Run Java Analysis in repository details for symbol & dependency retrieval.
                  </span>
                )}
              </div>
              <Link
                to={`/repositories/${selectedRepository.id}`}
                className="inline-flex items-center gap-1 text-[11px] font-medium text-indigo-400 hover:text-indigo-300"
              >
                Open Repository
                <ExternalLink className="h-3 w-3" />
              </Link>
            </div>
          </div>
        )}

        {/* Error banner */}
        {errorMessage && (
          <div className="border-b border-rose-500/30 bg-rose-500/10 px-4 py-2.5 sm:px-6">
            <div className="mx-auto flex max-w-4xl items-start justify-between gap-3 text-xs text-rose-200">
              <div className="flex items-start gap-2">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
                <span>{errorMessage}</span>
              </div>
              <button
                type="button"
                onClick={() => setErrorMessage('')}
                className="shrink-0 text-rose-300 hover:text-white"
              >
                Dismiss
              </button>
            </div>
          </div>
        )}

        {/* Messages viewport */}
        <div className="flex-1 overflow-y-auto px-4 py-6 sm:px-6">
          <div className="mx-auto max-w-4xl space-y-5">
            {messagesLoading ? (
              <div className="flex items-center justify-center py-16 text-sm text-slate-400">
                <Loader2 className="mr-2 h-4 w-4 animate-spin text-indigo-400" />
                Loading message history...
              </div>
            ) : messages.length === 0 && !isStreaming ? (
              <div className="rounded-xl border border-slate-800/80 bg-[#111622]/70 p-8 text-center">
                <div className="mx-auto mb-3 flex h-11 w-11 items-center justify-center rounded-xl border border-indigo-500/30 bg-indigo-500/10 text-indigo-400">
                  <MessageSquarePlus className="h-5 w-5" />
                </div>
                <h2 className="text-base font-semibold text-white">
                  {selectedRepository
                    ? `Ask about ${selectedRepository.fullName}`
                    : `Start a conversation with ${PROVIDER_LABELS[selectedConfig?.providerId] || 'AI'}`}
                </h2>
                <p className="mx-auto mt-1.5 max-w-lg text-xs leading-relaxed text-slate-400">
                  {selectedRepository
                    ? `CODEATLAS AI will retrieve matching source files, AST symbols, and class relationships from ${selectedRepository.fullName} and cite verified code references.`
                    : `Ask architecture questions, request Java or Spring Boot code examples, or select a connected repository above for grounded RAG Q&A using ${selectedConfig?.selectedModelId}.`}
                </p>
              </div>
            ) : (
              <>
                {messages.map((msg) => {
                  const isUser = msg.role === 'USER';
                  return (
                    <div
                      key={msg.id}
                      className={`flex gap-3 ${isUser ? 'justify-end' : 'justify-start'}`}
                    >
                      {!isUser && (
                        <div className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border border-indigo-500/30 bg-indigo-500/10 text-indigo-400">
                          <Bot className="h-4 w-4" />
                        </div>
                      )}

                      <div
                        className={`max-w-[88%] rounded-2xl border px-4 py-3 sm:max-w-[82%] ${
                          isUser
                            ? 'border-cyan-500/35 bg-gradient-to-br from-cyan-500/14 via-blue-600/14 to-violet-600/12 text-slate-100'
                            : 'atlas-glass text-slate-200'
                        }`}
                      >
                        <div className="mb-1.5 flex items-center justify-between gap-4 text-[11px] text-slate-400">
                          <span className="font-medium text-slate-300">
                            {isUser
                              ? 'You'
                              : `${PROVIDER_LABELS[msg.providerId] || msg.providerId || 'Assistant'}${
                                  msg.modelId ? ` · ${msg.modelId}` : ''
                                }`}
                          </span>
                          <div className="flex items-center gap-2">
                            {msg.createdAt && (
                              <span className="hidden text-[10px] text-slate-500 sm:inline">
                                {formatDateTime(msg.createdAt)}
                              </span>
                            )}
                            {!isUser && <CopyMessageButton text={msg.content} />}
                          </div>
                        </div>

                        {isUser ? (
                          <p className="whitespace-pre-wrap break-words text-sm leading-relaxed text-slate-100">
                            {msg.content}
                          </p>
                        ) : (
                          <>
                            <MarkdownMessage content={msg.content} />
                            <SourceCitationsList
                              citations={msg.citations}
                              repositoryId={msg.repositoryId}
                            />
                          </>
                        )}
                      </div>

                      {isUser && (
                        <div className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border border-slate-700 bg-slate-800/80 text-slate-300">
                          <User className="h-4 w-4" />
                        </div>
                      )}
                    </div>
                  );
                })}

                {isStreaming && (
                  <div className="flex justify-start gap-3">
                    <div className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border border-indigo-500/30 bg-indigo-500/10 text-indigo-400">
                      <Bot className="h-4 w-4" />
                    </div>
                    <div className="max-w-[88%] rounded-xl border border-indigo-500/30 bg-[#111622] px-4 py-3 sm:max-w-[82%]">
                      <div className="mb-1.5 flex items-center gap-2 text-[11px] text-indigo-300">
                        {isRetrieving ? (
                          <>
                            <Search className="h-3 w-3 animate-pulse" />
                            <span>Retrieving repository source context...</span>
                          </>
                        ) : (
                          <>
                            <Loader2 className="h-3 w-3 animate-spin" />
                            <span>
                              Streaming from {PROVIDER_LABELS[selectedConfig?.providerId] || 'provider'}{' '}
                              ({selectedConfig?.selectedModelId})
                            </span>
                          </>
                        )}
                      </div>
                      <MarkdownMessage content={streamingContent} isStreaming={!isRetrieving} />
                      {!isRetrieving && (
                        <SourceCitationsList
                          citations={streamingCitations}
                          repositoryId={streamingRepoId}
                        />
                      )}
                    </div>
                  </div>
                )}
              </>
            )}
            <div ref={messagesEndRef} />
          </div>
        </div>

        {/* Session-only key prompt + message composer */}
        <div className="border-t border-slate-800/80 bg-[#080E1C]/90 px-4 py-3 backdrop-blur-xl sm:px-6">
          <div className="mx-auto max-w-4xl space-y-2.5">
            {selectedConfig?.credentialMode === 'SESSION_ONLY' && (
              <div className="rounded-lg border border-amber-500/30 bg-amber-500/5 px-3 py-2 text-xs">
                {needsSessionKey ? (
                  <form
                    onSubmit={handleApplySessionKey}
                    className="flex flex-col gap-2 sm:flex-row sm:items-center"
                  >
                    <div className="flex flex-1 items-center gap-2 text-amber-200">
                      <KeyRound className="h-4 w-4 shrink-0 text-amber-400" />
                      <span>
                        Session-only mode: enter your{' '}
                        <strong>{PROVIDER_LABELS[selectedConfig.providerId]}</strong> key in memory
                        (never saved in MySQL or browser storage).
                      </span>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <div className="relative">
                        <input
                          type={showSessionKey ? 'text' : 'password'}
                          value={sessionKeyDraft}
                          onChange={(e) => setSessionKeyDraft(e.target.value)}
                          placeholder="Paste session API key..."
                          className="w-48 rounded-md border border-slate-700 bg-[#0B0F17] py-1 pl-2.5 pr-8 text-xs text-white placeholder-slate-500 focus:border-indigo-500 focus:outline-none sm:w-56"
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
                        Session-only key active in React memory for{' '}
                        <span className="font-medium text-white">
                          {PROVIDER_LABELS[selectedConfig.providerId]}
                        </span>
                        . Refreshing or logging out clears it.
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() => clearSessionKey(selectedConfig.providerId)}
                      className="text-amber-300 underline-offset-2 hover:text-amber-200 hover:underline"
                    >
                      Clear key
                    </button>
                  </div>
                )}
              </div>
            )}

            <form onSubmit={handleSendPrompt} className="flex items-end gap-2.5">
              <textarea
                rows={2}
                value={promptInput}
                onChange={(e) => setPromptInput(e.target.value)}
                onKeyDown={handleComposerKeyDown}
                placeholder={
                  needsSessionKey
                    ? 'Enter your session API key above to send messages...'
                    : selectedRepository
                      ? `Ask about ${selectedRepository.fullName}... (Enter to send, Shift+Enter for new line)`
                      : 'Ask a question... (Enter to send, Shift+Enter for new line)'
                }
                maxLength={16000}
                disabled={isStreaming}
                className="max-h-40 min-h-[52px] flex-1 resize-y rounded-lg border border-slate-700/80 bg-[#0B0F17] px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-indigo-500 focus:outline-none disabled:opacity-60"
              />

              {isStreaming ? (
                <Button type="button" variant="secondary" size="md" onClick={handleStopStreaming}>
                  <Square className="h-3.5 w-3.5 fill-current" />
                  Stop
                </Button>
              ) : (
                <Button
                  type="submit"
                  variant="primary"
                  size="md"
                  disabled={!promptInput.trim() || needsSessionKey || creatingConversation}
                >
                  {creatingConversation ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Send className="h-4 w-4" />
                  )}
                  Send
                </Button>
              )}
            </form>
          </div>
        </div>
      </div>
    </div>
  );
}
