# CODEATLAS AI — Authentication & Security Guide

## 1. Architecture Summary

- **Database:** MySQL 8 (`codeatlas_db`) managed via Flyway (`V1`–`V11`) and Hibernate `validate`.
- **Password Storage:** BCrypt hashing (`BCryptPasswordEncoder`). Passwords are never logged or returned in API payloads.
- **Verification Options (Registration & Password Recovery):**
  - **Email OTP:** 6-digit `SecureRandom` code, SHA-256 hashed, 5-minute validity, 60s resend cooldown, 5 verification attempts max, shared 5/UTC-day email quota, Gmail SMTP delivery with bounded async dispatch and failure compensation.
  - **Google Authenticator (RFC 6238 TOTP):** Optional second method using 160-bit Base32 secrets encrypted at rest with AES-256-GCM (`CODEATLAS_TOTP_ENCRYPTION_KEY`), 30-second time step, ±1 step clock-skew tolerance, replay protection per accepted time step, and 10 single-use SHA-256-hashed backup recovery codes.
- **Access Tokens:** Short-lived JWT (default 15 minutes / `900000` ms) signed with HMAC-SHA256 (`JWT_SECRET`), stored strictly in React memory (`AuthContext`), and attached as `Authorization: Bearer <token>`.
- **Refresh Tokens:** Cryptographically random 256-bit opaque tokens stored as SHA-256 hex hashes in `refresh_tokens`, delivered to the browser via `HttpOnly` cookie (`codeatlas_refresh_token`) scoped to `/api/v1/auth`.
- **Rotation & Reuse Detection:** Every `POST /api/v1/auth/refresh` revokes the presented token and issues a rotated replacement. Presenting a revoked token revokes all active refresh tokens for that user.

## 2. API Endpoints

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/register` | Public | Initiate Email OTP registration (`202 Accepted`). |
| `POST` | `/api/v1/auth/register/verify` | Public | Verify Email OTP and create verified user (`201 Created`). |
| `POST` | `/api/v1/auth/register/totp` | Public | Initiate Google Authenticator registration; returns QR data URI and setup key (`202 Accepted`). |
| `POST` | `/api/v1/auth/register/totp/verify` | Public | Verify initial 6-digit TOTP, create user, and return 10 one-time recovery codes (`201 Created`). |
| `POST` | `/api/v1/auth/login` | Public | Email + password login returning JWT + `HttpOnly` refresh cookie (`200 OK`). |
| `POST` | `/api/v1/auth/forgot-password` | Public | Initiate Email OTP password recovery (`202 Accepted`, non-enumerating). |
| `POST` | `/api/v1/auth/forgot-password/verify` | Public | Verify Email OTP and return short-lived single-use `resetToken` (`200 OK`). |
| `POST` | `/api/v1/auth/forgot-password/totp/verify` | Public | Verify TOTP or backup recovery code and return short-lived single-use `resetToken` (`200 OK`). |
| `POST` | `/api/v1/auth/forgot-password/reset` | Public | Consume `resetToken`, update BCrypt password, and revoke active refresh sessions (`200 OK`). |
| `POST` | `/api/v1/auth/otp/resend` | Public | Resend Email OTP for `REGISTER` or `PASSWORD_RESET` respecting cooldown & UTC daily limit. |
| `POST` | `/api/v1/auth/refresh` | Cookie | Rotate refresh token and issue new JWT access token. |
| `POST` | `/api/v1/auth/logout` | Cookie / Public | Revoke refresh token and clear `HttpOnly` cookie. |
| `GET` | `/api/v1/users/me` | Bearer JWT | Return authenticated user profile. |
| `PATCH` | `/api/v1/users/me` | Bearer JWT | Update authenticated user `name` only. |
| `POST` | `/api/v1/users/me/change-password` | Bearer JWT | Verify current password, update BCrypt password, revoke active refresh sessions. |
| `GET` | `/api/v1/users/me/totp` | Bearer JWT | Return authenticator status and remaining recovery code count. |
| `POST` | `/api/v1/users/me/totp/setup` | Bearer JWT | Generate pending encrypted TOTP secret and QR code for dashboard setup. |
| `POST` | `/api/v1/users/me/totp/activate` | Bearer JWT | Verify 6-digit TOTP, enable authenticator, and return 10 one-time recovery codes. |
| `POST` | `/api/v1/users/me/totp/replace/setup` | Bearer JWT | Verify current password + code and generate new pending secret without disabling active authenticator. |
| `POST` | `/api/v1/users/me/totp/replace/confirm` | Bearer JWT | Verify new 6-digit TOTP, swap active secret, and regenerate recovery codes. |
| `POST` | `/api/v1/users/me/totp/disable` | Bearer JWT | Verify current password + authenticator/recovery code and disable TOTP. |
| `POST` | `/api/v1/users/me/totp/recovery-codes/regenerate` | Bearer JWT | Verify current password + 6-digit TOTP and regenerate 10 fresh recovery codes. |
| `GET` | `/api/v1/health` | Public | Service liveness check. |
