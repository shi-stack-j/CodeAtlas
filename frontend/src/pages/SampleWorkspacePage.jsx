import { useState } from 'react';
import { Bot, Code2, Columns2, FolderTree, Network } from 'lucide-react';
import { WorkspaceProvider, useWorkspace } from '../context/WorkspaceContext';
import WorkspaceHeader from '../components/workspace/WorkspaceHeader';
import FileExplorerPanel from '../components/workspace/FileExplorerPanel';
import ArchitectureGraphPanel from '../components/workspace/ArchitectureGraphPanel';
import CodePreviewPanel from '../components/workspace/CodePreviewPanel';
import AiAssistantPanel from '../components/workspace/AiAssistantPanel';
import Button from '../components/common/Button';
import { PageTransition } from '../components/common/MotionPrimitives';

const MOBILE_TABS = [
  { id: 'architecture', label: 'Architecture', icon: Network },
  { id: 'files', label: 'Files', icon: FolderTree },
  { id: 'code', label: 'Code', icon: Code2 },
  { id: 'ai', label: 'AI Insights', icon: Bot },
];

const DESKTOP_MODES = [
  { id: 'split', label: 'Split', icon: Columns2 },
  { id: 'architecture', label: 'Architecture', icon: Network },
  { id: 'code', label: 'Code', icon: Code2 },
];

function SampleWorkspaceContent() {
  const { workspace, loading, error } = useWorkspace();
  const [mobilePanel, setMobilePanel] = useState('architecture');
  const [centerMode, setCenterMode] = useState('split');

  if (loading) {
    return (
      <div className="mx-auto max-w-4xl px-4 py-24 text-center">
        <div className="mx-auto h-7 w-7 animate-spin rounded-full border-2 border-atlas-border border-t-cyan-400" />
        <p className="mt-4 text-sm text-atlas-muted">Loading sample workspace...</p>
      </div>
    );
  }

  if (error || !workspace) {
    return (
      <div className="mx-auto max-w-md px-4 py-24 text-center">
        <div className="atlas-glass rounded-2xl p-8">
          <p className="font-display text-base font-semibold text-atlas-text">
            Unable to load sample workspace
          </p>
          <p className="mt-2 text-sm text-atlas-muted">
            {error || 'Sample data was unavailable.'}
          </p>
          <div className="mt-6">
            <Button to="/" variant="secondary">
              Return Home
            </Button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <PageTransition className="flex min-h-[calc(100vh-4rem)] flex-col bg-atlas-bg">
      <WorkspaceHeader repository={workspace.repository} />

      {/* Mobile / Tablet Panel Switcher */}
      <div className="border-b border-atlas-border bg-atlas-surface px-4 py-2.5 lg:hidden">
        <div className="grid grid-cols-4 gap-1.5">
          {MOBILE_TABS.map((tab) => {
            const Icon = tab.icon;
            const active = mobilePanel === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setMobilePanel(tab.id)}
                className={`flex items-center justify-center gap-1.5 rounded-lg px-2 py-2 text-xs font-medium transition-all ${
                  active
                    ? 'atlas-solid-cta bg-gradient-to-r from-cyan-500 to-blue-600 text-white shadow-subtle'
                    : 'border border-atlas-border bg-atlas-bg text-atlas-muted hover:text-atlas-text'
                }`}
              >
                <Icon className="h-3.5 w-3.5 shrink-0" />
                <span className="truncate">{tab.label}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Mobile Single-Panel View */}
      <div className="flex-1 lg:hidden">
        {mobilePanel === 'files' && (
          <div className="h-[72vh]">
            <FileExplorerPanel onFileChosen={() => setMobilePanel('code')} />
          </div>
        )}
        {mobilePanel === 'architecture' && (
          <div className="min-h-[72vh]">
            <ArchitectureGraphPanel onInspectCode={() => setMobilePanel('code')} />
          </div>
        )}
        {mobilePanel === 'code' && (
          <div className="h-[72vh]">
            <CodePreviewPanel />
          </div>
        )}
        {mobilePanel === 'ai' && (
          <div className="h-[72vh]">
            <AiAssistantPanel onSelectCitation={() => setMobilePanel('code')} />
          </div>
        )}
      </div>

      {/* Desktop Multi-Pane Workspace */}
      <div className="hidden flex-1 lg:grid lg:grid-cols-12 lg:divide-x lg:divide-atlas-border-subtle">
        <div className="lg:col-span-3 xl:col-span-2">
          <div className="h-[calc(100vh-10.25rem)]">
            <FileExplorerPanel />
          </div>
        </div>

        <div className="flex h-[calc(100vh-10.25rem)] flex-col lg:col-span-6 xl:col-span-7">
          <div className="flex items-center justify-between border-b border-atlas-border-subtle bg-atlas-surface/90 px-4 py-2">
            <span className="font-mono text-[11px] uppercase tracking-wider text-atlas-muted">
              Sample Workspace · Order Management System
            </span>
            <div className="inline-flex gap-1 rounded-lg border border-atlas-border bg-atlas-bg p-0.5 text-xs">
              {DESKTOP_MODES.map((mode) => {
                const Icon = mode.icon;
                const active = centerMode === mode.id;
                return (
                  <button
                    key={mode.id}
                    type="button"
                    onClick={() => setCenterMode(mode.id)}
                    className={`inline-flex items-center gap-1.5 rounded-md px-2.5 py-1 text-[11px] font-medium transition-colors ${
                      active
                        ? 'bg-atlas-elevated text-atlas-text ring-1 ring-cyan-500/35'
                        : 'text-atlas-muted hover:text-atlas-text'
                    }`}
                  >
                    <Icon className="h-3 w-3" />
                    <span>{mode.label}</span>
                  </button>
                );
              })}
            </div>
          </div>

          {centerMode === 'split' && (
            <div className="grid flex-1 grid-rows-2 divide-y divide-atlas-border-subtle overflow-hidden">
              <div className="overflow-hidden">
                <ArchitectureGraphPanel onInspectCode={() => setCenterMode('code')} />
              </div>
              <div className="overflow-hidden">
                <CodePreviewPanel />
              </div>
            </div>
          )}

          {centerMode === 'architecture' && (
            <div className="flex-1 overflow-hidden">
              <ArchitectureGraphPanel onInspectCode={() => setCenterMode('code')} />
            </div>
          )}

          {centerMode === 'code' && (
            <div className="flex-1 overflow-hidden">
              <CodePreviewPanel />
            </div>
          )}
        </div>

        <div className="lg:col-span-3">
          <div className="h-[calc(100vh-10.25rem)]">
            <AiAssistantPanel />
          </div>
        </div>
      </div>
    </PageTransition>
  );
}

export default function SampleWorkspacePage() {
  return (
    <WorkspaceProvider>
      <SampleWorkspaceContent />
    </WorkspaceProvider>
  );
}
