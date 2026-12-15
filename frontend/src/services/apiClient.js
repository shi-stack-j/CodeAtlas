import axios from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || '';

/**
 * Shared Axios client configured for CODEATLAS AI backend integration
 * with credentialed refresh cookies and single-flight access-token refresh.
 */
const apiClient = axios.create({
  baseURL,
  timeout: 15000,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
});

let authHandlers = {
  getAccessToken: () => null,
  refreshAccessToken: async () => null,
  onAuthFailure: () => {},
};

let activeRefreshPromise = null;

export function configureApiAuth(handlers) {
  authHandlers = { ...authHandlers, ...handlers };
}

/**
 * Credentialed fetch helper sharing apiClient's baseURL, memory access token,
 * and single-flight 401 refresh behavior (for SSE streaming endpoints).
 */
export async function fetchWithApiAuth(path, options = {}) {
  const buildUrl = () => `${baseURL}${path}`;
  const performFetch = (token) => {
    const headers = {
      ...(options.headers || {}),
    };
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }
    return fetch(buildUrl(), {
      ...options,
      headers,
      credentials: 'include',
    });
  };

  let response = await performFetch(authHandlers.getAccessToken());
  if (response.status !== 401) {
    return response;
  }

  if (!activeRefreshPromise) {
    activeRefreshPromise = authHandlers
      .refreshAccessToken()
      .finally(() => {
        activeRefreshPromise = null;
      });
  }

  const nextToken = await activeRefreshPromise;
  if (!nextToken) {
    authHandlers.onAuthFailure();
    return response;
  }

  return performFetch(nextToken);
}

apiClient.interceptors.request.use(
  (config) => {
    if (!config._skipAuth) {
      const token = authHandlers.getAccessToken();
      if (token) {
        config.headers = config.headers || {};
        config.headers.Authorization = `Bearer ${token}`;
      }
    }
    return config;
  },
  (error) => Promise.reject(error)
);

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const status = error.response?.status;

    if (
      status !== 401 ||
      !originalRequest ||
      originalRequest._retry ||
      originalRequest._skipAuthRefresh
    ) {
      return Promise.reject(error);
    }

    originalRequest._retry = true;

    try {
      if (!activeRefreshPromise) {
        activeRefreshPromise = authHandlers
          .refreshAccessToken()
          .finally(() => {
            activeRefreshPromise = null;
          });
      }

      const nextAccessToken = await activeRefreshPromise;
      if (!nextAccessToken) {
        authHandlers.onAuthFailure();
        return Promise.reject(error);
      }

      originalRequest.headers = originalRequest.headers || {};
      originalRequest.headers.Authorization = `Bearer ${nextAccessToken}`;
      return apiClient(originalRequest);
    } catch (refreshError) {
      authHandlers.onAuthFailure();
      return Promise.reject(refreshError);
    }
  }
);

export default apiClient;
