import { useWorkspace } from '../../context/WorkspaceContext';
import CodeViewer from '../common/CodeViewer';

export default function CodePreviewPanel() {
  const { selectedFile } = useWorkspace();

  return (
    <div className="flex h-full flex-col bg-atlas-bg">
      {selectedFile?.summary && (
        <div className="border-b border-atlas-border-subtle bg-atlas-surface/90 px-4 py-2 text-xs text-atlas-muted">
          <span className="font-mono text-[11px] font-medium text-cyan-600 dark:text-cyan-400">
            {selectedFile.layer || 'Source'}:
          </span>{' '}
          {selectedFile.summary}
        </div>
      )}
      <div className="min-h-0 flex-1">
        <CodeViewer
          filePath={selectedFile?.path}
          language="Java"
          extension="java"
          content={selectedFile?.code ?? null}
          emptyTitle="No sample file selected"
          emptyDescription="Select a file from the Explorer or click a node in Architecture to inspect its Java source."
        />
      </div>
    </div>
  );
}
