import apiClient from './apiClient';

/**
 * Fetches backend liveness status from GET /api/v1/health.
 */
export async function fetchBackendHealth(signal) {
  const response = await apiClient.get('/api/v1/health', { signal });
  return response.data;
}
