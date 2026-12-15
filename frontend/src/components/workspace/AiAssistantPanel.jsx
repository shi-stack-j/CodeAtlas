import { useState } from 'react';
import { Bot, FileText, Send, Sparkles } from 'lucide-react';
import { useWorkspace } from '../../context/WorkspaceContext';
import Badge from '../common/Badge';

export default function AiAssistantPanel({ onSelectCitation }) {
  const { workspace, selectFile } = useWorkspace();
  const aiPreview = workspace?.aiPreview;

  const [messages, setMessages] = useState(aiPreview?.initialMessages || []);
  const [input, setInput] = useState('');

  const handleAsk = (questionText) => {
    const trimmed = questionText.trim();
    if (!trimmed) return;

    const userMsg = {
      id: `user-${Date.now()}`,
      role: 'user',
      text: trimmed,
    };

    const canned = aiPreview?.cannedResponses?.[trimmed];
    const assistantMsg = canned
      ? {
          id: `assistant-${Date.now() + 1}`,
          role: 'assistant',
          text: canned.text,
          referencedFiles: canned.referencedFiles,
        }
      : {
          id: `assistant-${Date.now() + 1}`,
          role: 'assistant',
          text: 'Sample Preview: Try one of the suggested sample questions above to inspect preloaded source-linked architecture answers, or sign in to use live BYOK RAG Chat.',
          referencedFiles: [],
        };

    setMessages((prev) => [...prev, userMsg, assistantMsg]);
    setInput('');
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    handleAsk(input);
  };

  const handleCitationClick = (filePath) => {
    selectFile(filePath);
    if (onSelectCitation) onSelectCitation();
  };

  return (
    <div className="flex h-full flex-col bg-atlas-surface">
      <div className="flex items-center justify-between border-b border-atlas-border-subtle px-4 py-3">
        <div className="flex items-center gap-2">
          <Bot className="h-4 w-4 text-cyan-500 dark:text-cyan-400" />
          <h2 className="font-mono text-[11px] font-semibold uppercase tracking-widest text-atlas-text">
            AI Insights
          </h2>
        </div>
        <Badge variant="accent">Sample Preview</Badge>
      </div>

      {/* Suggested Prompts */}
      <div className="border-b border-atlas-border-subtle bg-atlas-panel/40 p-3">
        <p className="mb-2 font-mono text-[10px] uppercase tracking-widest text-atlas-dim">
          Suggested Questions
        </p>
        <div className="flex flex-col gap-1.5">
          {aiPreview?.suggestedPrompts?.map((prompt) => (
            <button
              key={prompt}
              type="button"
              onClick={() => handleAsk(prompt)}
              className="rounded-lg border border-atlas-border bg-atlas-surface px-3 py-2 text-left text-xs text-atlas-text transition-all hover:border-cyan-500/45 hover:bg-atlas-panel"
            >
              {prompt}
            </button>
          ))}
        </div>
      </div>

      {/* Conversation Thread */}
      <div className="flex-1 space-y-3 overflow-y-auto p-3.5">
        {messages.map((msg) => (
          <div
            key={msg.id}
            className={`rounded-xl border p-3.5 text-xs leading-relaxed ${
              msg.role === 'user'
                ? 'border-cyan-500/30 bg-cyan-500/10 text-atlas-text'
                : 'atlas-glass text-atlas-muted'
            }`}
          >
            <div className="mb-1.5 flex items-center gap-1.5 font-mono text-[10px] uppercase tracking-wider text-atlas-dim">
              {msg.role === 'assistant' && (
                <Sparkles className="h-3 w-3 text-violet-500 dark:text-violet-400" />
              )}
              <span>{msg.role === 'user' ? 'Developer' : 'CodeAtlas Insights'}</span>
            </div>
            <p className="text-atlas-text">{msg.text}</p>

            {msg.referencedFiles?.length > 0 && (
              <div className="mt-2.5 flex flex-wrap gap-1.5 border-t border-atlas-border-subtle pt-2.5">
                {msg.referencedFiles.map((filePath) => (
                  <button
                    key={filePath}
                    type="button"
                    onClick={() => handleCitationClick(filePath)}
                    className="inline-flex items-center gap-1.5 rounded-md border border-atlas-border bg-atlas-bg px-2 py-1 font-mono text-[10px] text-cyan-700 transition-colors hover:border-cyan-500/50 dark:text-cyan-300"
                  >
                    <FileText className="h-3 w-3" />
                    <span>{filePath.split('/').pop()}</span>
                  </button>
                ))}
              </div>
            )}
          </div>
        ))}
      </div>

      {/* Input */}
      <form onSubmit={handleSubmit} className="border-t border-atlas-border-subtle p-3">
        <div className="flex items-center gap-2">
          <input
            type="text"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="Ask a sample question..."
            aria-label="Ask sample AI assistant"
            className="h-9 flex-1 rounded-lg border border-atlas-border bg-atlas-bg px-3 text-xs text-atlas-text placeholder:text-atlas-dim focus:border-cyan-500/50 focus:outline-none"
          />
          <button
            type="submit"
            aria-label="Send message"
            className="atlas-solid-cta inline-flex h-9 w-9 items-center justify-center rounded-lg bg-gradient-to-r from-cyan-500 to-blue-600 text-white transition hover:brightness-110"
          >
            <Send className="h-3.5 w-3.5" />
          </button>
        </div>
      </form>
    </div>
  );
}
