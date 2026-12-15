import apiClient from './apiClient';

export async function connectRepository(url) {
  const response = await apiClient.post('/api/v1/repositories', { url });
  return response.data;
}

export async function listRepositories() {
  const response = await apiClient.get('/api/v1/repositories');
  return response.data;
}

export async function getRepository(repositoryId) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}`);
  return response.data;
}

export async function listRepositoryFiles(repositoryId, { page = 0, size = 50 } = {}) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}/files`, {
    params: { page, size },
  });
  return response.data;
}

export async function getRepositoryFile(repositoryId, fileId) {
  const response = await apiClient.get(`/api/v1/repositories/${repositoryId}/files/${fileId}`);
  return response.data;
}

export async function deleteRepository(repositoryId) {
  const response = await apiClient.delete(`/api/v1/repositories/${repositoryId}`);
  return response.data;
}
