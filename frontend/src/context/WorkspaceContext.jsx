import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { getSampleWorkspace } from '../services/workspaceService';

const WorkspaceContext = createContext(null);

export function WorkspaceProvider({ children }) {
  const [workspace, setWorkspace] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [selectedFilePath, setSelectedFilePath] = useState(
    'src/main/java/com/acme/orders/controller/OrderController.java'
  );
  const [selectedNodeId, setSelectedNodeId] = useState('order-controller');
  const [activeTab, setActiveTab] = useState('split');

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        setLoading(true);
        const data = await getSampleWorkspace();
        if (!active) return;
        setWorkspace(data);
        setError(null);
      } catch (err) {
        if (!active) return;
        setError('Unable to load sample workspace data.');
      } finally {
        if (active) setLoading(false);
      }
    }
    load();
    return () => {
      active = false;
    };
  }, []);

  const selectedFile = useMemo(() => {
    if (!workspace?.files) return null;
    return workspace.files[selectedFilePath] || null;
  }, [workspace, selectedFilePath]);

  const selectFileAndSyncNode = useCallback((filePath) => {
    setSelectedFilePath(filePath);
    if (!workspace?.architecture?.nodes) return;
    const matchedNode = workspace.architecture.nodes.find((n) => n.filePath === filePath);
    if (matchedNode) {
      setSelectedNodeId(matchedNode.id);
    }
  }, [workspace]);

  const selectNodeAndSyncFile = useCallback((nodeId) => {
    setSelectedNodeId(nodeId);
    if (!workspace?.architecture?.nodes) return;
    const node = workspace.architecture.nodes.find((n) => n.id === nodeId);
    if (node?.filePath && workspace.files?.[node.filePath]) {
      setSelectedFilePath(node.filePath);
    }
  }, [workspace]);

  const value = useMemo(
    () => ({
      workspace,
      loading,
      error,
      selectedFilePath,
      selectedFile,
      selectedNodeId,
      activeTab,
      setActiveTab,
      selectFile: selectFileAndSyncNode,
      selectNode: selectNodeAndSyncFile,
    }),
    [
      workspace,
      loading,
      error,
      selectedFilePath,
      selectedFile,
      selectedNodeId,
      activeTab,
      selectFileAndSyncNode,
      selectNodeAndSyncFile,
    ]
  );

  return <WorkspaceContext.Provider value={value}>{children}</WorkspaceContext.Provider>;
}

export function useWorkspace() {
  const ctx = useContext(WorkspaceContext);
  if (!ctx) {
    throw new Error('useWorkspace must be used inside a WorkspaceProvider');
  }
  return ctx;
}
