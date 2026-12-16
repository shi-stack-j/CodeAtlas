# CODEATLAS AI — Security Audit Report

| Field | Value |
|---|---|
| Date | 2026-12-16 |
| Scope | Backend (Java 21, Spring Boot 3.4.5, Spring Security, Spring Data JPA/Hibernate, MySQL 8, Flyway), Frontend (React 18, Vite) |
| Scope inclusions | Existing authentication features preserved: **Email OTP, Google Authenticator (TOTP), recovery codes** |
| Method | Static code review (SSRF validators, encryption services, repositories/JDBC, logging, frontend storage), test-suite execution, production build verification |
| Overall verdict | **PASS with hardening notes** — no critical/high exploitable findings in the audited surfaces; 63/63 backend tests pass; frontend production build succeeds |

---

## 1. Executive Summary

CODEATLAS AI was audited across six risk domains: SSRF, SQL injection, secrets handling,
logging leakage, browser-side credential storage, and encryption at rest. The codebase
demonstrates deliberate, defense-in-depth security engineering:

- Custom AI-provider endpoints are validated against private/loopback/link-local/metadata addresses before any outbound call (`CustomEndpointValidator.java`).
- GitHub repository intake is allow-listed to canonical `https://github.com/{owner}/{repo}` URLs only (`GitHubUrlParser.java`), eliminating arbitrary-URL SSRF on that surface.
- All TOTP secrets and BYOK AI credentials are encrypted at rest with **AES-256-GCM, unique 96-bit random IV per operation, 128-bit tag** (`TotpEncryptionService.java`, `AiCredentialEncryptionService.java`). Response DTOs expose only masked keys (last 4 chars) — never plaintext or ciphertext.
- Every JPQL query uses named parameters; the single `JdbcTemplate` raw-SQL site (MySQL FULLTEXT) uses `?` bind parameters for all user-influenced values. **No string-concatenated SQL was found.**
- No log statement was found that emits passwords, OTP/TOTP codes, API keys, JWTs, or refresh tokens. Log lines carry only identifiers (UUIDs, purpose enums, exception class names, counts).
- Browser storage: access tokens and BYOK session keys live **only in React memory** (`AuthContext.jsx`, `AiSessionContext.jsx`). The only `localStorage` use in the app is a non-sensitive theme preference (`ThemeContext.jsx`). The refresh token is an `HttpOnly` cookie scoped to `/api/v1/auth`.
- Authentication surface kept intact and verified: Email OTP registration/login, TOTP enrollment + login verification, recovery-code fallback, password reset — all covered by passing integration tests.

Residual items are **hardening/operational notes** (see §7), not exploitable defects in the audited code.

---

## 2. Architecture & Data-Flow Summary

```
Browser (React 18 / Vite)
  ├─ Access token ......... in-memory only (AuthContext) → Authorization: Bearer …
  ├─ Refresh token ........ HttpOnly cookie, Path=/api/v1/auth (RefreshCookieService)
  ├─ BYOK session keys .... in-memory only (AiSessionContext), cleared on logout
  └─ Theme preference ..... localStorage (non-sensitive)
        │  HTTPS, credentialed CORS (allow-listed origins, SecurityConfig)
        ▼
Spring Boot 3.4.5 API  ── stateless JWT filter chain, BCrypt passwords
  ├─ Auth: register (Email OTP), register/totp, login (+TOTP step), forgot-password
  │        (OTP or TOTP), resend, refresh (rotation), logout
  ├─ AI providers: OpenAI / Gemini / Groq / custom OpenAI-compatible
  │        └─ CustomEndpointValidator → SSRF gate before outbound HTTPS
  ├─ GitHub ingest: GitHubUrlParser → allow-list parse → GitHub API (RestGitHubClient)
  ├─ RAG retrieval: RepositoryRetrievalService (parameterized FULLTEXT + JPQL)
  └─ Persistence: JPA/Hibernate + Flyway (V1–V11) over MySQL 8 (H2 in tests)
        ├─ Passwords .......... BCrypt hashes
        ├─ OTP / reset tokens . hashed, single-use, expiring
        ├─ TOTP secrets ....... AES-256-GCM ciphertext + IV (TotpEncryptionService)
        ├─ Recovery codes ..... hashed (RecoveryCodeService)
        └─ BYOK API keys ...... AES-256-GCM ciphertext + IV + masked hint
                                 (AiCredentialEncryptionService)
```

**Trust boundaries:** (1) browser ↔ API (JWT + HttpOnly refresh cookie), (2) API ↔ user-supplied
AI endpoints (SSRF-validated), (3) API ↔ GitHub (allow-listed host), (4) API ↔ MySQL (parameterized).

---

## 3. SSRF Audit

### 3.1 Custom OpenAI-compatible endpoints — `CustomEndpointValidator.java` ✅ PASS
Validated *before* any provider call. Controls verified in source:

| Control | Implementation |
|---|---|
| Scheme allow-list | `https` only (`CustomEndpointValidator.java:55`) |
| Embedded credentials rejected | `getRawUserInfo() != null` → reject (`:58`) |
| Query/fragment smuggling rejected | raw query or fragment → reject (`:61`) |
| Host block-list | `localhost`, `*.localhost`, `*.local`, `*.internal`, `metadata.google.internal`, `metadata`, `169.254.169.254` (`:19-76`) |
| DNS resolution check | Resolves host; **every** returned address must pass `isDisallowedAddress` (`:78-93`) |
| Address classes blocked | any-local, loopback, link-local (incl. cloud metadata `169.254.0.0/16`), site-local/RFC-1918, multicast (`:100-107`) |
| CGNAT / reserved ranges | `100.64.0.0/10` and `0.0.0.0/8` for IPv4; IPv6 ULA `fc00::/7` for IPv6 (`:109-123`) |
| Normalization | Rebuilt as `https://host[:port] + stripped-path` — userinfo/query/fragment cannot leak through (`:95-97`) |

Note: resolution is injectable (`HostAddressResolver`) enabling deterministic unit tests
(`AiSecurityAndEncryptionTest`). **Residual TOCTOU/DNS-rebinding note:** validation resolves
once at configuration/test time; the subsequent provider HTTP call re-resolves. A hostile DNS
server with a very short TTL could theoretically rebind between check and connect. This is the
standard accepted limitation absent a pinned-IP dialer; risk is low for this deployment shape.
See §7-H3.

### 3.2 GitHub repository URLs — `GitHubUrlParser.java` ✅ PASS
- `https` scheme required; host must be exactly `github.com` or `www.github.com` (`GitHubUrlParser.java:38-49`).
- Explicit port, userinfo, query, and fragment all rejected (`:51-56`).
- Path must be exactly two segments `{owner}/{repo}`; optional `.git` suffix stripped (`:63-72`).
- Owner/repo segments constrained by `^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,98}[A-Za-z0-9])?$`; `.`/`..` traversal rejected (`:14,74-80`).
- Downstream fetch is a purpose-built GitHub client (`RestGitHubClient`) against the canonical API — user input never becomes an arbitrary fetch URL.

Covered by `GitHubUrlParserTest` (4 tests) and `RepositoryIntegrationTest` (6 tests), all passing.

### 3.3 Other outbound surfaces ✅ PASS
- Built-in providers (OpenAI/Gemini/Groq) use fixed vendor hosts in `ProviderHttpExecutor` — no user-controlled host.
- Actuator exposure is limited to `health,info` with details `when_authorized` (`application.properties:34-35`).

---

## 4. Encryption at Rest & Secrets Handling

### 4.1 AES-256-GCM services ✅ PASS
Both services share the same vetted construction:
- `AES/GCM/NoPadding`, 32-byte (256-bit) key, 12-byte IV from `SecureRandom` **per encryption**, 128-bit tag.
  - TOTP: `TotpEncryptionService.java:23-27,64-84`
  - BYOK: `AiCredentialEncryptionService.java:23-27,62-85`
- Keys come **only** from environment-backed config (`CODEATLAS_TOTP_ENCRYPTION_KEY`, `CODEATLAS_CREDENTIAL_ENCRYPTION_KEY` → `application.properties:38,70`); nothing is hardcoded. Missing/invalid keys fail closed with `CredentialConfigurationException` rather than storing plaintext (`TotpEncryptionService.java:32-55,105-110`; mirrored in the AI service).
- Ciphertext + IV are stored separately (Base64); plaintext exists only transiently in memory at decrypt-for-use time.

### 4.2 No plaintext secret exposure in API responses ✅ PASS
`AiConfigurationResponse.java:28-47` returns only `hasSavedCredential` (boolean) and
`maskedApiKey` — the masked form is `••••••••••••` + last 4 chars (`AiCredentialEncryptionService.java:106-115`).
Ciphertext/IV fields are never serialized. TOTP setup responses are one-time enrollment
payloads (secret shown once to the enrolling user), and recovery codes are returned once at
generation and stored only as hashes.

### 4.3 Passwords, OTPs, tokens ✅ PASS
- Passwords: BCrypt (`SecurityConfig.java:83-85`), never stored or logged in plaintext.
- Email OTP challenges: hashed, expiring (300s default), attempt-capped, single-use (`EmailOtpChallenge`, `EmailOtpService`).
- Password-reset tokens: hashed, single-use, 600s expiry, kept distinct from login JWTs (per DTO contract).
- Refresh tokens: HttpOnly cookie (`RefreshCookieService.java:38-46`), `Secure` and `SameSite` configurable via env (`application.properties:29-31`), path-scoped to `/api/v1/auth`, rotated on refresh, revoked on logout (`RefreshTokenRepository` bulk-revoke JPQL).
- Rate limiting: OTP resend cooldown (60s), daily per-email cap (5), max verify attempts (5), per-IP window limits (`OtpIpRateLimiter`); disposable-domain blocklist in `EmailValidationService`.

---

## 5. SQL Injection Audit ✅ PASS (no findings)

- **JPQL (`@Query`) sites (all parameterized):** `UserRepository` (`:email`, `:id`), `UserRecoveryCodeRepository` (`:userId`, `:codeHash`), `RefreshTokenRepository`, `PasswordResetTokenRepository`, `PendingTotpRegistrationRepository`, `EmailOtpChallengeRepository`, `EmailOtpDailyQuotaRepository`, `CodeSymbolRepository`, `CodeRelationshipRepository`, `RepositoryFileRepository`. Every value is a named bind parameter — no concatenation.
- **Derived queries:** Spring Data method names (e.g. `findByIdAndUserId`) — inherently parameterized and ownership-scoped.
- **The only raw SQL** is in `RepositoryRetrievalService.java`:
  - FULLTEXT existence check + DDL use fixed literals, no interpolation (`:104-116`).
  - FULLTEXT search binds the user question and repository id as `?` parameters (`:293-305`) — the query text is a constant.
- **EntityManager** usage (`OtpQuotaRowInitializer`) is limited to `persist`/`flush` of a constructed entity — no dynamic query strings.
- Repository access in the RAG path is ownership-checked (`findByIdAndUserId(repositoryId, userId)` before retrieval, `:129-130`), preventing cross-user data reach.

**String-concatenation search** across the backend found no `createQuery`/`createNativeQuery`
with concatenation and no other `JdbcTemplate` sites. Flyway migrations are static DDL.

---

## 6. Logging & Frontend Storage Audit

### 6.1 Backend logging ✅ PASS
All 17 log call sites were inventoried (`GlobalExceptionHandler`, `RepositoryRetrievalService`,
`AiConversationService`, `DocumentationGenerationService`, `RepositoryAnalysisWorker`,
`RepositoryIngestionWorker`, `EmailOtpService`, `GmailSmtpOtpEmailSender`, `EmailValidationService`).
Logged values are limited to: request URIs (path only), UUIDs (repository/conversation/run/challenge ids),
owner/repo names, purpose enums, exception **class names**, coarse SMTP failure categories, and counts.
No passwords, OTP/TOTP codes, API keys, tokens, or mail credentials appear in any log statement;
a targeted regex sweep for `log.*(password|secret|apiKey|totp|otp|token)` returned only comments/class names.
`GmailSmtpOtpEmailSender` documents and follows a "never logged" credential rule (`:27`).

*Minor note:* `GlobalExceptionHandler` logs the full stack trace for unexpected errors
(`:139`) — standard practice, but ensure log aggregation access is restricted, since stack
traces can reveal internal class/method names. See §7-M1.

### 6.2 Frontend credential storage ✅ PASS
- Access token: React state/ref only (`AuthContext.jsx:20-25,33-38`); injected per-request by the
  `apiClient` interceptor; single-flight refresh on 401 (`apiClient.js:72-126`). Never written to web storage.
- BYOK session keys: memory-only map, trimmed, cleared on logout/auth-loss (`AiSessionContext.jsx:10-47`).
- Storage sweep: the **only** `localStorage` calls in `frontend/src` are theme preference
  get/set in `ThemeContext.jsx:15,49,64`. No `sessionStorage`, no `document.cookie` writes.
- Refresh-token handling is cookie-based (`withCredentials: true`, `credentials: 'include'` for SSE fetch) — the token value is never exposed to JS.

### 6.3 Transport & browser hardening ✅ PASS with ops notes
- Stateless JWT filter chain; all endpoints authenticated except an explicit allow-list
  (health + auth entry points) (`SecurityConfig.java:56-76`); custom JSON 401/403 handlers
  (no stack-trace leakage to clients).
- CORS: explicit origin allow-list from env, `allowCredentials=true` only for those origins,
  methods/headers enumerated (`SecurityConfig.java:88-99`).
- CSRF is disabled in the filter chain — appropriate here because auth is bearer-token + HttpOnly
  cookie with `SameSite` and strict origin allow-listing rather than session cookies. **Keep
  `COOKIE_SECURE=true` and `SameSite=Lax/Strict` in production** (§7-M2).

---

## 7. Findings & Remediation Status

No critical or high-severity exploitable issues were identified in the audited surfaces.
The items below are hardening/operational recommendations.

| ID | Severity | Finding | Status / Recommendation |
|---|---|---|---|
| H1 | Info (verified OK) | SSRF via custom AI endpoints | **Remediated/verified** — `CustomEndpointValidator` blocks non-HTTPS, credentials-in-URL, query/fragment smuggling, blocked hostnames, and all private/loopback/link-local/CGNAT/ULA/metadata addresses |
| H2 | Info (verified OK) | SSRF via GitHub URLs | **Remediated/verified** — `GitHubUrlParser` allow-lists `github.com` host and strict `{owner}/{repo}` shape |
| H3 | Low | DNS-rebinding TOCTOU between endpoint validation and provider connect | Accepted risk; optional future hardening: resolve-once + connect-to-validated-IP with TLS SNI/Host preserved, or short-TTL cache re-validation at call time |
| M1 | Low | Full stack traces logged for unexpected errors (`GlobalExceptionHandler:139`) | Restrict log-store access; consider sanitized production logging profile |
| M2 | Medium (config) | Cookie `Secure` defaults to `false` in `application.properties:29` (dev-friendly) | **Set `COOKIE_SECURE=true`** in every production environment; pair with HTTPS termination |
| M3 | Medium (config) | DB URL defaults include `useSSL=false` for local dev (`application.properties:8`) | Use TLS-enabled JDBC URL (`useSSL=true` / `sslMode`) in production; supply credentials via env only (already the pattern) |
| M4 | Low (config) | CORS default origin `http://localhost:5173` | Ensure `CORS_ALLOWED_ORIGINS` lists only real production origins (already env-driven) |
| M5 | Info | Spring Boot "generated security password" warnings in test logs | Expected in tests (auto-configured in-memory user); production uses the custom JWT filter chain — no action, informational only |
| M6 | Info | Vite chunk-size warning (`three-vendor` ≈ 846 kB) | Performance, not security; consider dynamic imports/code-splitting later |

**Authentication features — preserved and verified:** Email OTP registration/login, TOTP
enrollment/login/recovery-code flows, and password reset all remain implemented and covered
by tests (§8). No feature was removed or weakened during this audit.

---

## 8. Verification Evidence (2026-12-16)

### Backend — `mvn test` ✅ 63 tests, 0 failures, 0 errors, 0 skipped (17 suites)

| Suite | Tests | Result |
|---|---|---|
| `AiSecurityAndEncryptionTest` | 3 | ✅ |
| `ProviderHttpExecutorGeminiTest` | 4 | ✅ |
| `JavaSourceAnalyzerTest` | 2 | ✅ |
| `AiConfigurationIntegrationTest` | 4 | ✅ |
| `AiConversationIntegrationTest` | 5 | ✅ |
| `AnalysisIntegrationTest` | 2 | ✅ |
| `AuthAndUserIntegrationTest` | 12 | ✅ |
| `DocumentationIntegrationTest` | 2 | ✅ |
| `HealthControllerTest` | 1 | ✅ |
| `RepositoryIntegrationTest` | 6 | ✅ |
| `RepositoryRagChatIntegrationTest` | 2 | ✅ |
| `TotpAndRecoveryIntegrationTest` | 4 | ✅ |
| `EmailOtpServiceTest` | 4 | ✅ |
| `EmailValidationServiceTest` | 3 | ✅ |
| `GitHubUrlParserTest` | 4 | ✅ |
| `GmailSmtpOtpEmailSenderTest` | 3 | ✅ |
| `TotpServiceAndEncryptionTest` | 2 | ✅ |

Expected noise (non-failures): H2/Flyway version advisory, deliberate concurrent-quota
constraint violations inside `EmailOtpServiceTest`, and simulated SMTP failure categories in
`GmailSmtpOtpEmailSenderTest`.

### Frontend — `npm run build --prefix frontend` ✅
Vite production build succeeds (2,770 modules transformed, built in ~20s). Only the
informational chunk-size advisory (M6) is emitted.

### Key files audited
`backend/src/main/java/com/codeatlas/ai/CustomEndpointValidator.java` ·
`backend/src/main/java/com/codeatlas/service/GitHubUrlParser.java` ·
`backend/src/main/java/com/codeatlas/service/AiCredentialEncryptionService.java` ·
`backend/src/main/java/com/codeatlas/service/TotpEncryptionService.java` ·
`backend/src/main/java/com/codeatlas/service/RefreshCookieService.java` ·
`backend/src/main/java/com/codeatlas/security/SecurityConfig.java` ·
`backend/src/main/java/com/codeatlas/ai/rag/RepositoryRetrievalService.java` ·
`backend/src/main/java/com/codeatlas/dto/AiConfigurationResponse.java` ·
`backend/src/main/resources/application.properties` ·
`frontend/src/context/AuthContext.jsx` · `frontend/src/context/AiSessionContext.jsx` ·
`frontend/src/context/ThemeContext.jsx` · `frontend/src/services/apiClient.js`

---

## 9. Conclusion

CODEATLAS AI passes this security audit. SSRF defenses, AES-256-GCM encryption at rest,
parameterized data access, leak-free logging, and memory-only browser credential handling are
all implemented and test-verified, with Email OTP, Google Authenticator, and recovery-code
authentication fully preserved. Remaining actions are production-configuration hardening
(M2–M4) and optional defense-in-depth improvements (H3, M1).
