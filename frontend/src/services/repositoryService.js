import apiClient from './apiClient';

export async function connectRepository(url) {
  const response = await apiClient.post('/api/v1/repositories', { url }, { timeout: 30000 });
  return response.data;
}

export async function listRepositories({ signal } = {}) {
  const response = await apiClient.get('/api/v1/repositories', { signal });
  return response.data;
}

export async function getRepository(repositoryId, { signal } = {}) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}`, { signal });
  return response.data;
}

export async function listRepositoryFiles(repositoryId, { page = 0, size = 50, signal } = {}) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}/files`, {
    params: { page, size },
    signal,
  });
  return response.data;
}

export async function getRepositoryFile(repositoryId, fileId, { signal } = {}) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}/files/${fileId}`, {
    signal,
  });
  return response.data;
}

export async function deleteRepository(repositoryId) {
  const response = await apiClient.delete(`/api/v1/repositories/${repositoryId}`);
  return response.data;
}
