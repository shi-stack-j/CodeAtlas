export const GRAPH_NODE_TYPES = ['CLASS', 'INTERFACE', 'ENUM', 'RECORD', 'ANNOTATION_TYPE'];

export const NODE_TYPE_META = {
  CLASS: {
    label: 'Class',
    shortLabel: 'CLASS',
    accent: '#3B82F6',
    stripeClass: 'bg-blue-500',
    badgeClass:
      'border-blue-500/35 bg-blue-500/12 text-blue-700 dark:text-blue-300',
    borderClass: 'border-atlas-border',
  },
  INTERFACE: {
    label: 'Interface',
    shortLabel: 'INTERFACE',
    accent: '#8B5CF6',
    stripeClass: 'bg-violet-500',
    badgeClass:
      'border-violet-500/35 bg-violet-500/12 text-violet-700 dark:text-violet-300',
    borderClass: 'border-atlas-border',
  },
  ENUM: {
    label: 'Enum',
    shortLabel: 'ENUM',
    accent: '#F59E0B',
    stripeClass: 'bg-amber-500',
    badgeClass:
      'border-amber-500/35 bg-amber-500/12 text-amber-700 dark:text-amber-300',
    borderClass: 'border-atlas-border',
  },
  RECORD: {
    label: 'Record',
    shortLabel: 'RECORD',
    accent: '#10B981',
    stripeClass: 'bg-emerald-500',
    badgeClass:
      'border-emerald-500/35 bg-emerald-500/12 text-emerald-700 dark:text-emerald-300',
    borderClass: 'border-atlas-border',
  },
  ANNOTATION_TYPE: {
    label: 'Annotation',
    shortLabel: 'ANNOTATION',
    accent: '#06B6D4',
    stripeClass: 'bg-cyan-500',
    badgeClass:
      'border-cyan-500/35 bg-cyan-500/12 text-cyan-700 dark:text-cyan-300',
    borderClass: 'border-atlas-border',
  },
};

export const RELATIONSHIP_TYPE_META = {
  EXTENDS: {
    label: 'Extends',
    edgeLabel: 'extends',
    color: '#3B82F6',
    dashArray: undefined,
  },
  IMPLEMENTS: {
    label: 'Implements',
    edgeLabel: 'implements',
    color: '#8B5CF6',
    dashArray: '6 4',
  },
  FIELD_DEPENDENCY: {
    label: 'Field Dependency',
    edgeLabel: 'field',
    color: '#10B981',
    dashArray: undefined,
  },
  PARAMETER_DEPENDENCY: {
    label: 'Parameter Dependency',
    edgeLabel: 'param',
    color: '#06B6D4',
    dashArray: '4 4',
  },
  RETURN_DEPENDENCY: {
    label: 'Return Dependency',
    edgeLabel: 'returns',
    color: '#A855F7',
    dashArray: '4 4',
  },
  OBJECT_CREATION: {
    label: 'Object Creation',
    edgeLabel: 'creates',
    color: '#F59E0B',
    dashArray: '5 3',
  },
  METHOD_INVOCATION: {
    label: 'Method Invocation',
    edgeLabel: 'calls',
    color: '#F97316',
    dashArray: undefined,
  },
};

const LAYER_LABELS = {
  0: 'API & Controllers',
  1: 'Interfaces & Annotations',
  2: 'Services & Core Logic',
  3: 'Domain Models, Enums & Records',
  4: 'Repositories & Persistence',
};

function derivePackageName(symbol, fileById) {
  const file = fileById.get(symbol.fileAnalysisId);
  if (file?.packageName) return file.packageName;
  if (symbol.qualifiedName && symbol.qualifiedName.includes('.')) {
    const parts = symbol.qualifiedName.split('.');
    parts.pop();
    return parts.join('.');
  }
  return '(default)';
}

function classifyLayerRank(symbol) {
  const spring = (symbol.springAnnotations || '').toLowerCase();
  if (spring.includes('@restcontroller') || spring.includes('@controller')) return 0;
  if (symbol.symbolType === 'INTERFACE' || symbol.symbolType === 'ANNOTATION_TYPE') return 1;
  if (spring.includes('@service') || spring.includes('@configuration') || spring.includes('@component')) {
    return 2;
  }
  if (spring.includes('@repository')) return 4;
  if (
    spring.includes('@entity') ||
    symbol.symbolType === 'RECORD' ||
    symbol.symbolType === 'ENUM'
  ) {
    return 3;
  }
  return 2;
}

function normalizeTargetTypeName(rawTarget) {
  if (!rawTarget) return null;
  const hashIdx = rawTarget.indexOf('#');
  return hashIdx >= 0 ? rawTarget.slice(0, hashIdx) : rawTarget;
}

/**
 * Computes a clean, wide 2D non-overlapping layout for a visible subset of type nodes.
 * Supports both package-clustered layout ('package') and architectural tier layout ('layer').
 */
export function layoutArchitectureNodes(nodeRecords, layoutMode = 'package') {
  if (!nodeRecords || nodeRecords.length === 0) {
    return [];
  }

  const NODE_W = 236;
  const NODE_H = 108;
  const INNER_GAP_X = 42;
  const INNER_GAP_Y = 34;

  if (layoutMode === 'layer') {
    const nodesByLayer = new Map();
    for (const record of nodeRecords) {
      if (!nodesByLayer.has(record.layerRank)) {
        nodesByLayer.set(record.layerRank, []);
      }
      nodesByLayer.get(record.layerRank).push(record);
    }

    const sortedRanks = Array.from(nodesByLayer.keys()).sort((a, b) => a - b);
    const maxCols = Math.max(6, Math.min(11, Math.ceil(Math.sqrt(nodeRecords.length * 1.7))));
    let currentY = 48;
    const flowNodes = [];

    for (const rank of sortedRanks) {
      const group = [...nodesByLayer.get(rank)].sort((a, b) => {
        const pkgCmp = a.packageName.localeCompare(b.packageName);
        return pkgCmp !== 0 ? pkgCmp : a.symbolName.localeCompare(b.symbolName);
      });

      const cols = Math.min(maxCols, Math.max(1, group.length));
      const rows = Math.ceil(group.length / cols);
      const groupW = cols * NODE_W + (cols - 1) * INNER_GAP_X + 56;
      const groupH = rows * NODE_H + (rows - 1) * INNER_GAP_Y + 68;

      flowNodes.push({
        id: `group-layer-${rank}`,
        type: 'packageGroup',
        position: { x: 24, y: currentY - 40 },
        selectable: false,
        draggable: false,
        focusable: false,
        connectable: false,
        zIndex: -10,
        style: { width: groupW, height: groupH, pointerEvents: 'none', zIndex: -10 },
        data: {
          title: LAYER_LABELS[rank] || `Layer ${rank}`,
          count: group.length,
        },
      });

      group.forEach((record, idx) => {
        const col = idx % cols;
        const row = Math.floor(idx / cols);
        flowNodes.push({
          id: record.id,
          type: 'architectureNode',
          position: {
            x: 52 + col * (NODE_W + INNER_GAP_X),
            y: currentY + 12 + row * (NODE_H + INNER_GAP_Y),
          },
          data: record,
        });
      });

      currentY += groupH + 46;
    }

    return flowNodes;
  }

  // Package-clustered balanced 2D grid layout (prevents vertical column compression on 100+ nodes)
  const nodesByPackage = new Map();
  for (const record of nodeRecords) {
    const pkg = record.packageName || '(default)';
    if (!nodesByPackage.has(pkg)) {
      nodesByPackage.set(pkg, []);
    }
    nodesByPackage.get(pkg).push(record);
  }

  const packages = Array.from(nodesByPackage.entries())
    .map(([pkgName, items]) => {
      const sorted = [...items].sort((a, b) => {
        if (a.layerRank !== b.layerRank) return a.layerRank - b.layerRank;
        return a.symbolName.localeCompare(b.symbolName);
      });
      const minRank = Math.min(...sorted.map((s) => s.layerRank));
      const cols = Math.min(4, Math.max(1, Math.ceil(Math.sqrt(sorted.length * 1.35))));
      const rows = Math.ceil(sorted.length / cols);
      const padX = 24;
      const padTop = 48;
      const padBottom = 22;
      const width = cols * NODE_W + (cols - 1) * INNER_GAP_X + padX * 2;
      const height = rows * NODE_H + (rows - 1) * INNER_GAP_Y + padTop + padBottom;
      return { pkgName, items: sorted, minRank, cols, width, height, padX, padTop };
    })
    .sort((a, b) => {
      if (a.minRank !== b.minRank) return a.minRank - b.minRank;
      return a.pkgName.localeCompare(b.pkgName);
    });

  // Pack package clusters across a wide 2D shelf layout
  const targetCanvasWidth = Math.max(
    1700,
    Math.min(4400, Math.ceil(Math.sqrt(nodeRecords.length) * 380))
  );
  const CLUSTER_GAP_X = 64;
  const CLUSTER_GAP_Y = 58;

  let cursorX = 32;
  let cursorY = 32;
  let rowMaxHeight = 0;
  const flowNodes = [];

  for (const cluster of packages) {
    if (cursorX > 32 && cursorX + cluster.width > targetCanvasWidth) {
      cursorX = 32;
      cursorY += rowMaxHeight + CLUSTER_GAP_Y;
      rowMaxHeight = 0;
    }

    flowNodes.push({
      id: `group-pkg-${cluster.pkgName}`,
      type: 'packageGroup',
      position: { x: cursorX, y: cursorY },
      selectable: false,
      draggable: false,
      focusable: false,
      connectable: false,
      zIndex: -10,
      style: { width: cluster.width, height: cluster.height, pointerEvents: 'none', zIndex: -10 },
      data: {
        title: cluster.pkgName,
        count: cluster.items.length,
      },
    });

    cluster.items.forEach((record, idx) => {
      const col = idx % cluster.cols;
      const row = Math.floor(idx / cluster.cols);
      flowNodes.push({
        id: record.id,
        type: 'architectureNode',
        position: {
          x: cursorX + cluster.padX + col * (NODE_W + INNER_GAP_X),
          y: cursorY + cluster.padTop + row * (NODE_H + INNER_GAP_Y),
        },
        data: record,
      });
    });

    cursorX += cluster.width + CLUSTER_GAP_X;
    rowMaxHeight = Math.max(rowMaxHeight, cluster.height);
  }

  return flowNodes;
}

/**
 * Transforms analysis symbols, files, and relationships into
 * deduplicated architecture records, member outlines, and edges.
 */
export function buildArchitectureGraph({ symbols = [], relationships = [], analyzedFiles = [] }) {
  const fileById = new Map(analyzedFiles.map((f) => [f.id, f]));

  const typeSymbols = symbols.filter((s) => GRAPH_NODE_TYPES.includes(s.symbolType));
  const nodeMap = new Map();
  const fqnToNodeId = new Map();
  const simpleNameCounts = new Map();
  const simpleNameToNodeId = new Map();
  const nodeByFileAndName = new Map();

  for (const sym of typeSymbols) {
    const key = sym.qualifiedName || sym.id;
    if (nodeMap.has(key)) continue;

    const packageName = derivePackageName(sym, fileById);
    const nodeId = sym.id || key;

    const nodeRecord = {
      id: nodeId,
      symbolName: sym.symbolName,
      qualifiedName: sym.qualifiedName || sym.symbolName,
      symbolType: sym.symbolType,
      packageName,
      filePath: sym.filePath,
      modifiers: sym.modifiers || '',
      annotations: sym.annotations || '',
      springAnnotations: sym.springAnnotations || '',
      parentSymbolName: sym.parentSymbolName || null,
      startLine: sym.startLine,
      endLine: sym.endLine,
      layerRank: classifyLayerRank(sym),
      methods: [],
      fields: [],
    };

    nodeMap.set(key, nodeRecord);
    if (sym.qualifiedName) {
      fqnToNodeId.set(sym.qualifiedName, nodeId);
    }
    if (sym.filePath && sym.symbolName) {
      nodeByFileAndName.set(`${sym.filePath}::${sym.symbolName}`, nodeRecord);
    }
    const count = (simpleNameCounts.get(sym.symbolName) || 0) + 1;
    simpleNameCounts.set(sym.symbolName, count);
    if (count === 1) {
      simpleNameToNodeId.set(sym.symbolName, nodeId);
    } else {
      simpleNameToNodeId.delete(sym.symbolName);
    }
  }

  // Attach METHODS, CONSTRUCTORS, and FIELDS to their parent type node
  const nodeById = new Map(Array.from(nodeMap.values()).map((r) => [r.id, r]));
  for (const sym of symbols) {
    if (GRAPH_NODE_TYPES.includes(sym.symbolType)) continue;
    let parentRecord = sym.parentSymbolId ? nodeById.get(sym.parentSymbolId) : null;
    if (!parentRecord && sym.filePath && sym.parentSymbolName) {
      parentRecord = nodeByFileAndName.get(`${sym.filePath}::${sym.parentSymbolName}`);
    }
    if (!parentRecord) continue;

    if (sym.symbolType === 'FIELD') {
      parentRecord.fields.push(sym);
    } else if (sym.symbolType === 'METHOD' || sym.symbolType === 'CONSTRUCTOR') {
      parentRecord.methods.push(sym);
    }
  }

  const nodeRecords = Array.from(nodeMap.values());
  const positionedNodes = layoutArchitectureNodes(nodeRecords, 'package');

  // Map edges and track raw outgoing/incoming dependency metadata for DetailsPanel
  const edgeKeys = new Set();
  const edges = [];
  const outgoingByNodeId = new Map();
  const incomingByNodeId = new Map();

  for (const rel of relationships) {
    const sourceId = fqnToNodeId.get(rel.sourceSymbol) || simpleNameToNodeId.get(rel.sourceSymbol);
    if (!sourceId) continue;

    const rawTypeTarget = normalizeTargetTypeName(rel.targetQualifiedName || rel.targetName);
    const targetId =
      fqnToNodeId.get(rawTypeTarget) ||
      simpleNameToNodeId.get(normalizeTargetTypeName(rel.targetName));

    if (!outgoingByNodeId.has(sourceId)) outgoingByNodeId.set(sourceId, []);
    outgoingByNodeId.get(sourceId).push({
      id: rel.id,
      relationshipType: rel.relationshipType,
      targetName: rel.targetName,
      targetQualifiedName: rel.targetQualifiedName,
      resolutionStatus: rel.resolutionStatus,
      targetNodeId: targetId && targetId !== sourceId ? targetId : null,
    });

    if (!targetId || targetId === sourceId) {
      continue;
    }

    if (!incomingByNodeId.has(targetId)) incomingByNodeId.set(targetId, []);
    const sourceNode = nodeById.get(sourceId);
    incomingByNodeId.get(targetId).push({
      id: rel.id,
      relationshipType: rel.relationshipType,
      sourceNodeId: sourceId,
      sourceLabel: sourceNode?.symbolName || rel.sourceSymbol,
      sourceQualifiedName: rel.sourceSymbol,
    });

    const dedupeKey = `${sourceId}::${targetId}::${rel.relationshipType}`;
    if (edgeKeys.has(dedupeKey)) continue;
    edgeKeys.add(dedupeKey);

    const meta = RELATIONSHIP_TYPE_META[rel.relationshipType] || {
      edgeLabel: rel.relationshipType.toLowerCase(),
      color: '#64748B',
    };

    edges.push({
      id: `edge-${sourceId}-${targetId}-${rel.relationshipType}`,
      source: sourceId,
      target: targetId,
      type: 'smoothstep',
      label: meta.edgeLabel,
      data: {
        relationshipType: rel.relationshipType,
        resolutionStatus: rel.resolutionStatus,
        color: meta.color,
        dashArray: meta.dashArray,
      },
      style: {
        stroke: meta.color,
        strokeWidth: 1.5,
        strokeDasharray: meta.dashArray,
      },
      labelStyle: {
        fill: '#E2E8F0',
        fontSize: 10,
        fontFamily: 'JetBrains Mono, monospace',
      },
      labelBgStyle: {
        fill: '#090E1A',
        fillOpacity: 0.92,
      },
      labelBgPadding: [5, 2],
      labelBgBorderRadius: 4,
    });
  }

  return {
    nodeRecords,
    nodes: positionedNodes,
    edges,
    outgoingByNodeId,
    incomingByNodeId,
  };
}
