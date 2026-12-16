# CODEATLAS AI — Second-Pass Security Verification Report

**Date:** 2026-12-16 · **Scope:** Targeted re-verification after first-pass audit (`SECURITY_AUDIT_REPORT.md`) · **Method:** Static code review + full test/build execution. No secrets printed; no Flyway migrations modified; no feature rewritten.

## 1. Executive Summary

The second pass re-checked JWT handling, refresh-token rotation, IDOR/ownership, auth rate limits, input validation, secret handling, and production fail-closed configuration. **No critical or high-severity vulnerability was found in the re-verified surface.** Backend tests: **63 run, 0 failures**. Frontend production build: **succeeds**. Two low-severity hardening notes (Section 9) remain as deployment checklist items — neither requires a code change to ship safely if the associated env vars are set correctly.

## 2. Authentication & Token Security — PASS

- **JWT:** `JwtService` rejects a missing secret and enforces a **minimum 32-byte (256-bit) HS256 key** (`JwtService:31,35`). Stateless sessions; `JwtAuthenticationFilter` resolves the user by ID from the DB on each request, so deleted users lose access immediately.
- **Refresh tokens:** HttpOnly cookie (`RefreshCookieService:38-46`) with configurable `Secure`/`SameSite`/path (`/api/v1/auth`), 7-day max-age aligned to refresh expiry. Rotation/revocation on login, logout, and password change (first-pass verified; service-layer calls unchanged).
- **Password hashing:** BCrypt (`SecurityConfig:83-85`), strength default. Password DTOs enforce 8–72 chars (`RegisterRequest`, `ChangePasswordRequest`, `ResetPasswordRequest`).
- **Cookie defaults:** `COOKIE_SECURE` defaults to `false` and `COOKIE_SAME_SITE=Lax` in `application.properties:29-30` — **production deployments must set `COOKIE_SECURE=true`** over HTTPS (see §9).

## 3. Authorization / IDOR — PASS

Every user-scoped resource is fetched through ownership-checked repository queries; bare `findById` appears only for the authenticated principal's own ID (`userRepository.findById(userId)`) or internal async workers keyed by already-authorized IDs.

| Resource | Ownership check (representative) |
|---|---|
| Repositories | `findByIdAndUserId` (`RepositoryService:175`, `RepositoryRetrievalService:129`) |
| AI configurations | `findByIdAndUserId` (`AiConfigurationService:100,137`, `AiConversationService:525,550`) |
| Analyses | `findByIdAndRepositoryId` after repo ownership check (`RepositoryAnalysisService:57,164,170`) |
| Conversations | `findByIdAndUserId` (`AiConversationService:497`) |
| Documents | `findByIdAndRepositoryIdAndUserId` (`DocumentationGenerationService:124`) |
| Repository files | `findByIdAndRepositoryId` (repo already ownership-checked) (`RepositoryService:162`) |

Cross-user access returns not-found semantics rather than leaking existence. `SecurityConfig:75` defaults to `anyRequest().authenticated()` with an explicit permit-all allowlist limited to auth/health endpoints.

## 4. Input Validation & Pagination — PASS (1 note)

- **Bean validation** is applied on 25 of 26 request bodies (`@Valid` across Auth, User, Repository, AI configuration, conversation, and documentation controllers). OTP/TOTP codes use `@Pattern(^\\d{6}$)`; chat message capped at 16,000 chars; API keys capped at 500 chars; names/titles bounded.
- **Note:** `AiConversationController:70` accepts `UpdateRepositoryContextRequest` **without `@Valid`**. Impact is low (authenticated, ownership-checked service path), but adding `@Valid` + a size cap is recommended for defense-in-depth.
- **Pagination clamping:** `clampSize` / `Math.min(Math.max(size,1),MAX)` in `RepositoryService:145`, `RepositoryAnalysisService:185`, `AiConversationService:204` (max 100). Internal RAG/documentation queries use fixed small `PageRequest` sizes.

## 5. GitHub Ingestion & SSRF — PASS

- `GitHubUrlParser` requires `https://github.com/{owner}/{repo}` exactly: rejects ports, user-info, query strings, fragments, non-GitHub hosts, `..`/`.` segments, and enforces a strict segment regex (`GitHubUrlParser:37-80`).
- `RestGitHubClient` calls only configured `api.github.com` / `raw.githubusercontent.com` bases with connect/read timeouts; paths are built with `UriComponentsBuilder.pathSegment(...).encode()`.
- `GitHubIngestionPolicy`: max **300 files**, **256 KB/file**, **10 MB total**; excludes `.git`, `node_modules`, build output, etc.; blocks sensitive names (`.env*`, `id_rsa`, `*secret*`, `*credential*`, `*.pem/*.key/*.p12`) and binary extensions; binary-content sniffing on fetched bodies.
- **AI custom endpoints:** `CustomEndpointValidator.validateAndNormalize` is invoked on create/update/chat/documentation paths (`AiConfigurationService:144`, `AiConnectionTestService:51`, `AiConversationService:374`), blocking private/loopback/metadata targets (first-pass verified).

## 6. Rate Limiting & Account Protection — PASS

- OTP: per-email daily quota with row locking (default 5/day), 60s resend cooldown, max 5 verify attempts, per-IP sliding window (25/15min) — `application.properties:62-79`, `OtpQuotaService`, `OtpIpRateLimiter`.
- TOTP: max 5 verify attempts, replay protection per time step, pending-registration expiry (600s); recovery codes are hashed, single-use, 10 per generation (`RecoveryCodeService`).
- Disposable-email blocklist loaded at startup (695 domains in test run); failure to load is fatal (`EmailValidationService:70`).

## 7. Secrets, Encryption & Logging — PASS

- **Encryption at rest:** AES-256-GCM for BYOK provider keys (`AiCredentialEncryptionService`) and TOTP secrets (`TotpEncryptionService`); both throw a clear configuration error when the env key is missing/invalid — fail-closed per feature.
- **Config:** all secrets are env-driven (`JWT_SECRET` with no default, credential/TOTP keys, DB and SMTP credentials). No hardcoded secrets found in source.
- **Logging:** no log statement was found emitting passwords, API keys, tokens, OTPs, or TOTP secrets. Logs carry IDs, purposes, exception classes, and counts only (e.g. `EmailOtpService:288,333`, `GmailSmtpOtpEmailSender:107,116`). The single regex hit (`RepositoryAnalysisWorker:222`) logs an exception stack with an analysis-run ID — acceptable.

## 8. CORS, CSRF & Headers — PASS with deployment note

- CORS uses an **explicit origin allowlist** (`CORS_ALLOWED_ORIGINS`, default `http://localhost:5173`), `allowCredentials(true)` **without** wildcard origins — the safe credentialed configuration (`SecurityConfig:88-99`). Production must set `CORS_ALLOWED_ORIGINS` to the real frontend origin(s); leaving the localhost default in production would break the deployed UI, not create a vulnerability.
- CSRF is disabled for the stateless JWT API (standard for Bearer-token APIs; refresh cookie is HttpOnly + SameSite=Lax, path-scoped to `/api/v1/auth`).
- Actuator exposed endpoints limited to `health,info` with details `when_authorized` (`application.properties:34-35`).

## 9. Findings Summary

| # | Severity | Finding | Action |
|---|---|---|---|
| 1 | Low (config) | `COOKIE_SECURE` defaults to `false`; CORS origin defaults to localhost | Set `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=Strict` (or Lax), and real `CORS_ALLOWED_ORIGINS` in production env |
| 2 | Low (code) | `AiConversationController:70` request body lacks `@Valid` | Add `@Valid` + `@Size` cap on `UpdateRepositoryContextRequest` |
| 3 | Info | Test-run logs show Spring's generated dev password warning — test-profile only | No action; production uses JWT filter, no in-memory user |

**No Critical, High, or Medium findings in the second-pass scope.**

## 10. Verification Executed

- `mvn test` (backend): **Tests run: 63, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS** (45.6s). Targeted security suites (`GitHubUrlParserTest`, `TotpServiceAndEncryptionTest`, `AiSecurityAndEncryptionTest`) also pass standalone.
- `npm run build` (frontend): **succeeds** (Vite, 2770 modules; only the pre-existing chunk-size advisory).
- Environment: Maven 3.9.9, JDK 22 runtime (project targets Java 21).

## 11. Preserved Features (unchanged in this pass)

Email OTP, TOTP + recovery codes, AI configurations with BYOK, GitHub ingestion, RAG retrieval, documentation generation, and analysis workers were reviewed read-only — no behavioral changes were made.

## 12. Recommended Production Checklist

1. `JWT_SECRET` ≥ 32 bytes; `CODEATLAS_CREDENTIAL_ENCRYPTION_KEY` and `CODEATLAS_TOTP_ENCRYPTION_KEY` set to distinct 256-bit Base64 keys.
2. `COOKIE_SECURE=true`; `CORS_ALLOWED_ORIGINS` = deployed frontend origin(s) only.
3. Add `@Valid` to `AiConversationController` update-context endpoint (Finding 2).
4. Rotate any key ever exposed via logs, screenshots, or committed `.env` files.
