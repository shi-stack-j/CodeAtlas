import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Background,
  BackgroundVariant,
  MiniMap,
  ReactFlow,
  ReactFlowProvider,
  useEdgesState,
  useNodesState,
  useReactFlow,
} from '@xyflow/react';
import '@xyflow/react/dist/style.css';
import { AlertCircle, Loader2, Network, Play, RefreshCw } from 'lucide-react';
import { fetchArchitectureGraphData } from '../../services/analysisService';
import { useTheme } from '../../context/ThemeContext';
import {
  buildArchitectureGraph,
  GRAPH_NODE_TYPES,
  layoutArchitectureNodes,
  NODE_TYPE_META,
  RELATIONSHIP_TYPE_META,
} from '../../utils/architectureGraphMapper';
import ArchitectureNode, { PackageGroupNode } from './ArchitectureNode';
import ArchitectureFilters from './ArchitectureFilters';
import ArchitectureDetailsPanel from './ArchitectureDetailsPanel';

const NODE_TYPES = {
  architectureNode: ArchitectureNode,
  packageGroup: PackageGroupNode,
};

function ArchitectureCanvas({ rawGraph, onOpenNodeInCodeExplorer }) {
  const { theme } = useTheme();
  const isLight = theme === 'light';
  const { fitView, zoomIn, zoomOut, setCenter } = useReactFlow();

  const [layoutMode, setLayoutMode] = useState('package');
  const [searchQuery, setSearchQuery] = useState('');
  const [debouncedSearchQuery, setDebouncedSearchQuery] = useState('');
  const [visibleNodeTypes, setVisibleNodeTypes] = useState(
    () => new Set(GRAPH_NODE_TYPES)
  );
  const [visibleRelationshipTypes, setVisibleRelationshipTypes] = useState(
    () => new Set(Object.keys(RELATIONSHIP_TYPE_META))
  );
  const [selectedNodeId, setSelectedNodeId] = useState(null);
  const [inspectorOpen, setInspectorOpen] = useState(true);
  const [inspectorWidth, setInspectorWidth] = useState(340);

  const resizingRef = useRef(false);
  const resizeRafRef = useRef(null);
  const pendingWidthRef = useRef(340);

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearchQuery(searchQuery);
    }, 120);
    return () => clearTimeout(timer);
  }, [searchQuery]);

  // Cleanly resize right inspector on desktop at rAF cadence without leaking body styles
  useEffect(() => {
    const handleMouseMove = (event) => {
      if (!resizingRef.current) return;
      pendingWidthRef.current = Math.min(480, Math.max(280, window.innerWidth - event.clientX));
      if (resizeRafRef.current == null) {
        resizeRafRef.current = requestAnimationFrame(() => {
          resizeRafRef.current = null;
          setInspectorWidth(pendingWidthRef.current);
        });
      }
    };
    const handleMouseUp = () => {
      if (resizingRef.current) {
        resizingRef.current = false;
        document.body.style.cursor = '';
        document.body.style.userSelect = '';
      }
    };
    window.addEventListener('mousemove', handleMouseMove);
    window.addEventListener('mouseup', handleMouseUp);
    return () => {
      window.removeEventListener('mousemove', handleMouseMove);
      window.removeEventListener('mouseup', handleMouseUp);
      if (resizeRafRef.current != null) {
        cancelAnimationFrame(resizeRafRef.current);
      }
      document.body.style.cursor = '';
      document.body.style.userSelect = '';
    };
  }, []);

  const handleStartResize = useCallback((event) => {
    event.preventDefault();
    resizingRef.current = true;
    document.body.style.cursor = 'col-resize';
    document.body.style.userSelect = 'none';
  }, []);

  const handleToggleNodeType = useCallback((type) => {
    setVisibleNodeTypes((prev) => {
      const next = new Set(prev);
      if (next.has(type)) {
        next.delete(type);
      } else {
        next.add(type);
      }
      return next;
    });
  }, []);

  const handleToggleRelationshipType = useCallback((relType) => {
    setVisibleRelationshipTypes((prev) => {
      const next = new Set(prev);
      if (next.has(relType)) {
        next.delete(relType);
      } else {
        next.add(relType);
      }
      return next;
    });
  }, []);

  // Dynamically re-pack visible nodes whenever filters or layout mode change
  const filteredData = useMemo(() => {
    const normalizedSearch = debouncedSearchQuery.trim().toLowerCase();

    const matchingRecords = (rawGraph.nodeRecords || []).filter((record) => {
      if (!visibleNodeTypes.has(record.symbolType)) {
        return false;
      }
      if (!normalizedSearch) {
        return true;
      }
      return (
        record.symbolName?.toLowerCase().includes(normalizedSearch) ||
        record.qualifiedName?.toLowerCase().includes(normalizedSearch) ||
        record.packageName?.toLowerCase().includes(normalizedSearch) ||
        record.filePath?.toLowerCase().includes(normalizedSearch)
      );
    });

    const visibleIds = new Set(matchingRecords.map((r) => r.id));
    const positionedNodes = layoutArchitectureNodes(matchingRecords, layoutMode);

    const edges = (rawGraph.edges || []).filter(
      (edge) =>
        visibleIds.has(edge.source) &&
        visibleIds.has(edge.target) &&
        visibleRelationshipTypes.has(edge.data?.relationshipType)
    );

    return {
      nodes: positionedNodes,
      typeCount: matchingRecords.length,
      edges,
    };
  }, [rawGraph, debouncedSearchQuery, visibleNodeTypes, visibleRelationshipTypes, layoutMode]);

  const [nodes, setNodes, onNodesChange] = useNodesState(filteredData.nodes);
  const [edges, setEdges, onEdgesChange] = useEdgesState(filteredData.edges);

  useEffect(() => {
    const activeSelectedId =
      selectedNodeId &&
      filteredData.nodes.some(
        (n) => n.type === 'architectureNode' && n.id === selectedNodeId
      )
        ? selectedNodeId
        : null;
    const isSelectedMode = Boolean(activeSelectedId);
    const connectedIds = new Set();

    if (activeSelectedId) {
      connectedIds.add(activeSelectedId);
      for (const edge of filteredData.edges) {
        if (edge.source === activeSelectedId) connectedIds.add(edge.target);
        if (edge.target === activeSelectedId) connectedIds.add(edge.source);
      }
    }

    const totalVisibleEdges = filteredData.edges.length;
    const hideRestingLabels = totalVisibleEdges > 36;

    setNodes(
      filteredData.nodes.map((node) => {
        if (node.type === 'packageGroup') {
          return node;
        }
        const isSelected = node.id === activeSelectedId;
        const isConnected = isSelectedMode && connectedIds.has(node.id);
        const isDimmed = isSelectedMode && !isConnected;
        return {
          ...node,
          selected: isSelected,
          data: {
            ...node.data,
            isSelected,
            _highlighted: isConnected && !isSelected,
            _dimmed: isDimmed,
          },
        };
      })
    );

    setEdges(
      filteredData.edges.map((edge) => {
        const isConnected =
          isSelectedMode &&
          (edge.source === activeSelectedId || edge.target === activeSelectedId);
        const opacity = isSelectedMode
          ? isConnected
            ? 0.96
            : 0.08
          : hideRestingLabels
          ? 0.42
          : 0.82;
        const showLabel = isConnected || (!isSelectedMode && !hideRestingLabels);

        return {
          ...edge,
          label: showLabel
            ? RELATIONSHIP_TYPE_META[edge.data?.relationshipType]?.edgeLabel || edge.label
            : undefined,
          animated: isConnected && edge.data?.relationshipType === 'EXTENDS',
          labelStyle: {
            fill: isLight ? '#0F172A' : '#E2E8F0',
            fontSize: 10,
            fontWeight: 500,
            fontFamily: 'JetBrains Mono, monospace',
          },
          labelBgStyle: {
            fill: isLight ? '#F8FAFC' : '#0B1120',
            fillOpacity: 0.92,
          },
          style: {
            ...edge.style,
            opacity,
            strokeWidth: isConnected ? 2.2 : 1.4,
          },
          zIndex: isConnected ? 10 : 0,
        };
      })
    );
  }, [filteredData, selectedNodeId, isLight, setNodes, setEdges]);

  const handleNodeClick = useCallback((_, node) => {
    if (node.type === 'architectureNode') {
      setSelectedNodeId(node.id);
      setInspectorOpen(true);
    }
  }, []);

  const handlePaneClick = useCallback(() => {
    setSelectedNodeId(null);
  }, []);

  const proOptions = useMemo(() => ({ hideAttribution: true }), []);

  const miniMapStyle = useMemo(
    () => ({
      width: 164,
      height: 108,
      backgroundColor: isLight ? 'rgba(255, 255, 255, 0.9)' : 'rgba(9, 14, 26, 0.88)',
      border: `1px solid ${isLight ? '#CBD5E1' : '#1E293B'}`,
      borderRadius: '10px',
    }),
    [isLight]
  );

  const miniMapNodeColor = useCallback((node) => {
    if (node.type === 'packageGroup') return 'transparent';
    return NODE_TYPE_META[node.data?.symbolType]?.accent || '#3B82F6';
  }, []);

  const handleShowAllRelationships = useCallback(() => {
    setVisibleRelationshipTypes(new Set(Object.keys(RELATIONSHIP_TYPE_META)));
  }, []);

  const handleHideAllRelationships = useCallback(() => {
    setVisibleRelationshipTypes(new Set());
  }, []);

  const handleClearSelection = useCallback(() => setSelectedNodeId(null), []);
  const handleToggleInspector = useCallback(() => setInspectorOpen((prev) => !prev), []);
  useEffect(() => {
    if (!rawGraph?.nodeRecords?.length) return undefined;
    const timer = setTimeout(() => {
      fitView({ padding: 0.14, duration: 280, maxZoom: 1.05 });
    }, 60);
    return () => clearTimeout(timer);
  }, [layoutMode, rawGraph, fitView]);

  // Graph statistics & top hubs for the Inspector overview
  const graphSummary = useMemo(() => {
    const countsByType = {};
    const packages = new Set();
    const records = rawGraph.nodeRecords || [];

    for (const r of records) {
      countsByType[r.symbolType] = (countsByType[r.symbolType] || 0) + 1;
      if (r.packageName) packages.add(r.packageName);
    }

    const topHubs = records
      .map((node) => {
        const inc = (rawGraph.incomingByNodeId.get(node.id) || []).length;
        const out = (rawGraph.outgoingByNodeId.get(node.id) || []).length;
        return { node, degree: inc + out };
      })
      .filter((item) => item.degree > 0)
      .sort((a, b) => b.degree - a.degree)
      .slice(0, 6);

    return {
      totalNodes: records.length,
      totalEdges: (rawGraph.edges || []).length,
      packageCount: packages.size,
      countsByType,
      topHubs,
    };
  }, [rawGraph]);

  const selectedNodeData = useMemo(() => {
    if (!selectedNodeId) return null;
    return (rawGraph.nodeRecords || []).find((n) => n.id === selectedNodeId) || null;
  }, [rawGraph.nodeRecords, selectedNodeId]);

  const selectedOutgoing = useMemo(() => {
    if (!selectedNodeId) return [];
    return rawGraph.outgoingByNodeId.get(selectedNodeId) || [];
  }, [rawGraph.outgoingByNodeId, selectedNodeId]);

  const selectedIncoming = useMemo(() => {
    if (!selectedNodeId) return [];
    return rawGraph.incomingByNodeId.get(selectedNodeId) || [];
  }, [rawGraph.incomingByNodeId, selectedNodeId]);

  const focusNodeById = useCallback(
    (nodeId) => {
      setSelectedNodeId(nodeId);
      setInspectorOpen(true);
      const targetFlowNode = filteredData.nodes.find(
        (n) => n.id === nodeId && n.type === 'architectureNode'
      );
      if (targetFlowNode?.position) {
        setCenter(
          targetFlowNode.position.x + 118,
          targetFlowNode.position.y + 54,
          { zoom: 1.05, duration: 360 }
        );
      }
    },
    [filteredData.nodes, setCenter]
  );

  const handleFocusSearchMatch = useCallback(() => {
    const firstMatch = filteredData.nodes.find((n) => n.type === 'architectureNode');
    if (firstMatch) {
      focusNodeById(firstMatch.id);
    }
  }, [filteredData.nodes, focusNodeById]);

  const handleOpenDependencyInCode = useCallback(
    (nodeId) => {
      const targetNode = (rawGraph.nodeRecords || []).find((n) => n.id === nodeId);
      if (targetNode && onOpenNodeInCodeExplorer) {
        onOpenNodeInCodeExplorer(targetNode);
      }
    },
    [rawGraph.nodeRecords, onOpenNodeInCodeExplorer]
  );

  const handleFitView = useCallback(() => {
    fitView({ padding: 0.14, duration: 260, maxZoom: 1.05 });
  }, [fitView]);

  const handleZoomIn = useCallback(() => {
    zoomIn({ duration: 180 });
  }, [zoomIn]);

  const handleZoomOut = useCallback(() => {
    zoomOut({ duration: 180 });
  }, [zoomOut]);

  return (
    <div className="flex min-h-0 flex-1 flex-col overflow-hidden">
      <ArchitectureFilters
        searchQuery={searchQuery}
        onSearchChange={setSearchQuery}
        onFocusSearchMatch={handleFocusSearchMatch}
        visibleNodeTypes={visibleNodeTypes}
        onToggleNodeType={handleToggleNodeType}
        visibleRelationshipTypes={visibleRelationshipTypes}
        onToggleRelationshipType={handleToggleRelationshipType}
        onShowAllRelationships={handleShowAllRelationships}
        onHideAllRelationships={handleHideAllRelationships}
        layoutMode={layoutMode}
        onChangeLayoutMode={setLayoutMode}
        hasSelection={Boolean(selectedNodeId)}
        onClearSelection={handleClearSelection}
        onZoomIn={handleZoomIn}
        onZoomOut={handleZoomOut}
        onFitView={handleFitView}
        inspectorOpen={inspectorOpen}
        onToggleInspector={handleToggleInspector}
        visibleNodeCount={filteredData.typeCount}
        totalNodeCount={(rawGraph.nodeRecords || []).length}
        visibleEdgeCount={filteredData.edges.length}
      />

      <div className="flex min-h-0 flex-1 flex-col overflow-hidden lg:flex-row">
        {/* Main Architecture Canvas */}
        <div className="relative h-[62vh] w-full min-w-0 bg-atlas-bg lg:h-full lg:min-h-0 lg:flex-1">
          {filteredData.typeCount === 0 ? (
            <div className="flex h-full flex-col items-center justify-center p-8 text-center">
              <Network className="h-9 w-9 text-atlas-dim" />
              <p className="mt-3 text-sm font-medium text-atlas-text">
                No nodes match current filters
              </p>
              <p className="mt-1 max-w-sm text-xs text-atlas-muted">
                Adjust the search query or re-enable symbol types in the toolbar to view
                architecture components.
              </p>
            </div>
          ) : (
            <ReactFlow
              nodes={nodes}
              edges={edges}
              nodeTypes={NODE_TYPES}
              colorMode={isLight ? 'light' : 'dark'}
              onNodesChange={onNodesChange}
              onEdgesChange={onEdgesChange}
              onNodeClick={handleNodeClick}
              onPaneClick={handlePaneClick}
              minZoom={0.12}
              maxZoom={2}
              proOptions={proOptions}
            >
              <Background
                variant={BackgroundVariant.Dots}
                gap={24}
                size={1.2}
                color={isLight ? '#CBD5E1' : '#1E293B'}
              />

              <MiniMap
                position="bottom-right"
                pannable
                zoomable
                style={miniMapStyle}
                maskColor={isLight ? 'rgba(226, 232, 240, 0.55)' : 'rgba(2, 6, 23, 0.65)'}
                nodeColor={miniMapNodeColor}
              />
            </ReactFlow>
          )}

          {/* Compact Floating Type Legend */}
          <div className="pointer-events-none absolute bottom-3 left-3 z-10 hidden flex-wrap items-center gap-3 rounded-lg border border-atlas-border bg-atlas-surface/90 px-3 py-1.5 backdrop-blur-md sm:inline-flex">
            {GRAPH_NODE_TYPES.map((type) => {
              const meta = NODE_TYPE_META[type];
              return (
                <span
                  key={type}
                  className="inline-flex items-center gap-1.5 text-[11px] font-medium text-atlas-muted"
                >
                  <span
                    className="h-2 w-2 rounded-full"
                    style={{ backgroundColor: meta.accent }}
                  />
                  {meta.label}
                </span>
              );
            })}
          </div>
        </div>

        {/* Collapsible & Resizable Right Inspector */}
        {inspectorOpen && (
          <>
            <div
              role="separator"
              aria-orientation="vertical"
              aria-label="Resize inspector panel"
              onMouseDown={handleStartResize}
              className="hidden w-1 shrink-0 cursor-col-resize bg-atlas-border transition-colors hover:bg-blue-500/60 lg:block"
            />
            <aside
              style={{ '--inspector-w': `${inspectorWidth}px` }}
              className="flex h-[340px] w-full shrink-0 flex-col border-t border-atlas-border lg:h-full lg:w-[var(--inspector-w)] lg:border-t-0"
            >
              <ArchitectureDetailsPanel
                selectedNode={selectedNodeData}
                outgoing={selectedOutgoing}
                incoming={selectedIncoming}
                graphSummary={graphSummary}
                onSelectNodeById={focusNodeById}
                onClearSelection={() => setSelectedNodeId(null)}
                onOpenInCodeExplorer={onOpenNodeInCodeExplorer}
                onOpenDependencyInCode={handleOpenDependencyInCode}
                onCollapse={() => setInspectorOpen(false)}
              />
            </aside>
          </>
        )}
      </div>
    </div>
  );
}

function ArchitectureExplorer({
  repositoryId,
  repositoryStatus,
  analysis,
  loadingAnalysis,
  startingAnalysis,
  onStartAnalysis,
  onOpenNodeInCodeExplorer,
}) {
  const [graphData, setGraphData] = useState(null);
  const [loadingGraph, setLoadingGraph] = useState(false);
  const [graphError, setGraphError] = useState(null);
  const [reloadKey, setReloadKey] = useState(0);

  const analysisStatus = analysis?.status;
  const analysisId = analysis?.id;

  useEffect(() => {
    let active = true;

    async function loadGraph() {
      if (!repositoryId || !analysisId || analysisStatus !== 'COMPLETED') {
        return;
      }

      try {
        setLoadingGraph(true);
        setGraphError(null);
        const data = await fetchArchitectureGraphData(repositoryId, analysisId);
        if (!active) return;

        const mapped = buildArchitectureGraph(data);
        setGraphData(mapped);
      } catch (err) {
        if (!active) return;
        const message =
          err.response?.data?.message ||
          err.message ||
          'Failed to load architecture graph data.';
        setGraphError(message);
      } finally {
        if (active) {
          setLoadingGraph(false);
        }
      }
    }

    loadGraph();
    return () => {
      active = false;
    };
  }, [repositoryId, analysisId, analysisStatus, reloadKey]);

  if (loadingAnalysis && !analysis) {
    return (
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center p-12 text-center">
        <Loader2 className="h-7 w-7 animate-spin text-blue-500" />
        <p className="mt-3 text-sm text-atlas-muted">Checking analysis status...</p>
      </div>
    );
  }

  if (!analysis) {
    return (
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center p-10 text-center">
        <Network className="h-10 w-10 text-atlas-dim" />
        <h3 className="mt-4 text-base font-semibold text-atlas-text">
          Architecture Explorer Needs Code Analysis
        </h3>
        <p className="mt-2 max-w-md text-xs leading-relaxed text-atlas-muted">
          Run the Java Code Analysis Engine first to extract classes, interfaces, enums,
          records, and dependency relationships for interactive visualization.
        </p>
        {repositoryStatus === 'CONNECTED' && onStartAnalysis && (
          <button
            type="button"
            onClick={onStartAnalysis}
            disabled={startingAnalysis}
            className="atlas-solid-cta mt-5 inline-flex items-center gap-2 rounded-lg px-4 py-2 text-xs font-medium disabled:opacity-60"
          >
            {startingAnalysis ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Play className="h-3.5 w-3.5" />
            )}
            Analyze Java Code
          </button>
        )}
      </div>
    );
  }

  if (analysisStatus === 'PENDING' || analysisStatus === 'RUNNING') {
    return (
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center p-10 text-center">
        <Loader2 className="h-8 w-8 animate-spin text-blue-500" />
        <h3 className="mt-4 text-sm font-semibold text-atlas-text">
          Java Code Analysis in Progress
        </h3>
        <p className="mt-1.5 max-w-md text-xs text-atlas-muted">
          The architecture graph will unlock automatically once parsing completes.
        </p>
      </div>
    );
  }

  if (analysisStatus === 'FAILED') {
    return (
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center p-10 text-center">
        <AlertCircle className="h-9 w-9 text-rose-500" />
        <h3 className="mt-4 text-sm font-semibold text-atlas-text">
          Latest Analysis Failed
        </h3>
        <p className="mt-1.5 max-w-md text-xs text-atlas-muted">
          {analysis.errorSummary ||
            'Architecture visualization could not be generated because the analysis run failed.'}
        </p>
        {onStartAnalysis && (
          <button
            type="button"
            onClick={onStartAnalysis}
            disabled={startingAnalysis}
            className="mt-4 inline-flex items-center gap-2 rounded-lg border border-atlas-border bg-atlas-bg px-3.5 py-2 text-xs font-medium text-atlas-text hover:bg-atlas-panel"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Retry Analysis
          </button>
        )}
      </div>
    );
  }

  if (loadingGraph) {
    return (
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center p-12 text-center">
        <Loader2 className="h-7 w-7 animate-spin text-blue-500" />
        <p className="mt-3 text-sm text-atlas-muted">
          Building interactive architecture graph...
        </p>
      </div>
    );
  }

  if (graphError) {
    return (
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center p-10 text-center">
        <AlertCircle className="h-9 w-9 text-rose-500" />
        <h3 className="mt-4 text-sm font-semibold text-atlas-text">
          Unable to Load Architecture Graph
        </h3>
        <p className="mt-1.5 max-w-md text-xs text-atlas-muted">{graphError}</p>
        <button
          type="button"
          onClick={() => setReloadKey((k) => k + 1)}
          className="mt-4 inline-flex items-center gap-2 rounded-lg border border-atlas-border bg-atlas-bg px-3.5 py-2 text-xs font-medium text-atlas-text hover:bg-atlas-panel"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          Retry
        </button>
      </div>
    );
  }

  if (!graphData || (graphData.nodeRecords || []).length === 0) {
    return (
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center p-10 text-center">
        <Network className="h-9 w-9 text-atlas-dim" />
        <h3 className="mt-4 text-sm font-semibold text-atlas-text">
          No Graphable Java Types Found
        </h3>
        <p className="mt-1.5 max-w-md text-xs text-atlas-muted">
          This repository does not contain parsed Java classes, interfaces, enums, or
          records to display in the architecture graph.
        </p>
      </div>
    );
  }

  return (
    <div className="flex min-h-0 flex-1 flex-col overflow-hidden">
      <ReactFlowProvider>
        <ArchitectureCanvas
          rawGraph={graphData}
          onOpenNodeInCodeExplorer={onOpenNodeInCodeExplorer}
        />
      </ReactFlowProvider>
    </div>
  );
}

export default ArchitectureExplorer;
