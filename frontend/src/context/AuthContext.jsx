import { createContext, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { configureApiAuth } from '../services/apiClient';
import {
  changeCurrentUserPassword,
  fetchCurrentUser,
  loginUser,
  logoutUser,
  refreshSession,
  registerUser,
  registerWithTotp as registerWithTotpApi,
  resendAuthOtp,
  updateCurrentUserProfile,
  verifyRegistrationOtp as verifyRegistrationOtpApi,
  verifyTotpRegistration as verifyTotpRegistrationApi,
} from '../services/authService';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [accessToken, setAccessToken] = useState(null);
  const [isInitializing, setIsInitializing] = useState(true);

  const tokenRef = useRef(null);
  tokenRef.current = accessToken;

  const clearSession = useCallback(() => {
    tokenRef.current = null;
    setAccessToken(null);
    setUser(null);
  }, []);

  const applySession = useCallback((authPayload) => {
    tokenRef.current = authPayload.accessToken;
    setAccessToken(authPayload.accessToken);
    setUser(authPayload.user);
    return authPayload.accessToken;
  }, []);

  const refreshAccessToken = useCallback(async () => {
    const data = await refreshSession();
    return applySession(data);
  }, [applySession]);

  useEffect(() => {
    configureApiAuth({
      getAccessToken: () => tokenRef.current,
      refreshAccessToken,
      onAuthFailure: clearSession,
    });
  }, [refreshAccessToken, clearSession]);

  useEffect(() => {
    let active = true;

    async function restore() {
      try {
        const data = await refreshSession();
        if (active) {
          applySession(data);
        }
      } catch {
        if (active) {
          clearSession();
        }
      } finally {
        if (active) {
          setIsInitializing(false);
        }
      }
    }

    restore();
    return () => {
      active = false;
    };
  }, [applySession, clearSession]);

  const login = useCallback(
    async (credentials) => {
      const data = await loginUser(credentials);
      applySession(data);
      return data.user;
    },
    [applySession]
  );

  const register = useCallback(async (payload) => {
    return registerUser(payload);
  }, []);

  const registerTotp = useCallback(async (payload) => {
    return registerWithTotpApi(payload);
  }, []);

  const verifyRegistrationOtp = useCallback(
    async ({ challengeId, email, otp }) => {
      const data = await verifyRegistrationOtpApi({ challengeId, email, otp });
      applySession(data);
      return data.user;
    },
    [applySession]
  );

  const verifyTotpRegistration = useCallback(async ({ challengeId, email, code }) => {
    return verifyTotpRegistrationApi({ challengeId, email, code });
  }, []);

  const activateSessionPayload = useCallback(
    (authPayload) => {
      applySession(authPayload);
      return authPayload.user;
    },
    [applySession]
  );

  const resendOtp = useCallback(async ({ challengeId, email, purpose }) => {
    return resendAuthOtp({ challengeId, email, purpose });
  }, []);

  const logout = useCallback(async () => {
    try {
      await logoutUser();
    } finally {
      clearSession();
    }
  }, [clearSession]);

  const reloadProfile = useCallback(async () => {
    const profile = await fetchCurrentUser();
    setUser(profile);
    return profile;
  }, []);

  const updateProfile = useCallback(async ({ name }) => {
    const updated = await updateCurrentUserProfile({ name });
    setUser(updated);
    return updated;
  }, []);

  const changePassword = useCallback(
    async ({ currentPassword, newPassword, confirmNewPassword }) => {
      return changeCurrentUserPassword({
        currentPassword,
        newPassword,
        confirmNewPassword,
      });
    },
    []
  );

  const value = useMemo(
    () => ({
      user,
      accessToken,
      isAuthenticated: Boolean(user && accessToken),
      isInitializing,
      login,
      register,
      registerTotp,
      verifyRegistrationOtp,
      verifyTotpRegistration,
      activateSessionPayload,
      resendOtp,
      logout,
      reloadProfile,
      updateProfile,
      changePassword,
    }),
    [
      user,
      accessToken,
      isInitializing,
      login,
      register,
      registerTotp,
      verifyRegistrationOtp,
      verifyTotpRegistration,
      activateSessionPayload,
      resendOtp,
      logout,
      reloadProfile,
      updateProfile,
      changePassword,
    ]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
