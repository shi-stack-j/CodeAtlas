import apiClient from './apiClient';

export async function registerUser({ name, email, password }) {
  const response = await apiClient.post(
    '/api/v1/auth/register',
    { name, email, password },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function verifyRegistrationOtp({ challengeId, email, otp }) {
  const response = await apiClient.post(
    '/api/v1/auth/register/verify',
    { challengeId, email, otp },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function registerWithTotp({ name, email, password }) {
  const response = await apiClient.post(
    '/api/v1/auth/register/totp',
    { name, email, password },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function verifyTotpRegistration({ challengeId, email, code }) {
  const response = await apiClient.post(
    '/api/v1/auth/register/totp/verify',
    { challengeId, email, code },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function loginUser({ email, password }) {
  const response = await apiClient.post(
    '/api/v1/auth/login',
    { email, password },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function requestPasswordResetOtp({ email }) {
  const response = await apiClient.post(
    '/api/v1/auth/forgot-password',
    { email },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function verifyPasswordResetOtp({ challengeId, email, otp }) {
  const response = await apiClient.post(
    '/api/v1/auth/forgot-password/verify',
    { challengeId, email, otp },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function verifyPasswordResetTotp({ email, code }) {
  const response = await apiClient.post(
    '/api/v1/auth/forgot-password/totp/verify',
    { email, code },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function resetPassword({ resetToken, newPassword, confirmNewPassword }) {
  const response = await apiClient.post(
    '/api/v1/auth/forgot-password/reset',
    { resetToken, newPassword, confirmNewPassword },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

export async function resendAuthOtp({ challengeId, email, purpose }) {
  const response = await apiClient.post(
    '/api/v1/auth/otp/resend',
    { challengeId, email, purpose },
    { _skipAuth: true, _skipAuthRefresh: true }
  );
  return response.data;
}

let inFlightRefreshPromise = null;

export async function refreshSession() {
  if (!inFlightRefreshPromise) {
    inFlightRefreshPromise = apiClient
      .post(
        '/api/v1/auth/refresh',
        {},
        { _skipAuth: true, _skipAuthRefresh: true }
      )
      .then((response) => response.data)
      .finally(() => {
        inFlightRefreshPromise = null;
      });
  }
  return inFlightRefreshPromise;
}

export async function logoutUser() {
  const response = await apiClient.post(
    '/api/v1/auth/logout',
    {},
    { _skipAuthRefresh: true }
  );
  return response.data;
}

export async function fetchCurrentUser() {
  const response = await apiClient.get('/api/v1/users/me');
  return response.data;
}

export async function updateCurrentUserProfile({ name }) {
  const response = await apiClient.patch('/api/v1/users/me', { name });
  return response.data;
}

export async function changeCurrentUserPassword({
  currentPassword,
  newPassword,
  confirmNewPassword,
}) {
  const response = await apiClient.post('/api/v1/users/me/change-password', {
    currentPassword,
    newPassword,
    confirmNewPassword,
  });
  return response.data;
}

export async function fetchTotpStatus() {
  const response = await apiClient.get('/api/v1/users/me/totp');
  return response.data;
}

export async function beginTotpSetup() {
  const response = await apiClient.post('/api/v1/users/me/totp/setup', {});
  return response.data;
}

export async function activateTotpSetup({ code }) {
  const response = await apiClient.post('/api/v1/users/me/totp/activate', { code });
  return response.data;
}

export async function beginTotpReplacement({ currentPassword, code }) {
  const response = await apiClient.post('/api/v1/users/me/totp/replace/setup', {
    currentPassword,
    code,
  });
  return response.data;
}

export async function confirmTotpReplacement({ code }) {
  const response = await apiClient.post('/api/v1/users/me/totp/replace/confirm', { code });
  return response.data;
}

export async function disableTotp({ currentPassword, code }) {
  const response = await apiClient.post('/api/v1/users/me/totp/disable', {
    currentPassword,
    code,
  });
  return response.data;
}

export async function regenerateRecoveryCodes({ currentPassword, code }) {
  const response = await apiClient.post('/api/v1/users/me/totp/recovery-codes/regenerate', {
    currentPassword,
    code,
  });
  return response.data;
}

export function extractApiError(error, fallback = 'Something went wrong. Please try again.') {
  const data = error?.response?.data;
  if (data) {
    return {
      message: data.message || fallback,
      fieldErrors: data.fieldErrors || {},
      status: error.response?.status,
    };
  }
  if (error?.code === 'ECONNABORTED') {
    return {
      message: 'The request timed out. Please check your dashboard or try again.',
      fieldErrors: {},
      status: 0,
    };
  }
  if (error?.message === 'Network Error') {
    return {
      message: 'Unable to reach the backend server. Ensure the API service is running.',
      fieldErrors: {},
      status: 0,
    };
  }
  return {
    message: fallback,
    fieldErrors: {},
    status: error?.response?.status || 0,
  };
}
