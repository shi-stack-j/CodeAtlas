import apiClient from './apiClient';

export async function startRepositoryAnalysis(repositoryId) {
  const response = await apiClient.post(`/api/v1/repositories/${repositoryId}/analyze`);
  return response.data;
}

export async function getLatestRepositoryAnalysis(repositoryId) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}/analysis`);
  return response.data;
}

export async function listAnalyzedJavaFiles(repositoryId, analysisId, { page = 0, size = 25 } = {}) {
  const response = await apiClient.get(
    `/api/v1/repositories/${repositoryId}/analysis/${analysisId}/files`,
    { params: { page, size } }
  );
  return response.data;
}

export async function listCodeSymbols(
  repositoryId,
  analysisId,
  { symbolType = '', query = '', page = 0, size = 30 } = {}
) {
  const params = { page, size };
  if (symbolType) params.symbolType = symbolType;
  if (query) params.query = query;

  const response = await apiClient.get(
    `/api/v1/repositories/${repositoryId}/analysis/${analysisId}/symbols`,
    { params }
  );
  return response.data;
}

export async function listCodeRelationships(
  repositoryId,
  analysisId,
  { page = 0, size = 30 } = {}
) {
  const response = await apiClient.get(
    `/api/v1/repositories/${repositoryId}/analysis/${analysisId}/relationships`,
    { params: { page, size } }
  );
  return response.data;
}

const ARCH_SYMBOL_TYPES = ['CLASS', 'INTERFACE', 'ENUM', 'RECORD', 'ANNOTATION_TYPE'];

/**
 * Loads type symbols, relationships, and file package metadata from the paginated
 * analysis endpoints for Architecture Explorer rendering.
 */
export async function fetchArchitectureGraphData(repositoryId, analysisId) {
  const fetchAllPages = async (fetcher, maxPages = 6) => {
    const items = [];
    let page = 0;
    let hasNext = true;
    while (hasNext && page < maxPages) {
      const res = await fetcher(page);
      if (res?.content?.length) {
        items.push(...res.content);
      }
      hasNext = Boolean(res?.hasNext);
      page += 1;
    }
    return items;
  };

  const [symbolGroups, relationships, analyzedFiles] = await Promise.all([
    Promise.all(
      ARCH_SYMBOL_TYPES.map((symbolType) =>
        fetchAllPages(
          (page) => listCodeSymbols(repositoryId, analysisId, { symbolType, page, size: 100 }),
          4
        )
      )
    ),
    fetchAllPages(
      (page) => listCodeRelationships(repositoryId, analysisId, { page, size: 100 }),
      8
    ),
    fetchAllPages(
      (page) => listAnalyzedJavaFiles(repositoryId, analysisId, { page, size: 100 }),
      4
    ),
  ]);

  return {
    symbols: symbolGroups.flat(),
    relationships,
    analyzedFiles,
  };
}
