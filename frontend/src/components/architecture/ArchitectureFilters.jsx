import { useEffect, useRef, useState } from 'react';
import {
  ChevronDown,
  Filter,
  Layers,
  Maximize2,
  Package,
  PanelRightClose,
  PanelRightOpen,
  RotateCcw,
  Search,
  X,
  ZoomIn,
  ZoomOut,
} from 'lucide-react';
import {
  GRAPH_NODE_TYPES,
  NODE_TYPE_META,
  RELATIONSHIP_TYPE_META,
} from '../../utils/architectureGraphMapper';

/**
 * Compact, logically grouped toolbar for searching, filtering, layout switching,
 * zooming, and toggling the Architecture Inspector.
 */
function ArchitectureFilters({
  searchQuery,
  onSearchChange,
  onFocusSearchMatch,
  visibleNodeTypes,
  onToggleNodeType,
  visibleRelationshipTypes,
  onToggleRelationshipType,
  onShowAllRelationships,
  onHideAllRelationships,
  layoutMode,
  onChangeLayoutMode,
  hasSelection,
  onClearSelection,
  onZoomIn,
  onZoomOut,
  onFitView,
  inspectorOpen,
  onToggleInspector,
  visibleNodeCount,
  totalNodeCount,
  visibleEdgeCount,
}) {
  const [edgesMenuOpen, setEdgesMenuOpen] = useState(false);
  const edgesMenuRef = useRef(null);

  const totalRelCount = Object.keys(RELATIONSHIP_TYPE_META).length;
  const activeRelCount = visibleRelationshipTypes.size;

  useEffect(() => {
    if (!edgesMenuOpen) return undefined;

    const handlePointerDown = (event) => {
      if (edgesMenuRef.current && !edgesMenuRef.current.contains(event.target)) {
        setEdgesMenuOpen(false);
      }
    };

    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setEdgesMenuOpen(false);
      }
    };

    document.addEventListener('mousedown', handlePointerDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [edgesMenuOpen]);

  return (
    <div className="shrink-0 border-b border-atlas-border bg-atlas-surface/90 px-4 py-2.5 backdrop-blur-md">
      <div className="flex flex-wrap items-center justify-between gap-2.5">
        {/* Left Group: Search + Node Type Filters + Collapsible Edge Filters */}
        <div className="flex flex-wrap items-center gap-2">
          {/* Search Input */}
          <div className="relative w-56 sm:w-64">
            <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-atlas-dim" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => onSearchChange(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && onFocusSearchMatch) {
                  e.preventDefault();
                  onFocusSearchMatch();
                }
              }}
              placeholder="Find type or package… (Enter)"
              aria-label="Search architecture nodes"
              className="h-8 w-full rounded-lg border border-atlas-border bg-atlas-bg pl-8 pr-7 text-xs text-atlas-text placeholder:text-atlas-dim focus:border-blue-500/60 focus:outline-none"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => onSearchChange('')}
                title="Clear search"
                aria-label="Clear search"
                className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-0.5 text-atlas-dim hover:text-atlas-text"
              >
                <X className="h-3 w-3" />
              </button>
            )}
          </div>

          <div className="hidden h-5 w-px bg-atlas-border sm:block" />

          {/* Node Type Filter Pills */}
          <div className="flex flex-wrap items-center gap-1" role="group" aria-label="Node type filters">
            {GRAPH_NODE_TYPES.map((type) => {
              const meta = NODE_TYPE_META[type];
              const active = visibleNodeTypes.has(type);
              return (
                <button
                  key={type}
                  type="button"
                  onClick={() => onToggleNodeType(type)}
                  className={`inline-flex h-8 items-center gap-1.5 rounded-lg border px-2.5 text-[11px] font-medium transition-colors ${
                    active
                      ? 'border-atlas-border bg-atlas-panel text-atlas-text shadow-sm'
                      : 'border-transparent bg-transparent text-atlas-dim hover:border-atlas-border-subtle hover:bg-atlas-panel/40 hover:text-atlas-muted'
                  }`}
                >
                  <span
                    className={`h-2 w-2 rounded-full transition-opacity ${active ? 'opacity-100' : 'opacity-35'}`}
                    style={{ backgroundColor: meta.accent }}
                  />
                  {meta.label}
                </button>
              );
            })}
          </div>

          {/* Collapsible Edge Filters Popover */}
          <div className="relative" ref={edgesMenuRef}>
            <button
              type="button"
              onClick={() => setEdgesMenuOpen((prev) => !prev)}
              aria-expanded={edgesMenuOpen}
              className={`inline-flex h-8 items-center gap-1.5 rounded-lg border px-2.5 text-[11px] font-medium transition-colors ${
                edgesMenuOpen || activeRelCount < totalRelCount
                  ? 'border-blue-500/40 bg-blue-500/10 text-blue-600 dark:text-blue-300'
                  : 'border-atlas-border bg-atlas-bg text-atlas-muted hover:text-atlas-text'
              }`}
            >
              <Filter className="h-3.5 w-3.5" />
              <span>Edges</span>
              <span className="rounded bg-atlas-panel px-1.5 py-0.5 font-mono text-[10px] text-atlas-text">
                {activeRelCount}/{totalRelCount}
              </span>
              <ChevronDown
                className={`h-3.5 w-3.5 transition-transform ${edgesMenuOpen ? 'rotate-180' : ''}`}
              />
            </button>

            {edgesMenuOpen && (
              <div className="absolute left-0 top-full z-40 mt-2 w-72 rounded-xl border border-atlas-border bg-atlas-surface p-3 shadow-2xl">
                <div className="mb-2.5 flex items-center justify-between border-b border-atlas-border-subtle pb-2">
                  <span className="text-[11px] font-semibold uppercase tracking-wider text-atlas-muted">
                    Relationship Filters
                  </span>
                  <div className="flex items-center gap-2 text-[11px]">
                    <button
                      type="button"
                      onClick={onShowAllRelationships}
                      className="font-medium text-blue-500 hover:text-blue-400"
                    >
                      Show All
                    </button>
                    <span className="text-atlas-dim">·</span>
                    <button
                      type="button"
                      onClick={onHideAllRelationships}
                      className="font-medium text-atlas-muted hover:text-atlas-text"
                    >
                      Hide All
                    </button>
                  </div>
                </div>

                <div className="space-y-1">
                  {Object.entries(RELATIONSHIP_TYPE_META).map(([relType, meta]) => {
                    const active = visibleRelationshipTypes.has(relType);
                    return (
                      <button
                        key={relType}
                        type="button"
                        onClick={() => onToggleRelationshipType(relType)}
                        className={`flex w-full items-center justify-between rounded-lg px-2.5 py-1.5 text-left text-xs transition-colors ${
                          active
                            ? 'bg-atlas-panel text-atlas-text'
                            : 'text-atlas-dim hover:bg-atlas-panel/50 hover:text-atlas-muted'
                        }`}
                      >
                        <span className="flex items-center gap-2">
                          <span
                            className="h-2 w-3 rounded-sm transition-opacity"
                            style={{
                              backgroundColor: meta.color,
                              opacity: active ? 1 : 0.3,
                            }}
                          />
                          <span>{meta.label}</span>
                        </span>
                        <span
                          className={`h-3.5 w-3.5 rounded border text-[9px] font-bold flex items-center justify-center ${
                            active
                              ? 'border-blue-500 bg-blue-500 text-white'
                              : 'border-atlas-border bg-atlas-bg text-transparent'
                          }`}
                        >
                          ✓
                        </span>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}
          </div>
        </div>

        {/* Right Group: Counts + Layout Switcher + Zoom/Fit + Inspector Toggle */}
        <div className="flex flex-wrap items-center gap-2">
          <span className="hidden font-mono text-[11px] text-atlas-muted xl:inline">
            {visibleNodeCount}/{totalNodeCount} nodes · {visibleEdgeCount} edges
          </span>

          {/* Layout Mode Switcher */}
          <div
            className="inline-flex h-8 items-center rounded-lg border border-atlas-border bg-atlas-bg p-0.5"
            role="group"
            aria-label="Graph layout mode"
          >
            <button
              type="button"
              onClick={() => onChangeLayoutMode('package')}
              title="Group nodes into package clusters"
              className={`inline-flex h-full items-center gap-1.5 rounded-md px-2.5 text-[11px] font-medium transition-colors ${
                layoutMode === 'package'
                  ? 'bg-atlas-panel text-atlas-text shadow-sm'
                  : 'text-atlas-dim hover:text-atlas-text'
              }`}
            >
              <Package className="h-3 w-3" />
              Packages
            </button>
            <button
              type="button"
              onClick={() => onChangeLayoutMode('layer')}
              title="Arrange nodes by architectural layer"
              className={`inline-flex h-full items-center gap-1.5 rounded-md px-2.5 text-[11px] font-medium transition-colors ${
                layoutMode === 'layer'
                  ? 'bg-atlas-panel text-atlas-text shadow-sm'
                  : 'text-atlas-dim hover:text-atlas-text'
              }`}
            >
              <Layers className="h-3 w-3" />
              Layers
            </button>
          </div>

          {/* Zoom & Fit Controls */}
          <div className="inline-flex h-8 items-center divide-x divide-atlas-border rounded-lg border border-atlas-border bg-atlas-bg">
            <button
              type="button"
              onClick={onZoomOut}
              title="Zoom out"
              aria-label="Zoom out"
              className="inline-flex h-full items-center justify-center px-2 text-atlas-muted transition-colors hover:bg-atlas-panel hover:text-atlas-text rounded-l-lg"
            >
              <ZoomOut className="h-3.5 w-3.5" />
            </button>
            <button
              type="button"
              onClick={onZoomIn}
              title="Zoom in"
              aria-label="Zoom in"
              className="inline-flex h-full items-center justify-center px-2 text-atlas-muted transition-colors hover:bg-atlas-panel hover:text-atlas-text"
            >
              <ZoomIn className="h-3.5 w-3.5" />
            </button>
            <button
              type="button"
              onClick={onFitView}
              title="Fit entire graph in view"
              aria-label="Fit view"
              className="inline-flex h-full items-center gap-1 px-2.5 text-[11px] font-medium text-atlas-muted transition-colors hover:bg-atlas-panel hover:text-atlas-text rounded-r-lg"
            >
              <Maximize2 className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Fit</span>
            </button>
          </div>

          {hasSelection && (
            <button
              type="button"
              onClick={onClearSelection}
              title="Clear node selection"
              className="inline-flex h-8 items-center gap-1.5 rounded-lg border border-atlas-border bg-atlas-bg px-2.5 text-[11px] font-medium text-atlas-muted transition-colors hover:bg-atlas-panel hover:text-atlas-text"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Clear
            </button>
          )}

          {/* Inspector Toggle */}
          <button
            type="button"
            onClick={onToggleInspector}
            title={inspectorOpen ? 'Hide inspector panel' : 'Show inspector panel'}
            aria-label={inspectorOpen ? 'Hide inspector panel' : 'Show inspector panel'}
            className={`inline-flex h-8 items-center gap-1.5 rounded-lg border px-2.5 text-[11px] font-medium transition-colors ${
              inspectorOpen
                ? 'border-blue-500/40 bg-blue-500/10 text-blue-600 dark:text-blue-300'
                : 'border-atlas-border bg-atlas-bg text-atlas-muted hover:bg-atlas-panel hover:text-atlas-text'
            }`}
          >
            {inspectorOpen ? (
              <PanelRightClose className="h-3.5 w-3.5" />
            ) : (
              <PanelRightOpen className="h-3.5 w-3.5" />
            )}
            <span className="hidden md:inline">Inspector</span>
          </button>
        </div>
      </div>
    </div>
  );
}

export default ArchitectureFilters;
