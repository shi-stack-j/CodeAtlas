import { useEffect, useMemo, useRef, useState } from 'react';
import { Check, ChevronRight, Copy, FileCode2, FileWarning } from 'lucide-react';
import Badge from './Badge';
import { countLines, formatBytes } from '../../utils/formatters';
import { getTokenClassName, tokenizeSourceLines } from '../../utils/syntaxHighlighter';

function isLikelyBinaryContent(content) {
  if (!content) return false;
  const sample = content.slice(0, 2048);
  return sample.includes('\u0000');
}

export default function CodeViewer({
  filePath,
  language,
  extension,
  fileSize,
  content,
  loading = false,
  error = '',
  highlightLine = null,
  highlightEndLine = null,
  emptyTitle = 'No file selected',
  emptyDescription = 'Select a file from the explorer to inspect its source code.',
}) {
  const [copied, setCopied] = useState(false);
  const highlightedRowRef = useRef(null);

  const tokenizedLines = useMemo(() => {
    if (content == null || content === '' || isLikelyBinaryContent(content)) {
      return [];
    }
    return tokenizeSourceLines(content, language, extension);
  }, [content, language, extension]);

  useEffect(() => {
    if (highlightLine && highlightedRowRef.current) {
      highlightedRowRef.current.scrollIntoView({
        block: 'center',
        behavior: 'smooth',
      });
    }
  }, [filePath, highlightLine, tokenizedLines.length]);

  const handleCopy = async () => {
    if (!content) return;
    try {
      await navigator.clipboard.writeText(content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  };

  if (loading) {
    return (
      <div className="flex h-full flex-col items-center justify-center bg-[#04070D] p-8 text-center">
        <div className="h-6 w-6 animate-spin rounded-full border-2 border-slate-700 border-t-cyan-400" />
        <p className="mt-3 text-xs text-slate-400">Loading source file...</p>
      </div>
    );
  }

  if (error) {
    return (
      <div className="flex h-full flex-col items-center justify-center bg-[#04070D] p-8 text-center">
        <FileWarning className="h-8 w-8 text-rose-400/80" />
        <p className="mt-3 text-sm font-medium text-rose-200">Unable to load file</p>
        <p className="mt-1 max-w-md text-xs text-slate-400">{error}</p>
      </div>
    );
  }

  if (!filePath || content == null) {
    return (
      <div className="flex h-full flex-col items-center justify-center bg-[#04070D] p-8 text-center">
        <FileCode2 className="h-9 w-9 text-cyan-500/40" />
        <p className="mt-3 font-display text-sm font-semibold text-slate-200">{emptyTitle}</p>
        <p className="mt-1 max-w-sm text-xs text-slate-500">{emptyDescription}</p>
      </div>
    );
  }

  const pathSegments = filePath.split('/').filter(Boolean);
  const isBinary = isLikelyBinaryContent(content);
  const isEmptyFile = content.length === 0;

  return (
    <div className="flex h-full min-h-0 flex-col bg-atlas-bg">
      {/* Breadcrumb & File Telemetry Header */}
      <div className="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-atlas-border-subtle bg-atlas-surface/95 px-4 py-2.5 backdrop-blur-md">
        <div className="flex min-w-0 flex-wrap items-center gap-1 font-mono text-xs">
          <FileCode2 className="mr-1 h-4 w-4 shrink-0 text-cyan-400" />
          {pathSegments.map((segment, idx) => {
            const isLast = idx === pathSegments.length - 1;
            return (
              <span key={`${segment}-${idx}`} className="inline-flex items-center gap-1">
                {idx > 0 && <ChevronRight className="h-3 w-3 text-slate-600" />}
                <span className={isLast ? 'font-semibold text-cyan-200' : 'text-slate-400'}>
                  {segment}
                </span>
              </span>
            );
          })}
        </div>

        <div className="flex items-center gap-2">
          {language && <Badge variant="neutral">{language}</Badge>}
          {extension && <Badge variant="cyan">.{extension}</Badge>}
          {fileSize != null && (
            <span className="font-mono text-[11px] text-slate-500">{formatBytes(fileSize)}</span>
          )}
          <span className="font-mono text-[11px] text-slate-500">{countLines(content)} lines</span>
          {!isBinary && !isEmptyFile && (
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex items-center gap-1 rounded-md border border-slate-800 bg-[#04070D] px-2.5 py-1 text-[11px] text-slate-300 transition-colors hover:border-cyan-500/40 hover:text-white"
            >
              {copied ? (
                <Check className="h-3 w-3 text-emerald-400" />
              ) : (
                <Copy className="h-3 w-3" />
              )}
              <span>{copied ? 'Copied' : 'Copy'}</span>
            </button>
          )}
        </div>
      </div>

      {isBinary ? (
        <div className="flex flex-1 flex-col items-center justify-center bg-[#04070D] p-8 text-center">
          <FileWarning className="h-8 w-8 text-amber-400/80" />
          <p className="mt-3 text-sm font-medium text-slate-200">
            Binary or unsupported file content
          </p>
          <p className="mt-1 text-xs text-slate-400">
            This file cannot be rendered as readable source text.
          </p>
        </div>
      ) : isEmptyFile ? (
        <div className="flex flex-1 flex-col items-center justify-center bg-[#04070D] p-8 text-center">
          <FileCode2 className="h-7 w-7 text-slate-600" />
          <p className="mt-3 text-sm font-medium text-slate-300">Empty file</p>
          <p className="mt-1 text-xs text-slate-500">This file has 0 bytes.</p>
        </div>
      ) : (
        <div className="min-h-0 flex-1 overflow-auto overscroll-contain bg-atlas-bg p-3 sm:p-4">
          <div className="min-w-max font-mono text-xs leading-6">
            {tokenizedLines.map((tokens, index) => {
              const lineNumber = index + 1;
              const isHighlighted =
                highlightLine != null &&
                (highlightEndLine && highlightEndLine >= highlightLine
                  ? lineNumber >= highlightLine && lineNumber <= highlightEndLine
                  : lineNumber === highlightLine);
              const isPrimaryTarget = highlightLine === lineNumber;

              return (
                <div
                  key={lineNumber}
                  ref={isPrimaryTarget ? highlightedRowRef : undefined}
                  className={`flex gap-4 rounded-r px-2 transition-colors ${
                    isHighlighted
                      ? 'border-l-2 border-cyan-400 bg-cyan-500/12 ring-1 ring-inset ring-cyan-500/25'
                      : 'border-l-2 border-transparent hover:bg-slate-900/60'
                  }`}
                >
                  <span
                    className={`w-9 shrink-0 select-none text-right ${
                      isHighlighted ? 'font-semibold text-cyan-300' : 'text-slate-600'
                    }`}
                  >
                    {lineNumber}
                  </span>
                  <code className="whitespace-pre">
                    {tokens.length === 0
                      ? ' '
                      : tokens.map((tok, tokIdx) => (
                          <span key={tokIdx} className={getTokenClassName(tok.type)}>
                            {tok.text}
                          </span>
                        ))}
                  </code>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
