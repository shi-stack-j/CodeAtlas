import { useEffect, useState } from 'react';
import { Braces, Code2, FolderTree, PanelLeftClose, PanelLeftOpen, PanelRightClose, PanelRightOpen } from 'lucide-react';
import CodeViewer from '../common/CodeViewer';
import FileTreeSidebar from './FileTreeSidebar';
import SymbolInspectorPanel from './SymbolInspectorPanel';
import { listCodeRelationships, listCodeSymbols } from '../../services/analysisService';

export default function CodeExplorer({
  repositoryId,
  repositoryStatus,
  repositorySyncError,
  files = [],
  loadingFiles,
  filesError,
  selectedFile,
  selectedFileDetail,
  loadingFileDetail,
  fileDetailError,
  highlightLine,
  highlightEndLine,
  selectedSymbol,
  analysis,
  onSelectFile,
  onSelectSymbol,
  onNavigateToDependency,
  cameFromArchitecture,
  onBackToArchitecture,
}) {
  const [leftOpen, setLeftOpen] = useState(true);
  const [rightOpen, setRightOpen] = useState(true);
  const [mobileTab, setMobileTab] = useState('code');

  const [fileSymbols, setFileSymbols] = useState([]);
  const [loadingFileSymbols, setLoadingFileSymbols] = useState(false);
  const [relationships, setRelationships] = useState([]);

  const hasCompletedAnalysis =
    analysis &&
    (analysis.status === 'COMPLETED' || analysis.status === 'COMPLETED_WITH_ERRORS');

  // Load symbols for the currently open file lazily using server-side search
  useEffect(() => {
    if (!hasCompletedAnalysis || !analysis?.id || !selectedFile?.filePath) {
      setFileSymbols([]);
      return;
    }

    const controller = new AbortController();
    const { signal } = controller;
    const baseName = selectedFile.fileName?.replace(/\.java$/i, '') || '';

    async function loadOutline() {
      try {
        setLoadingFileSymbols(true);
        const res = await listCodeSymbols(repositoryId, analysis.id, {
          query: baseName,
          page: 0,
          size: 100,
          signal,
        });
        if (signal.aborted) return;
        const matched = (res?.content || []).filter(
          (sym) => sym.filePath === selectedFile.filePath
        );
        setFileSymbols(matched);
      } catch {
        if (!signal.aborted) setFileSymbols([]);
      } finally {
        if (!signal.aborted) setLoadingFileSymbols(false);
      }
    }

    loadOutline();
    return () => {
      controller.abort();
    };
  }, [repositoryId, analysis?.id, hasCompletedAnalysis, selectedFile?.filePath, selectedFile?.fileName]);

  // Load relationships for the active analysis run concurrently once (bounded) for dependency navigation
  useEffect(() => {
    if (!hasCompletedAnalysis || !analysis?.id) {
      setRelationships([]);
      return undefined;
    }

    const controller = new AbortController();
    const { signal } = controller;
    async function loadRels() {
      try {
        const firstPage = await listCodeRelationships(repositoryId, analysis.id, {
          page: 0,
          size: 100,
          signal,
        });
        if (signal.aborted) return;
        const items = firstPage?.content?.length ? [...firstPage.content] : [];
        const totalPages = Math.min(firstPage?.totalPages || 1, 5);
        if (firstPage?.hasNext && totalPages > 1) {
          const restIndices = [];
          for (let page = 1; page < totalPages; page += 1) {
            restIndices.push(page);
          }
          const restPages = await Promise.all(
            restIndices.map((page) =>
              listCodeRelationships(repositoryId, analysis.id, { page, size: 100, signal })
            )
          );
          if (signal.aborted) return;
          for (const res of restPages) {
            if (res?.content?.length) items.push(...res.content);
          }
        }
        if (!signal.aborted) setRelationships(items);
      } catch {
        if (!signal.aborted) setRelationships([]);
      }
    }

    loadRels();
    return () => {
      controller.abort();
    };
  }, [repositoryId, analysis?.id, hasCompletedAnalysis]);

  if (repositoryStatus === 'PROCESSING') {
    return (
      <div className="flex min-h-[55vh] flex-col items-center justify-center p-8 text-center">
        <div className="h-6 w-6 animate-spin rounded-full border-2 border-slate-700 border-t-blue-400" />
        <p className="mt-3 text-sm text-slate-300">
          Repository is currently synchronizing from GitHub...
        </p>
        <p className="mt-1 text-xs text-slate-500">
          The Code Explorer will populate automatically once file indexing completes.
        </p>
      </div>
    );
  }

  if (repositoryStatus === 'FAILED') {
    return (
      <div className="flex min-h-[55vh] flex-col items-center justify-center p-8 text-center">
        <p className="text-sm font-medium text-red-200">Repository synchronization failed</p>
        <p className="mt-1 max-w-md text-xs text-slate-400">
          {repositorySyncError || 'Unable to load repository files.'}
        </p>
      </div>
    );
  }

  const handleMobileFileSelect = (file) => {
    onSelectFile(file);
    setMobileTab('code');
  };

  const handleMobileSymbolSelect = (sym) => {
    onSelectSymbol(sym);
    setMobileTab('code');
  };

  return (
    <div className="flex min-h-0 flex-1 flex-col overflow-hidden">
      {/* Desktop Workspace Panel Toggles */}
      <div className="hidden shrink-0 items-center justify-between border-b border-atlas-border-subtle bg-atlas-panel px-4 py-1.5 lg:flex">
        <button
          type="button"
          onClick={() => setLeftOpen((prev) => !prev)}
          className="inline-flex items-center gap-1.5 rounded px-2 py-0.5 text-[11px] text-atlas-muted transition-colors hover:bg-atlas-elevated hover:text-atlas-text"
        >
          {leftOpen ? (
            <PanelLeftClose className="h-3.5 w-3.5" />
          ) : (
            <PanelLeftOpen className="h-3.5 w-3.5" />
          )}
          <span>{leftOpen ? 'Hide Explorer' : 'Show Explorer'}</span>
        </button>

        <span className="font-mono text-[11px] text-atlas-dim">
          Read-Only Integrated Code Explorer
        </span>

        <button
          type="button"
          onClick={() => setRightOpen((prev) => !prev)}
          className="inline-flex items-center gap-1.5 rounded px-2 py-0.5 text-[11px] text-atlas-muted transition-colors hover:bg-atlas-elevated hover:text-atlas-text"
        >
          <span>{rightOpen ? 'Hide Inspector' : 'Show Inspector'}</span>
          {rightOpen ? (
            <PanelRightClose className="h-3.5 w-3.5" />
          ) : (
            <PanelRightOpen className="h-3.5 w-3.5" />
          )}
        </button>
      </div>

      {/* Mobile Tab Switcher */}
      <div className="shrink-0 border-b border-atlas-border bg-atlas-surface px-4 py-2 lg:hidden">
        <div className="grid grid-cols-3 gap-1.5">
          <button
            type="button"
            onClick={() => setMobileTab('files')}
            className={`flex items-center justify-center gap-1.5 rounded-lg px-2 py-2 text-xs font-medium transition-colors ${
              mobileTab === 'files'
                ? 'atlas-solid-cta bg-gradient-to-r from-cyan-500 to-blue-600 text-white'
                : 'border border-atlas-border bg-atlas-bg text-atlas-muted'
            }`}
          >
            <FolderTree className="h-3.5 w-3.5" />
            <span>Files</span>
          </button>
          <button
            type="button"
            onClick={() => setMobileTab('code')}
            className={`flex items-center justify-center gap-1.5 rounded-lg px-2 py-2 text-xs font-medium transition-colors ${
              mobileTab === 'code'
                ? 'atlas-solid-cta bg-gradient-to-r from-cyan-500 to-blue-600 text-white'
                : 'border border-atlas-border bg-atlas-bg text-atlas-muted'
            }`}
          >
            <Code2 className="h-3.5 w-3.5" />
            <span>Code</span>
          </button>
          <button
            type="button"
            onClick={() => setMobileTab('inspector')}
            className={`flex items-center justify-center gap-1.5 rounded-lg px-2 py-2 text-xs font-medium transition-colors ${
              mobileTab === 'inspector'
                ? 'atlas-solid-cta bg-gradient-to-r from-cyan-500 to-blue-600 text-white'
                : 'border border-atlas-border bg-atlas-bg text-atlas-muted'
            }`}
          >
            <Braces className="h-3.5 w-3.5" />
            <span>Inspector</span>
          </button>
        </div>
      </div>

      {/* Responsive 3-Pane IDE Layout — all 3 panes scroll independently */}
      <div className="flex min-h-0 flex-1 flex-col overflow-hidden lg:flex-row lg:divide-x lg:divide-atlas-border-subtle">
        {/* LEFT PANEL */}
        <div
          className={`${
            mobileTab === 'files' ? 'block' : 'hidden'
          } h-[70vh] min-h-0 overflow-hidden lg:h-full lg:w-72 lg:shrink-0 xl:w-80 ${
            leftOpen ? 'lg:block' : 'lg:hidden'
          }`}
        >
          <FileTreeSidebar
            repositoryId={repositoryId}
            files={files}
            loadingFiles={loadingFiles}
            filesError={filesError}
            selectedFile={selectedFile}
            onSelectFile={handleMobileFileSelect}
            analysis={analysis}
            onSelectSymbol={handleMobileSymbolSelect}
          />
        </div>

        {/* CENTER PANEL */}
        <div
          className={`${
            mobileTab === 'code' ? 'block' : 'hidden'
          } h-[72vh] min-h-0 min-w-0 flex-1 overflow-hidden lg:block lg:h-full`}
        >
          <CodeViewer
            filePath={selectedFileDetail?.filePath || selectedFile?.filePath}
            language={selectedFileDetail?.detectedLanguage || selectedFile?.detectedLanguage}
            extension={selectedFileDetail?.fileExtension || selectedFile?.fileExtension}
            fileSize={selectedFileDetail?.fileSize ?? selectedFile?.fileSize}
            content={selectedFileDetail?.fileContent}
            loading={loadingFileDetail}
            error={fileDetailError}
            highlightLine={highlightLine}
            highlightEndLine={highlightEndLine}
            emptyTitle="Select a source file"
            emptyDescription="Choose any file from the hierarchical explorer or select a symbol to inspect highlighted source code."
          />
        </div>

        {/* RIGHT PANEL */}
        <div
          className={`${
            mobileTab === 'inspector' ? 'block' : 'hidden'
          } h-[70vh] min-h-0 overflow-hidden lg:h-full lg:w-72 lg:shrink-0 xl:w-80 ${
            rightOpen ? 'lg:block' : 'lg:hidden'
          }`}
        >
          <SymbolInspectorPanel
            selectedFile={selectedFile}
            selectedSymbol={selectedSymbol}
            fileSymbols={fileSymbols}
            loadingFileSymbols={loadingFileSymbols}
            relationships={relationships}
            onSelectSymbol={onSelectSymbol}
            onNavigateToDependency={onNavigateToDependency}
            cameFromArchitecture={cameFromArchitecture}
            onBackToArchitecture={onBackToArchitecture}
          />
        </div>
      </div>
    </div>
  );
}
