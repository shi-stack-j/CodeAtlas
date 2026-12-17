import { memo, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ChevronDown,
  ChevronRight,
  ChevronsDownUp,
  ChevronsUpDown,
  FileCode2,
  FileCog,
  FileJson,
  FileText,
  Folder,
  FolderOpen,
  Search,
  Sparkles,
  X,
} from 'lucide-react';
import Badge from '../common/Badge';
import {
  buildFileTree,
  collectAllFolderPaths,
  filterFileTree,
  getAncestorFolderPaths,
} from '../../utils/fileTreeBuilder';
import { formatBytes } from '../../utils/formatters';
import { listCodeSymbols } from '../../services/analysisService';
import { extractApiError } from '../../services/authService';

const SYMBOL_TYPES = [
  { value: '', label: 'All Types' },
  { value: 'CLASS', label: 'Classes' },
  { value: 'INTERFACE', label: 'Interfaces' },
  { value: 'ENUM', label: 'Enums' },
  { value: 'RECORD', label: 'Records' },
  { value: 'ANNOTATION_TYPE', label: 'Annotations' },
  { value: 'CONSTRUCTOR', label: 'Constructors' },
  { value: 'METHOD', label: 'Methods' },
  { value: 'FIELD', label: 'Fields' },
];

function getFileIcon(extension, name) {
  const ext = (extension || '').toLowerCase();
  const lower = (name || '').toLowerCase();
  if (ext === 'json') return FileJson;
  if (ext === 'md' || ext === 'txt') return FileText;
  if (ext === 'yml' || ext === 'yaml' || ext === 'properties' || ext === 'xml' || lower === 'dockerfile') {
    return FileCog;
  }
  return FileCode2;
}

const FileTreeNode = memo(function FileTreeNode({
  node,
  depth = 0,
  expandedFolders,
  onToggleFolder,
  selectedFilePath,
  onSelectFile,
}) {
  if (node.type === 'folder') {
    const isExpanded = expandedFolders.has(node.path);
    return (
      <div>
        <button
          type="button"
          onClick={() => onToggleFolder(node.path)}
          style={{ paddingLeft: `${depth * 12 + 8}px` }}
          className="flex w-full items-center gap-1.5 rounded-md py-1.5 pr-2 text-left font-mono text-xs text-slate-300 transition-colors hover:bg-slate-800/60"
        >
          {isExpanded ? (
            <ChevronDown className="h-3.5 w-3.5 shrink-0 text-slate-500" />
          ) : (
            <ChevronRight className="h-3.5 w-3.5 shrink-0 text-slate-500" />
          )}
          {isExpanded ? (
            <FolderOpen className="h-3.5 w-3.5 shrink-0 text-blue-400" />
          ) : (
            <Folder className="h-3.5 w-3.5 shrink-0 text-blue-400" />
          )}
          <span className="truncate">{node.name}</span>
        </button>

        {isExpanded && node.children?.length > 0 && (
          <div>
            {node.children.map((child) => (
              <FileTreeNode
                key={child.path}
                node={child}
                depth={depth + 1}
                expandedFolders={expandedFolders}
                onToggleFolder={onToggleFolder}
                selectedFilePath={selectedFilePath}
                onSelectFile={onSelectFile}
              />
            ))}
          </div>
        )}
      </div>
    );
  }

  const isSelected = selectedFilePath === node.path;
  const FileIcon = getFileIcon(node.file.fileExtension, node.name);

  return (
    <button
      type="button"
      onClick={() => onSelectFile(node.file)}
      style={{ paddingLeft: `${depth * 12 + 22}px` }}
      title={node.path}
      className={`flex w-full items-center justify-between gap-2 rounded-lg py-1.5 pr-2 text-left font-mono text-xs transition-colors ${
        isSelected
          ? 'bg-cyan-500/15 text-cyan-100 ring-1 ring-inset ring-cyan-500/35'
          : 'text-slate-400 hover:bg-slate-800/50 hover:text-slate-200'
      }`}
    >
      <span className="flex min-w-0 items-center gap-1.5">
        <FileIcon
          className={`h-3.5 w-3.5 shrink-0 ${
            isSelected ? 'text-cyan-300' : 'text-slate-500'
          }`}
        />
        <span className="truncate">{node.name}</span>
      </span>
      <span className="shrink-0 text-[10px] text-slate-500">
        {formatBytes(node.file.fileSize)}
      </span>
    </button>
  );
});

export default function FileTreeSidebar({
  repositoryId,
  files = [],
  loadingFiles,
  filesError,
  selectedFile,
  onSelectFile,
  analysis,
  onSelectSymbol,
}) {
  const [sidebarMode, setSidebarMode] = useState('files');
  const [fileQuery, setFileQuery] = useState('');
  const [expandedFolders, setExpandedFolders] = useState(() => new Set());

  const [symbolQuery, setSymbolQuery] = useState('');
  const [symbolType, setSymbolType] = useState('');
  const [symbolPage, setSymbolPage] = useState(null);
  const [loadingSymbols, setLoadingSymbols] = useState(false);
  const [symbolError, setSymbolError] = useState('');

  const fullTree = useMemo(() => buildFileTree(files), [files]);

  // Expand top-level folders initially when files load
  useEffect(() => {
    if (fullTree.length === 0) return;
    setExpandedFolders((prev) => {
      if (prev.size > 0) return prev;
      const next = new Set();
      for (const node of fullTree) {
        if (node.type === 'folder') next.add(node.path);
      }
      return next;
    });
  }, [fullTree]);

  // Auto-expand ancestor folders when a file is selected programmatically
  useEffect(() => {
    if (!selectedFile?.filePath) return;
    const ancestors = getAncestorFolderPaths(selectedFile.filePath);
    if (ancestors.length === 0) return;
    setExpandedFolders((prev) => {
      const next = new Set(prev);
      ancestors.forEach((p) => next.add(p));
      return next;
    });
  }, [selectedFile?.filePath]);

  const filteredTree = useMemo(
    () => filterFileTree(fullTree, fileQuery),
    [fullTree, fileQuery]
  );

  // When searching files, expand matching tree branches automatically
  const activeExpandedFolders = useMemo(() => {
    if (fileQuery.trim()) {
      return collectAllFolderPaths(filteredTree);
    }
    return expandedFolders;
  }, [fileQuery, filteredTree, expandedFolders]);

  const hasCompletedAnalysis =
    analysis &&
    (analysis.status === 'COMPLETED' || analysis.status === 'COMPLETED_WITH_ERRORS');

  const symbolsAbortRef = useRef(null);

  const fetchSymbols = useCallback(
    async (page = 0) => {
      if (!hasCompletedAnalysis || !analysis?.id) return;
      symbolsAbortRef.current?.abort();
      const controller = new AbortController();
      symbolsAbortRef.current = controller;
      try {
        setLoadingSymbols(true);
        setSymbolError('');
        const res = await listCodeSymbols(repositoryId, analysis.id, {
          symbolType,
          query: symbolQuery.trim(),
          page,
          size: 30,
          signal: controller.signal,
        });
        if (!controller.signal.aborted) {
          setSymbolPage(res);
        }
      } catch (err) {
        if (!controller.signal.aborted && err?.name !== 'AbortError' && err?.code !== 'ERR_CANCELED') {
          setSymbolError(extractApiError(err, 'Unable to search symbols.').message);
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoadingSymbols(false);
        }
      }
    },
    [hasCompletedAnalysis, repositoryId, analysis?.id, symbolType, symbolQuery]
  );

  useEffect(() => {
    if (sidebarMode !== 'symbols' || !hasCompletedAnalysis) return undefined;
    const timer = setTimeout(() => {
      fetchSymbols(0);
    }, 200);
    return () => {
      clearTimeout(timer);
      symbolsAbortRef.current?.abort();
    };
  }, [sidebarMode, hasCompletedAnalysis, fetchSymbols]);

  const toggleFolder = useCallback((path) => {
    setExpandedFolders((prev) => {
      const next = new Set(prev);
      if (next.has(path)) next.delete(path);
      else next.add(path);
      return next;
    });
  }, []);

  return (
    <div className="flex h-full min-h-0 flex-col bg-atlas-surface">
      {/* Mode Switch + Fixed Search/Tree Toolbar */}
      <div className="shrink-0 border-b border-atlas-border-subtle px-3 py-2.5">
        <div className="grid grid-cols-2 gap-1 rounded-md border border-slate-800 bg-atlas-bg p-0.5 text-xs">
          <button
            type="button"
            onClick={() => setSidebarMode('files')}
            className={`rounded px-2 py-1 text-[11px] font-medium transition-colors ${
              sidebarMode === 'files'
                ? 'bg-slate-800 text-slate-100'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            Files ({files.length})
          </button>
          <button
            type="button"
            onClick={() => setSidebarMode('symbols')}
            className={`rounded px-2 py-1 text-[11px] font-medium transition-colors ${
              sidebarMode === 'symbols'
                ? 'bg-slate-800 text-slate-100'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            Symbols
          </button>
        </div>

        {sidebarMode === 'files' ? (
          <div className="mt-2.5 space-y-2">
            <div className="relative">
              <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
              <input
                type="text"
                value={fileQuery}
                onChange={(e) => setFileQuery(e.target.value)}
                placeholder="Search file name or path..."
                aria-label="Search repository files"
                className="h-8 w-full rounded-md border border-slate-800 bg-atlas-bg pl-8 pr-7 font-mono text-xs text-slate-200 placeholder:text-slate-500 focus:border-blue-500/40 focus:outline-none"
              />
              {fileQuery && (
                <button
                  type="button"
                  onClick={() => setFileQuery('')}
                  aria-label="Clear file search"
                  className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-500 hover:text-slate-300"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              )}
            </div>

            <div className="flex items-center justify-between text-[11px] text-slate-500">
              <button
                type="button"
                onClick={() => setExpandedFolders(collectAllFolderPaths(fullTree))}
                className="inline-flex items-center gap-1 hover:text-slate-300"
              >
                <ChevronsUpDown className="h-3 w-3" />
                Expand all
              </button>
              <button
                type="button"
                onClick={() => setExpandedFolders(new Set())}
                className="inline-flex items-center gap-1 hover:text-slate-300"
              >
                <ChevronsDownUp className="h-3 w-3" />
                Collapse all
              </button>
            </div>
          </div>
        ) : (
          <div className="mt-2.5 space-y-2">
            <div className="relative">
              <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
              <input
                type="text"
                value={symbolQuery}
                onChange={(e) => setSymbolQuery(e.target.value)}
                placeholder="Search symbols..."
                aria-label="Search Java symbols"
                className="h-8 w-full rounded-md border border-slate-800 bg-atlas-bg pl-8 pr-7 font-mono text-xs text-slate-200 placeholder:text-slate-500 focus:border-blue-500/40 focus:outline-none"
              />
              {symbolQuery && (
                <button
                  type="button"
                  onClick={() => setSymbolQuery('')}
                  aria-label="Clear symbol search"
                  className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-500 hover:text-slate-300"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              )}
            </div>

            <select
              value={symbolType}
              onChange={(e) => setSymbolType(e.target.value)}
              aria-label="Filter symbol type"
              className="h-8 w-full rounded-md border border-slate-800 bg-atlas-bg px-2.5 text-xs text-slate-200 focus:border-blue-500/40 focus:outline-none"
            >
              {SYMBOL_TYPES.map((t) => (
                <option key={t.value} value={t.value}>
                  {t.label}
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {/* Independent Scrollable Tree / Symbol List */}
      <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain p-2">
        {sidebarMode === 'files' ? (
          loadingFiles ? (
            <div className="py-10 text-center text-xs text-slate-400">Loading file tree...</div>
          ) : filesError ? (
            <div className="p-3 text-xs text-red-300">{filesError}</div>
          ) : filteredTree.length === 0 ? (
            <div className="px-3 py-8 text-center text-xs text-slate-500">
              {files.length === 0
                ? 'No indexed files available.'
                : `No files match "${fileQuery}".`}
            </div>
          ) : (
            filteredTree.map((node) => (
              <FileTreeNode
                key={node.path}
                node={node}
                expandedFolders={activeExpandedFolders}
                onToggleFolder={toggleFolder}
                selectedFilePath={selectedFile?.filePath}
                onSelectFile={onSelectFile}
              />
            ))
          )
        ) : !hasCompletedAnalysis ? (
          <div className="px-3 py-8 text-center text-xs text-slate-400">
            <Sparkles className="mx-auto h-6 w-6 text-slate-600" />
            <p className="mt-2 font-medium text-slate-300">No completed analysis yet</p>
            <p className="mt-1 text-slate-500">
              Run Code Analysis to search classes, interfaces, methods, and fields.
            </p>
          </div>
        ) : loadingSymbols ? (
          <div className="py-10 text-center text-xs text-slate-400">Searching symbols...</div>
        ) : symbolError ? (
          <div className="p-3 text-xs text-red-300">{symbolError}</div>
        ) : !symbolPage?.content?.length ? (
          <div className="px-3 py-8 text-center text-xs text-slate-500">
            No symbols match your search.
          </div>
        ) : (
          <div className="space-y-1">
            {symbolPage.content.map((sym) => (
              <button
                key={sym.id}
                type="button"
                onClick={() => onSelectSymbol(sym)}
                className="flex w-full flex-col rounded-md border border-transparent px-2.5 py-2 text-left transition-colors hover:border-slate-800 hover:bg-slate-800/40"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="truncate font-mono text-xs font-medium text-slate-100">
                    {sym.symbolName}
                  </span>
                  <Badge variant="blue">{sym.symbolType}</Badge>
                </div>
                <span className="mt-0.5 truncate font-mono text-[10.5px] text-slate-400">
                  {sym.filePath}
                  {sym.startLine ? ` · L${sym.startLine}` : ''}
                </span>
              </button>
            ))}

            {symbolPage.totalPages > 1 && (
              <div className="mt-2 flex items-center justify-between border-t border-atlas-border pt-2 text-[11px] text-slate-400">
                <button
                  type="button"
                  disabled={!symbolPage.hasPrevious}
                  onClick={() => fetchSymbols(symbolPage.page - 1)}
                  className="rounded border border-slate-800 px-2 py-0.5 disabled:opacity-40"
                >
                  Prev
                </button>
                <span className="font-mono">
                  {symbolPage.page + 1}/{symbolPage.totalPages}
                </span>
                <button
                  type="button"
                  disabled={!symbolPage.hasNext}
                  onClick={() => fetchSymbols(symbolPage.page + 1)}
                  className="rounded border border-slate-800 px-2 py-0.5 disabled:opacity-40"
                >
                  Next
                </button>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
