import { useEffect, useState } from 'react';
import { fetchBackendHealth } from '../services/healthService';

/**
 * Queries the Spring Boot health endpoint without blocking the UI.
 */
export function useBackendHealth() {
  const [state, setState] = useState({
    status: 'checking',
    data: null,
    error: null,
  });

  useEffect(() => {
    const controller = new AbortController();

    async function check() {
      try {
        const data = await fetchBackendHealth(controller.signal);
        setState({ status: 'online', data, error: null });
      } catch (err) {
        if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
        setState({
          status: 'offline',
          data: null,
          error: 'Backend service is not running locally',
        });
      }
    }

    check();
    return () => controller.abort();
  }, []);

  return state;
}
