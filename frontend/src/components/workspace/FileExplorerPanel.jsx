import { useMemo, useState } from 'react';
import { ChevronDown, ChevronRight, FileCode2, Folder, FolderOpen, Search, X } from 'lucide-react';
import { useWorkspace } from '../../context/WorkspaceContext';

function filterTree(nodes, query) {
  if (!query) return nodes;
  const lower = query.toLowerCase();
  return nodes
    .map((node) => {
      if (node.type === 'file') {
        return node.name.toLowerCase().includes(lower) ? node : null;
      }
      const filteredChildren = filterTree(node.children || [], query);
      if (filteredChildren.length > 0 || node.name.toLowerCase().includes(lower)) {
        return { ...node, children: filteredChildren };
      }
      return null;
    })
    .filter(Boolean);
}

function TreeNode({ node, depth = 0, selectedFilePath, onSelectFile }) {
  const [expanded, setExpanded] = useState(true);

  if (node.type === 'folder') {
    return (
      <div>
        <button
          type="button"
          onClick={() => setExpanded((prev) => !prev)}
          style={{ paddingLeft: `${depth * 12 + 8}px` }}
          className="flex w-full items-center gap-1.5 rounded-lg py-1.5 pr-2 text-left font-mono text-xs text-atlas-text transition-colors hover:bg-atlas-panel/80"
        >
          {expanded ? (
            <ChevronDown className="h-3.5 w-3.5 shrink-0 text-atlas-dim" />
          ) : (
            <ChevronRight className="h-3.5 w-3.5 shrink-0 text-atlas-dim" />
          )}
          {expanded ? (
            <FolderOpen className="h-3.5 w-3.5 shrink-0 text-cyan-500 dark:text-cyan-400" />
          ) : (
            <Folder className="h-3.5 w-3.5 shrink-0 text-cyan-500 dark:text-cyan-400" />
          )}
          <span className="truncate font-medium">{node.name}</span>
        </button>
        {expanded && node.children?.length > 0 && (
          <div>
            {node.children.map((child) => (
              <TreeNode
                key={child.path}
                node={child}
                depth={depth + 1}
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

  return (
    <button
      type="button"
      onClick={() => onSelectFile(node.path)}
      style={{ paddingLeft: `${depth * 12 + 22}px` }}
      className={`flex w-full items-center justify-between gap-2 rounded-lg py-1.5 pr-2 text-left font-mono text-xs transition-all ${
        isSelected
          ? 'bg-cyan-500/15 text-cyan-700 ring-1 ring-inset ring-cyan-500/35 dark:text-cyan-100'
          : 'text-atlas-muted hover:bg-atlas-panel/70 hover:text-atlas-text'
      }`}
    >
      <span className="flex min-w-0 items-center gap-1.5">
        <FileCode2
          className={`h-3.5 w-3.5 shrink-0 ${
            isSelected ? 'text-cyan-500 dark:text-cyan-300' : 'text-atlas-dim'
          }`}
        />
        <span className="truncate">{node.name}</span>
      </span>
      {node.layer && (
        <span className="shrink-0 rounded bg-atlas-panel/80 px-1.5 py-0.5 text-[9.5px] text-atlas-dim">
          {node.layer}
        </span>
      )}
    </button>
  );
}

export default function FileExplorerPanel({ onFileChosen }) {
  const { workspace, selectedFilePath, selectFile } = useWorkspace();
  const [query, setQuery] = useState('');

  const filteredTree = useMemo(
    () => filterTree(workspace?.fileTree || [], query.trim()),
    [workspace?.fileTree, query]
  );

  const handleSelect = (path) => {
    selectFile(path);
    if (onFileChosen) onFileChosen();
  };

  return (
    <div className="flex h-full flex-col bg-atlas-surface">
      <div className="border-b border-atlas-border-subtle px-3.5 py-3">
        <div className="flex items-center justify-between">
          <h2 className="font-mono text-[11px] font-semibold uppercase tracking-widest text-atlas-muted">
            Explorer
          </h2>
          <span className="rounded bg-atlas-panel px-1.5 py-0.5 font-mono text-[10px] text-atlas-muted">
            {workspace?.repository?.stats?.files || 0} files
          </span>
        </div>

        <div className="relative mt-2.5">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-atlas-dim" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Filter sample files..."
            aria-label="Filter repository files"
            className="h-8 w-full rounded-lg border border-atlas-border bg-atlas-bg pl-8 pr-7 font-mono text-xs text-atlas-text placeholder:text-atlas-dim focus:border-cyan-500/50 focus:outline-none"
          />
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              aria-label="Clear filter"
              className="absolute right-2 top-1/2 -translate-y-1/2 text-atlas-dim hover:text-atlas-text"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>
      </div>

      <div className="flex-1 space-y-0.5 overflow-y-auto p-2">
        {filteredTree.length > 0 ? (
          filteredTree.map((node) => (
            <TreeNode
              key={node.path}
              node={node}
              selectedFilePath={selectedFilePath}
              onSelectFile={handleSelect}
            />
          ))
        ) : (
          <div className="px-3 py-8 text-center text-xs text-atlas-dim">
            No files match &ldquo;{query}&rdquo;.
          </div>
        )}
      </div>
    </div>
  );
}
