import apiClient from './apiClient';

export async function startRepositoryAnalysis(repositoryId) {
  const response = await apiClient.post(`/api/v1/repositories/${repositoryId}/analyze`);
  return response.data;
}

export async function getLatestRepositoryAnalysis(repositoryId, { signal } = {}) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}/analysis`, { signal });
  return response.data;
}

export async function listAnalyzedJavaFiles(
  repositoryId,
  analysisId,
  { page = 0, size = 25, signal } = {}
) {
  const response = await apiClient.get(
    `/api/v1/repositories/${repositoryId}/analysis/${analysisId}/files`,
    { params: { page, size }, signal }
  );
  return response.data;
}

export async function listCodeSymbols(
  repositoryId,
  analysisId,
  { symbolType = '', query = '', page = 0, size = 30, signal } = {}
) {
  const params = { page, size };
  if (symbolType) params.symbolType = symbolType;
  if (query) params.query = query;

  const response = await apiClient.get(
    `/api/v1/repositories/${repositoryId}/analysis/${analysisId}/symbols`,
    { params, signal }
  );
  return response.data;
}

export async function listCodeRelationships(
  repositoryId,
  analysisId,
  { page = 0, size = 30, signal } = {}
) {
  const response = await apiClient.get(
    `/api/v1/repositories/${repositoryId}/analysis/${analysisId}/relationships`,
    { params: { page, size }, signal }
  );
  return response.data;
}

const ARCH_SYMBOL_TYPES = ['CLASS', 'INTERFACE', 'ENUM', 'RECORD', 'ANNOTATION_TYPE'];

/**
 * Loads type symbols, relationships, and file package metadata from the paginated
 * analysis endpoints for Architecture Explorer rendering, fetching remaining pages concurrently.
 */
export async function fetchArchitectureGraphData(repositoryId, analysisId, { signal } = {}) {
  const fetchAllPages = async (fetcher, maxPages = 6) => {
    const firstPage = await fetcher(0);
    const items = firstPage?.content?.length ? [...firstPage.content] : [];
    const totalPages = Math.min(firstPage?.totalPages || 1, maxPages);
    if (!firstPage?.hasNext || totalPages <= 1) {
      return items;
    }

    const remainingIndices = [];
    for (let page = 1; page < totalPages; page += 1) {
      remainingIndices.push(page);
    }
    const restPages = await Promise.all(remainingIndices.map((page) => fetcher(page)));
    for (const res of restPages) {
      if (res?.content?.length) {
        items.push(...res.content);
      }
    }
    return items;
  };

  const [symbolGroups, relationships, analyzedFiles] = await Promise.all([
    Promise.all(
      ARCH_SYMBOL_TYPES.map((symbolType) =>
        fetchAllPages(
          (page) => listCodeSymbols(repositoryId, analysisId, { symbolType, page, size: 100, signal }),
          4
        )
      )
    ),
    fetchAllPages(
      (page) => listCodeRelationships(repositoryId, analysisId, { page, size: 100, signal }),
      8
    ),
    fetchAllPages(
      (page) => listAnalyzedJavaFiles(repositoryId, analysisId, { page, size: 100, signal }),
      4
    ),
  ]);

  return {
    symbols: symbolGroups.flat(),
    relationships,
    analyzedFiles,
  };
}
