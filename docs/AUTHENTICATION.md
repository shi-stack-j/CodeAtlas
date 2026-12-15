# CODEATLAS AI — Authentication & Security Guide

## 1. Architecture Summary

- **Database:** MySQL 8 (`codeatlas_db`) managed via Flyway (`V1__create_auth_tables.sql`) and Hibernate `validate`.
- **Password Storage:** BCrypt hashing (`BCryptPasswordEncoder`). Passwords are never logged or returned in API payloads.
- **Access Tokens:** Short-lived JWT (default 15 minutes / `900000` ms) signed with HMAC-SHA256 (`JWT_SECRET`), stored strictly in React memory (`AuthContext`), and attached as `Authorization: Bearer <token>`.
- **Refresh Tokens:** Cryptographically random 256-bit opaque tokens stored as SHA-256 hex hashes in `refresh_tokens`, delivered to the browser via `HttpOnly` cookie (`codeatlas_refresh_token`) scoped to `/api/v1/auth`.
- **Rotation & Reuse Detection:** Every `POST /api/v1/auth/refresh` revokes the presented token and issues a rotated replacement. Presenting a revoked token revokes all active refresh tokens for that user.

## 2. API Endpoints

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/register` | Public | Register user (`name`, `email`, `password`). Returns `UserResponse`. |
| `POST` | `/api/v1/auth/login` | Public | Validate credentials, return access token + user, set `HttpOnly` refresh cookie. |
| `POST` | `/api/v1/auth/refresh` | Cookie | Validate refresh cookie, rotate refresh token, return new access token + user. |
| `POST` | `/api/v1/auth/logout` | Cookie / Public | Revoke refresh token if present and clear `HttpOnly` cookie. |
| `GET` | `/api/v1/users/me` | Bearer JWT | Return authenticated user profile. |
| `PATCH` | `/api/v1/users/me` | Bearer JWT | Update authenticated user `name` only. |
| `GET` | `/api/v1/health` | Public | Service liveness check. |

## 3. Frontend Session Lifecycle

1. On mount, `AuthProvider` calls `POST /api/v1/auth/refresh` with `withCredentials: true` to restore the session without storing tokens in `localStorage`.
2. `ProtectedRoute` waits for `isInitializing` to finish before rendering protected pages (`/profile`) or redirecting unauthenticated users to `/sign-in`.
3. `apiClient.js` intercepts `401` responses, executes a single shared refresh call, retries the original request once, and clears auth state if refresh fails.
