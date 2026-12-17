import apiClient from './apiClient';

export async function listRepositoryDocuments(repositoryId, { signal } = {}) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}/documents`, { signal });
  return response.data;
}

export async function generateRepositoryDocument(repositoryId, payload) {
  const response = await apiClient.post(
    `/api/v1/repositories/${repositoryId}/documents/generate`,
    payload,
    { timeout: 110000 }
  );
  return response.data;
}

