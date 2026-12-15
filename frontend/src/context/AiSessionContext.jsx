import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useAuth } from '../hooks/useAuth';

const AiSessionContext = createContext(null);

/**
 * Holds session-only AI provider API keys strictly in React runtime memory.
 * Never persists keys to localStorage, sessionStorage, or cookies, and clears them on logout.
 */
export function AiSessionProvider({ children }) {
  const { isAuthenticated } = useAuth();
  const [sessionKeys, setSessionKeys] = useState({});

  useEffect(() => {
    if (!isAuthenticated) {
      setSessionKeys({});
    }
  }, [isAuthenticated]);

  const getSessionKey = useCallback(
    (providerId) => sessionKeys[providerId] || '',
    [sessionKeys]
  );

  const setSessionKey = useCallback((providerId, apiKey) => {
    setSessionKeys((prev) => {
      if (!apiKey || !apiKey.trim()) {
        const next = { ...prev };
        delete next[providerId];
        return next;
      }
      return { ...prev, [providerId]: apiKey.trim() };
    });
  }, []);

  const clearSessionKey = useCallback((providerId) => {
    setSessionKeys((prev) => {
      if (!(providerId in prev)) return prev;
      const next = { ...prev };
      delete next[providerId];
      return next;
    });
  }, []);

  const clearAllSessionKeys = useCallback(() => {
    setSessionKeys({});
  }, []);

  const value = useMemo(
    () => ({
      sessionKeys,
      getSessionKey,
      setSessionKey,
      clearSessionKey,
      clearAllSessionKeys,
    }),
    [sessionKeys, getSessionKey, setSessionKey, clearSessionKey, clearAllSessionKeys]
  );

  return <AiSessionContext.Provider value={value}>{children}</AiSessionContext.Provider>;
}

export function useAiSession() {
  const ctx = useContext(AiSessionContext);
  if (!ctx) {
    throw new Error('useAiSession must be used inside an AiSessionProvider');
  }
  return ctx;
}
