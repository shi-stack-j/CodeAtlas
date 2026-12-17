import { memo, useState } from 'react';
import { Check, Copy } from 'lucide-react';

function renderInlineMarkdown(text) {
  const parts = [];
  let remaining = text;
  let key = 0;

  const tokenRegex =
    /(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*|\[([^\]]+)\]\((https?:\/\/[^\s)]+)\))/;

  while (remaining.length > 0) {
    const match = tokenRegex.exec(remaining);
    if (!match) {
      parts.push(remaining);
      break;
    }

    if (match.index > 0) {
      parts.push(remaining.slice(0, match.index));
    }

    const token = match[0];
    if (token.startsWith('**') && token.endsWith('**')) {
      parts.push(
        <strong key={key++} className="font-semibold text-slate-100">
          {token.slice(2, -2)}
        </strong>
      );
    } else if (token.startsWith('`') && token.endsWith('`')) {
      parts.push(
        <code
          key={key++}
          className="rounded border border-slate-700/80 bg-slate-900/90 px-1.5 py-0.5 font-mono text-[12px] text-indigo-300"
        >
          {token.slice(1, -1)}
        </code>
      );
    } else if (token.startsWith('*') && token.endsWith('*')) {
      parts.push(
        <em key={key++} className="italic text-slate-200">
          {token.slice(1, -1)}
        </em>
      );
    } else if (match[2] && match[3]) {
      parts.push(
        <a
          key={key++}
          href={match[3]}
          target="_blank"
          rel="noopener noreferrer"
          className="text-indigo-400 underline decoration-indigo-400/50 underline-offset-2 hover:text-indigo-300"
        >
          {match[2]}
        </a>
      );
    }

    remaining = remaining.slice(match.index + token.length);
  }

  return parts;
}

function CodeBlock({ language, code }) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(code);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard write unavailable
    }
  };

  return (
    <div className="my-3 overflow-hidden rounded-lg border border-slate-800 bg-[#090D14]">
      <div className="flex items-center justify-between border-b border-slate-800/80 bg-slate-900/70 px-3 py-1.5 text-[11px] text-slate-400">
        <span className="font-mono uppercase tracking-wider text-slate-400">
          {language || 'code'}
        </span>
        <button
          type="button"
          onClick={handleCopy}
          className="inline-flex items-center gap-1 rounded px-2 py-0.5 text-slate-300 transition hover:bg-slate-800 hover:text-white"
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
      </div>
      <pre className="overflow-x-auto p-3.5 font-mono text-[12.5px] leading-relaxed text-slate-200">
        <code>{code}</code>
      </pre>
    </div>
  );
}

function renderProseBlock(block, keyPrefix) {
  const lines = block.split('\n');
  const elements = [];
  let idx = 0;

  while (idx < lines.length) {
    const line = lines[idx];
    const trimmed = line.trim();

    if (!trimmed) {
      idx++;
      continue;
    }

    if (/^---+$/.test(trimmed)) {
      elements.push(<hr key={`${keyPrefix}-hr-${idx}`} className="my-3 border-slate-800" />);
      idx++;
      continue;
    }

    const headingMatch = /^(#{1,4})\s+(.*)$/.exec(trimmed);
    if (headingMatch) {
      const level = headingMatch[1].length;
      const text = headingMatch[2];
      const cls =
        level === 1
          ? 'mt-3 mb-1.5 text-base font-semibold text-white'
          : level === 2
            ? 'mt-3 mb-1 text-sm font-semibold text-slate-100'
            : 'mt-2.5 mb-1 text-sm font-medium text-slate-200';
      elements.push(
        <div key={`${keyPrefix}-h-${idx}`} className={cls}>
          {renderInlineMarkdown(text)}
        </div>
      );
      idx++;
      continue;
    }

    if (trimmed.startsWith('> ')) {
      const quoteLines = [];
      while (idx < lines.length && lines[idx].trim().startsWith('> ')) {
        quoteLines.push(lines[idx].trim().slice(2));
        idx++;
      }
      elements.push(
        <blockquote
          key={`${keyPrefix}-q-${idx}`}
          className="my-2 border-l-2 border-indigo-500/60 bg-slate-900/40 py-1.5 pl-3 pr-2 text-sm text-slate-300"
        >
          {renderInlineMarkdown(quoteLines.join(' '))}
        </blockquote>
      );
      continue;
    }

    if (/^[-*]\s+/.test(trimmed)) {
      const items = [];
      while (idx < lines.length && /^[-*]\s+/.test(lines[idx].trim())) {
        items.push(lines[idx].trim().replace(/^[-*]\s+/, ''));
        idx++;
      }
      elements.push(
        <ul key={`${keyPrefix}-ul-${idx}`} className="my-2 list-disc space-y-1 pl-5 text-sm text-slate-200">
          {items.map((item, itemIdx) => (
            <li key={itemIdx}>{renderInlineMarkdown(item)}</li>
          ))}
        </ul>
      );
      continue;
    }

    if (/^\d+\.\s+/.test(trimmed)) {
      const items = [];
      while (idx < lines.length && /^\d+\.\s+/.test(lines[idx].trim())) {
        items.push(lines[idx].trim().replace(/^\d+\.\s+/, ''));
        idx++;
      }
      elements.push(
        <ol key={`${keyPrefix}-ol-${idx}`} className="my-2 list-decimal space-y-1 pl-5 text-sm text-slate-200">
          {items.map((item, itemIdx) => (
            <li key={itemIdx}>{renderInlineMarkdown(item)}</li>
          ))}
        </ol>
      );
      continue;
    }

    const paragraphLines = [];
    while (
      idx < lines.length &&
      lines[idx].trim() &&
      !/^(#{1,4}\s+|[-*]\s+|\d+\.\s+|>\s+|---+$)/.test(lines[idx].trim())
    ) {
      paragraphLines.push(lines[idx]);
      idx++;
    }
    elements.push(
      <p key={`${keyPrefix}-p-${idx}`} className="my-1.5 whitespace-pre-wrap text-sm leading-relaxed text-slate-200">
        {renderInlineMarkdown(paragraphLines.join('\n'))}
      </p>
    );
  }

  return elements;
}

/**
 * Renders assistant and user chat markdown with fenced code blocks and inline formatting.
 */
const MarkdownMessage = memo(function MarkdownMessage({ content, isStreaming = false }) {
  if (!content) {
    return isStreaming ? (
      <span className="inline-block h-4 w-2 animate-pulse rounded-sm bg-indigo-400" />
    ) : null;
  }

  const segments = [];
  const fenceRegex = /```([a-zA-Z0-9_+-]*)\r?\n([\s\S]*?)```/g;
  let lastIndex = 0;
  let match;

  while ((match = fenceRegex.exec(content)) !== null) {
    if (match.index > lastIndex) {
      segments.push({
        type: 'prose',
        value: content.slice(lastIndex, match.index),
      });
    }
    segments.push({
      type: 'code',
      language: match[1],
      value: match[2].replace(/\n$/, ''),
    });
    lastIndex = match.index + match[0].length;
  }

  if (lastIndex < content.length) {
    const tail = content.slice(lastIndex);
    // Handle an unclosed fenced code block cleanly while streaming
    const openFenceMatch = /```([a-zA-Z0-9_+-]*)\r?\n([\s\S]*)$/.exec(tail);
    if (isStreaming && openFenceMatch) {
      const beforeFence = tail.slice(0, openFenceMatch.index);
      if (beforeFence) {
        segments.push({ type: 'prose', value: beforeFence });
      }
      segments.push({
        type: 'code',
        language: openFenceMatch[1],
        value: openFenceMatch[2],
      });
    } else {
      segments.push({ type: 'prose', value: tail });
    }
  }

  return (
    <div className="space-y-1 break-words">
      {segments.map((segment, index) =>
        segment.type === 'code' ? (
          <CodeBlock key={index} language={segment.language} code={segment.value} />
        ) : (
          <div key={index}>{renderProseBlock(segment.value, index)}</div>
        )
      )}
      {isStreaming && (
        <span className="ml-1 inline-block h-4 w-1.5 animate-pulse rounded-sm bg-indigo-400 align-middle" />
      )}
    </div>
  );
});

export default MarkdownMessage;
