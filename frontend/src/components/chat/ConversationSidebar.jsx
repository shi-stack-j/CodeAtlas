import { useState } from 'react';
import {
  Check,
  FolderGit2,
  Loader2,
  MessageSquare,
  Pencil,
  Plus,
  Trash2,
  X,
} from 'lucide-react';
import Button from '../common/Button';

const PROVIDER_SHORT_LABELS = {
  GEMINI: 'Gemini',
  OPENAI: 'OpenAI',
  GROQ: 'Groq',
  CUSTOM_OPENAI_COMPATIBLE: 'Custom',
};

/**
 * Conversation history sidebar supporting creation, selection, inline renaming, and deletion.
 */
export default function ConversationSidebar({
  conversations,
  activeConversationId,
  loading,
  creating,
  hasConfiguredProviders,
  onSelectConversation,
  onCreateConversation,
  onRenameConversation,
  onDeleteConversation,
  onCloseMobile,
}) {
  const [editingId, setEditingId] = useState(null);
  const [draftTitle, setDraftTitle] = useState('');
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [busyId, setBusyId] = useState(null);

  const startEditing = (conv, event) => {
    event.stopPropagation();
    setConfirmDeleteId(null);
    setEditingId(conv.id);
    setDraftTitle(conv.title);
  };

  const cancelEditing = (event) => {
    event?.stopPropagation();
    setEditingId(null);
    setDraftTitle('');
  };

  const submitRename = async (convId, event) => {
    event?.stopPropagation();
    const trimmed = draftTitle.trim();
    if (!trimmed) {
      return;
    }
    setBusyId(convId);
    try {
      await onRenameConversation(convId, trimmed);
      setEditingId(null);
      setDraftTitle('');
    } finally {
      setBusyId(null);
    }
  };

  const submitDelete = async (convId, event) => {
    event.stopPropagation();
    setBusyId(convId);
    try {
      await onDeleteConversation(convId);
      setConfirmDeleteId(null);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="flex h-full flex-col bg-[#060A14]">
      <div className="flex items-center justify-between border-b border-slate-800/80 bg-[#080E1C]/85 px-4 py-3.5">
        <div>
          <h2 className="font-mono text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Conversations
          </h2>
        </div>
        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="primary"
            size="sm"
            disabled={!hasConfiguredProviders || creating}
            onClick={onCreateConversation}
          >
            {creating ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Plus className="h-3.5 w-3.5" />
            )}
            New Chat
          </Button>
          {onCloseMobile && (
            <button
              type="button"
              onClick={onCloseMobile}
              aria-label="Close conversation sidebar"
              className="inline-flex h-8 w-8 items-center justify-center rounded-md border border-slate-800 text-slate-400 hover:bg-slate-800/60 hover:text-white lg:hidden"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>
      </div>

      <div className="flex-1 overflow-y-auto p-2.5">
        {loading ? (
          <div className="flex items-center justify-center py-10 text-xs text-slate-400">
            <Loader2 className="mr-2 h-4 w-4 animate-spin text-indigo-400" />
            Loading conversations...
          </div>
        ) : conversations.length === 0 ? (
          <div className="rounded-lg border border-dashed border-slate-800 bg-slate-900/30 p-4 text-center">
            <MessageSquare className="mx-auto mb-2 h-5 w-5 text-slate-500" />
            <p className="text-xs font-medium text-slate-300">No conversations yet</p>
            <p className="mt-1 text-[11px] text-slate-500">
              {hasConfiguredProviders
                ? 'Start a new conversation to ask questions using your BYOK AI provider.'
                : 'Configure an AI provider in AI Settings to start chatting.'}
            </p>
          </div>
        ) : (
          <div className="space-y-1">
            {conversations.map((conv) => {
              const isActive = conv.id === activeConversationId;
              const isEditing = editingId === conv.id;
              const isConfirmingDelete = confirmDeleteId === conv.id;
              const isBusy = busyId === conv.id;

              return (
                <div
                  key={conv.id}
                  onClick={() => {
                    if (!isEditing) {
                      onSelectConversation(conv.id);
                      onCloseMobile?.();
                    }
                  }}
                  role="button"
                  tabIndex={0}
                  onKeyDown={(event) => {
                    if ((event.key === 'Enter' || event.key === ' ') && !isEditing) {
                      event.preventDefault();
                      onSelectConversation(conv.id);
                      onCloseMobile?.();
                    }
                  }}
                  className={`group rounded-xl border px-3 py-2.5 transition-all ${
                    isActive
                      ? 'border-cyan-500/45 bg-gradient-to-r from-cyan-500/12 to-violet-500/10 text-white shadow-[0_0_20px_-8px_rgba(34,211,238,0.4)]'
                      : 'border-transparent text-slate-300 hover:border-slate-800 hover:bg-slate-900/60'
                  }`}
                >
                  {isEditing ? (
                    <div className="flex items-center gap-1.5" onClick={(e) => e.stopPropagation()}>
                      <input
                        type="text"
                        value={draftTitle}
                        onChange={(e) => setDraftTitle(e.target.value)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') {
                            submitRename(conv.id, e);
                          } else if (e.key === 'Escape') {
                            cancelEditing(e);
                          }
                        }}
                        maxLength={200}
                        autoFocus
                        className="w-full rounded border border-slate-700 bg-slate-950 px-2 py-1 text-xs text-white focus:border-indigo-500 focus:outline-none"
                      />
                      <button
                        type="button"
                        disabled={isBusy}
                        onClick={(e) => submitRename(conv.id, e)}
                        className="rounded p-1 text-emerald-400 hover:bg-slate-800"
                        title="Save title"
                      >
                        <Check className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={cancelEditing}
                        className="rounded p-1 text-slate-400 hover:bg-slate-800 hover:text-white"
                        title="Cancel"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  ) : isConfirmingDelete ? (
                    <div className="space-y-2" onClick={(e) => e.stopPropagation()}>
                      <p className="text-[11px] font-medium text-rose-300">
                        Delete &ldquo;{conv.title}&rdquo;?
                      </p>
                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          disabled={isBusy}
                          onClick={(e) => submitDelete(conv.id, e)}
                          className="atlas-solid-cta rounded bg-rose-600 px-2 py-1 text-[11px] font-medium text-white hover:bg-rose-500 disabled:opacity-50"
                        >
                          {isBusy ? 'Deleting...' : 'Confirm'}
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setConfirmDeleteId(null);
                          }}
                          className="rounded border border-slate-700 px-2 py-1 text-[11px] text-slate-300 hover:bg-slate-800"
                        >
                          Cancel
                        </button>
                      </div>
                    </div>
                  ) : (
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-xs font-medium text-slate-100">
                          {conv.title}
                        </p>
                        <div className="mt-1 flex flex-wrap items-center gap-1.5 text-[10px] text-slate-500">
                          <span className="rounded bg-slate-800/90 px-1.5 py-0.5 text-slate-300">
                            {PROVIDER_SHORT_LABELS[conv.providerId] || conv.providerId}
                          </span>
                          <span className="truncate font-mono">{conv.modelId}</span>
                        </div>
                        {conv.repositoryFullName && (
                          <div className="mt-1 inline-flex max-w-full items-center gap-1 rounded bg-indigo-500/10 px-1.5 py-0.5 text-[10px] text-indigo-300">
                            <FolderGit2 className="h-2.5 w-2.5 shrink-0" />
                            <span className="truncate font-mono">{conv.repositoryFullName}</span>
                          </div>
                        )}
                      </div>

                      <div className="flex shrink-0 items-center gap-0.5 opacity-80 transition group-hover:opacity-100">
                        <button
                          type="button"
                          onClick={(e) => startEditing(conv, e)}
                          className="rounded p-1 text-slate-400 hover:bg-slate-800 hover:text-white"
                          title="Rename conversation"
                          aria-label="Rename conversation"
                        >
                          <Pencil className="h-3 w-3" />
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setEditingId(null);
                            setConfirmDeleteId(conv.id);
                          }}
                          className="rounded p-1 text-slate-400 hover:bg-slate-800 hover:text-rose-400"
                          title="Delete conversation"
                          aria-label="Delete conversation"
                        >
                          <Trash2 className="h-3 w-3" />
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
