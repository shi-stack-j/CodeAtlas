import apiClient from './apiClient';

export async function listAiProviders() {
  const response = await apiClient.get('/api/v1/ai/providers');
  return response.data;
}

export async function listAiConfigurations() {
  const response = await apiClient.get('/api/v1/ai/configurations');
  return response.data;
}

export async function createAiConfiguration(payload) {
  const response = await apiClient.post('/api/v1/ai/configurations', payload);
  return response.data;
}

export async function updateAiConfiguration(id, payload) {
  const response = await apiClient.put(`/api/v1/ai/configurations/${id}`, payload);
  return response.data;
}

export async function deleteAiConfiguration(id) {
  const response = await apiClient.delete(`/api/v1/ai/configurations/${id}`);
  return response.data;
}

export async function testAiProviderConnection(payload) {
  const response = await apiClient.post('/api/v1/ai/providers/test', payload);
  return response.data;
}
