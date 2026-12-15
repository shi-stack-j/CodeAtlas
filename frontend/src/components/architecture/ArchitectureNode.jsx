import { memo } from 'react';
import { Handle, Position } from '@xyflow/react';
import { AtSign, Box, Database, ListOrdered, Shapes } from 'lucide-react';
import { NODE_TYPE_META } from '../../utils/architectureGraphMapper';

const TYPE_ICONS = {
  CLASS: Box,
  INTERFACE: Shapes,
  ENUM: ListOrdered,
  RECORD: Database,
  ANNOTATION_TYPE: AtSign,
};

function ArchitectureNode({ data, selected }) {
  const meta = NODE_TYPE_META[data.symbolType] || NODE_TYPE_META.CLASS;
  const Icon = TYPE_ICONS[data.symbolType] || Box;
  const isHighlighted = Boolean(data._highlighted);
  const isDimmed = Boolean(data._dimmed);

  const memberParts = [];
  if (data.methods?.length) memberParts.push(`${data.methods.length}m`);
  if (data.fields?.length) memberParts.push(`${data.fields.length}f`);

  return (
    <div
      className={`relative w-[236px] overflow-hidden rounded-xl border bg-atlas-surface/95 transition-all duration-150 ${
        selected
          ? 'border-cyan-500 shadow-panel ring-2 ring-cyan-500/35'
          : isHighlighted
            ? 'border-violet-500/80 shadow-panel ring-1 ring-violet-500/30'
            : 'border-atlas-border shadow-sm hover:border-cyan-500/50'
      } ${isDimmed ? 'opacity-25' : 'opacity-100'}`}
    >
      {/* Crisp left category accent stripe */}
      <div className={`absolute inset-y-0 left-0 w-1 ${meta.stripeClass}`} aria-hidden="true" />

      <Handle
        type="target"
        position={Position.Top}
        className="!h-2 !w-2 !border-atlas-bg !bg-cyan-500"
      />

      <div className="py-2.5 pl-3.5 pr-3">
        <div className="flex items-center justify-between gap-2">
          <span
            className={`inline-flex items-center gap-1 rounded border px-1.5 py-0.5 font-mono text-[9.5px] font-semibold uppercase tracking-wider ${meta.badgeClass}`}
          >
            <Icon className="h-2.5 w-2.5" />
            {meta.shortLabel}
          </span>

          {data.springAnnotations ? (
            <span className="max-w-[105px] truncate rounded border border-atlas-border bg-atlas-bg px-1.5 py-0.5 font-mono text-[9.5px] text-atlas-muted">
              {data.springAnnotations.split(',')[0].trim()}
            </span>
          ) : memberParts.length > 0 ? (
            <span className="font-mono text-[9.5px] text-atlas-dim">
              {memberParts.join(' · ')}
            </span>
          ) : null}
        </div>

        <p
          className="mt-2 truncate font-display text-[13px] font-semibold text-atlas-text"
          title={data.qualifiedName}
        >
          {data.symbolName}
        </p>

        <p
          className="mt-0.5 truncate font-mono text-[10px] text-atlas-dim"
          title={data.packageName}
        >
          {data.packageName}
        </p>
      </div>

      <Handle
        type="source"
        position={Position.Bottom}
        className="!h-2 !w-2 !border-atlas-bg !bg-violet-500"
      />
    </div>
  );
}

export const PackageGroupNode = memo(function PackageGroupNode({ data }) {
  return (
    <div className="h-full w-full rounded-2xl border border-atlas-border-subtle bg-atlas-panel/35">
      <div className="flex items-center justify-between gap-2 border-b border-atlas-border-subtle px-3.5 py-2">
        <span className="truncate font-mono text-[11px] font-semibold text-atlas-muted">
          {data.title}
        </span>
        <span className="shrink-0 rounded bg-atlas-bg/80 px-1.5 py-0.5 font-mono text-[10px] text-atlas-dim">
          {data.count}
        </span>
      </div>
    </div>
  );
});

export default memo(ArchitectureNode);
