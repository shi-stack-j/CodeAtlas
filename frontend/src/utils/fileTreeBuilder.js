/**
 * Converts flat repository file summary records into a sorted hierarchical folder/file tree.
 */
export function buildFileTree(files = []) {
  const root = {
    name: '',
    path: '',
    type: 'folder',
    childrenMap: new Map(),
  };

  for (const file of files) {
    const parts = (file.filePath || '').split('/').filter(Boolean);
    if (parts.length === 0) continue;

    let current = root;
    let currentPath = '';

    for (let i = 0; i < parts.length; i++) {
      const part = parts[i];
      currentPath = currentPath ? `${currentPath}/${part}` : part;
      const isFile = i === parts.length - 1;

      if (isFile) {
        current.childrenMap.set(`file:${currentPath}`, {
          type: 'file',
          name: part,
          path: file.filePath,
          file,
        });
      } else {
        const folderKey = `folder:${currentPath}`;
        if (!current.childrenMap.has(folderKey)) {
          current.childrenMap.set(folderKey, {
            type: 'folder',
            name: part,
            path: currentPath,
            childrenMap: new Map(),
          });
        }
        current = current.childrenMap.get(folderKey);
      }
    }
  }

  function finalize(node) {
    if (node.type === 'file') {
      return node;
    }
    const children = Array.from(node.childrenMap.values())
      .map(finalize)
      .sort((a, b) => {
        if (a.type !== b.type) {
          return a.type === 'folder' ? -1 : 1;
        }
        return a.name.localeCompare(b.name);
      });

    return {
      type: 'folder',
      name: node.name,
      path: node.path,
      children,
    };
  }

  return finalize(root).children;
}

/**
 * Filters a hierarchical file tree by file name or full path.
 */
export function filterFileTree(nodes, query) {
  const q = (query || '').trim().toLowerCase();
  if (!q) return nodes;

  return nodes
    .map((node) => {
      if (node.type === 'file') {
        const matches =
          node.name.toLowerCase().includes(q) || node.path.toLowerCase().includes(q);
        return matches ? node : null;
      }
      const filteredChildren = filterFileTree(node.children || [], q);
      if (filteredChildren.length > 0 || node.name.toLowerCase().includes(q)) {
        return { ...node, children: filteredChildren };
      }
      return null;
    })
    .filter(Boolean);
}

/**
 * Collects all folder paths in a tree (used for Expand All).
 */
export function collectAllFolderPaths(nodes, result = new Set()) {
  for (const node of nodes) {
    if (node.type === 'folder') {
      result.add(node.path);
      collectAllFolderPaths(node.children || [], result);
    }
  }
  return result;
}

/**
 * Returns every ancestor folder path for a given file path so the tree can auto-reveal it.
 */
export function getAncestorFolderPaths(filePath) {
  if (!filePath) return [];
  const parts = filePath.split('/').filter(Boolean);
  const paths = [];
  let acc = '';
  for (let i = 0; i < parts.length - 1; i++) {
    acc = acc ? `${acc}/${parts[i]}` : parts[i];
    paths.push(acc);
  }
  return paths;
}
