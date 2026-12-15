# CODEATLAS AI

**Navigate the Code. Understand the System.**

CODEATLAS AI is an AI-powered codebase intelligence and developer-onboarding platform for Java / Spring Boot repositories. Connect a repository, and CODEATLAS parses its Java sources with JavaParser, extracts an architecture graph, and lets you explore files, symbols, and relationships — then ask repository-grounded questions with your own AI provider keys (BYOK) via RAG retrieval, or generate structured documentation.

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.5-6DB33F?style=flat-square&logo=springboot)
![React](https://img.shields.io/badge/React-18-61DAFB?style=flat-square&logo=react)
![Tailwind CSS](https://img.shields.io/badge/Tailwind_CSS-3.x-06B6D4?style=flat-square&logo=tailwindcss)
![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?style=flat-square&logo=mysql)

---

## Table of Contents

- [Features](#features)
- [Architecture](#architecture)
- [Technology Stack](#technology-stack)
- [Prerequisites](#prerequisites)
- [Local Setup](#local-setup)
- [Environment Variables](#environment-variables)
- [API Overview](#api-overview)
- [Project Structure](#project-structure)
- [Security Design](#security-design)
- [Testing](#testing)
- [Documentation](#documentation)

---

## Features

- **Repository ingestion** — connect a GitHub repository, ingest and store its Java files locally.
- **Static analysis** — JavaParser-based AST analysis producing files, type symbols, and code relationships (extends, implements, depends-on).
- **Architecture explorer** — interactive XYFlow graph rendering classes, interfaces, enums, packages, and their relationships.
- **Code explorer** — file tree, source preview, and symbol navigation synced with the graph.
- **AI chat with RAG** — repository-scoped conversations that retrieve relevant code snippets and inject them (citation-grounded) into the prompt. Supports streaming via SSE.
- **BYOK AI providers** — bring your own API keys for OpenAI, Anthropic, Google Gemini, DeepSeek, Groq, OpenRouter, and custom OpenAI-compatible endpoints. Keys are AES-256 encrypted at rest.
- **Documentation generator** — generate structured developer docs (README, architecture guides, etc.) per repository from analysis context.
- **Secure authentication** — email OTP registration, JWT access tokens, rotating HttpOnly refresh cookies, password reset via OTP, and change-password flows.

---

## Architecture

```mermaid
flowchart LR
    subgraph FE["Frontend (React 18 / Vite)"]
        UI[Pages & Components<br/>Dashboard, Explorer, AI Chat]
        SVC[services/ — Axios apiClient<br/>single-flight refresh]
        UI --> SVC
    end

    subgraph BE["Backend (Spring Boot 3.4.5 / Java 21)"]
        CTRL[Controllers<br/>Auth, Users, Repositories,<br/>Analysis, AI, Documentation]
        SEC[Spring Security<br/>JWT + Refresh rotation]
        ANA[JavaParser Analysis<br/>files · symbols · relationships]
        RAG[RAG Retrieval<br/>RepositoryContextRetriever]
        AI[AI Providers<br/>BYOK HTTP executors]

        CTRL --> SEC
        CTRL --> ANA
        CTRL --> RAG --> AI
    end

    DB[(MySQL 8<br/>Flyway migrations)]
    EXT[External AI APIs<br/>OpenAI · Anthropic · Gemini · ...]

    SVC -->|HTTPS / JSON + SSE| CTRL
    BE --> DB
    AI --> EXT
```

Request flow for the AI chat (RAG):

```mermaid
sequenceDiagram
    actor User
    participant FE as Frontend
    participant BE as Backend
    participant DB as MySQL
    participant AI as AI Provider

    User->>FE: Ask a question about the repo
    FE->>BE: POST /api/v1/ai/conversations/{id}/messages/stream
    BE->>DB: Retrieve relevant files/symbols (ranked, capped)
    BE->>AI: Prompt + retrieved context + citations
    AI-->>BE: Streamed tokens (SSE)
    BE-->>FE: Deltas → done event
    FE-->>User: Render answer with cited files
```

---

## Technology Stack

### Frontend

| Area | Technology |
| --- | --- |
| UI framework | React 18 (JavaScript / JSX) |
| Build tool | Vite |
| Styling | Tailwind CSS |
| Routing | React Router |
| HTTP | Axios (credentialed, single-flight token refresh) |
| Icons / motion | Lucide React, Framer Motion, GSAP |
| Visualization | XYFlow (`@xyflow/react`), Three.js (`@react-three/fiber`) |

### Backend

| Area | Technology |
| --- | --- |
| Runtime | Java 21, Spring Boot 3.4.5, Maven |
| Web / security | Spring Web, Spring Security, Spring Validation, Actuator |
| Persistence | Spring Data JPA / Hibernate (`validate`), MySQL 8, Flyway |
| Auth | JJWT 0.12.6 (HS256), BCrypt, HttpOnly refresh cookies |
| Analysis | JavaParser (`javaparser-core`) |
| Mail | Spring Mail (SMTP) for email OTP delivery |
| Testing | JUnit 5, Spring Boot Test, Security Test, H2 in MySQL mode |

---

## Prerequisites

- **Java 21** (JDK)
- **Maven 3.9+**
- **Node.js 18+** and npm
- **MySQL 8** running locally (or reachable via `DB_URL`)
- Optional: a Gmail account with an **App Password** for OTP email delivery; your own AI provider API key(s) for BYOK chat/documentation.

---

## Local Setup

### 1. Database

Create the schema (or rely on `createDatabaseIfNotExist=true` in `DB_URL`):

```sql
CREATE DATABASE IF NOT EXISTS codeatlas_db;
```

Flyway applies all migrations automatically on backend startup (`backend/src/main/resources/db/migration/V1__…V10__…`).

### 2. Backend

```bash
cd backend
# Copy the template and fill in your secrets (never commit the real file)
cp .env.example .env
# On Windows PowerShell, export variables instead:
#   $env:DB_URL="jdbc:mysql://localhost:3306/codeatlas_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
#   $env:DB_USERNAME="root"; $env:DB_PASSWORD="your_mysql_password"
#   $env:JWT_SECRET="replace-with-a-secure-random-256-bit-secret-key-minimum-32-chars"
#   $env:CODEATLAS_CREDENTIAL_ENCRYPTION_KEY="replace-with-a-base64-encoded-32-byte-aes-256-key"
mvn spring-boot:run
```

The API starts on `http://localhost:8080`. Verify with `GET /api/v1/health`.

### 3. Frontend

```bash
cd frontend
cp .env.example .env   # VITE_API_BASE_URL=http://localhost:8080
npm install
npm run dev
```

Open `http://localhost:5173`.

Production build:

```bash
cd frontend
npm run build
```

---

## Environment Variables

See [`backend/.env.example`](backend/.env.example) and [`frontend/.env.example`](frontend/.env.example). **Never commit real `.env` files** — they are excluded via `.gitignore`.

### Backend

```env
SERVER_PORT=8080

# MySQL 8
DB_URL=jdbc:mysql://localhost:3306/codeatlas_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
DB_USERNAME=root
DB_PASSWORD=your_mysql_password

# JWT (minimum 32 characters / 256-bit for HS256)
JWT_SECRET=replace-with-a-secure-random-256-bit-secret-key-minimum-32-chars
JWT_ACCESS_EXPIRATION_MS=900000
JWT_REFRESH_EXPIRATION_MS=604800000

# CORS & cookies
CORS_ALLOWED_ORIGINS=http://localhost:5173
COOKIE_SECURE=false
COOKIE_SAME_SITE=Lax
COOKIE_PATH=/api/v1/auth

# BYOK credential encryption — generate with: openssl rand -base64 32
CODEATLAS_CREDENTIAL_ENCRYPTION_KEY=replace-with-a-base64-encoded-32-byte-aes-256-key

# Email OTP via Gmail SMTP (STARTTLS, port 587) — use a Gmail App Password
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=your-gmail-address@gmail.com
MAIL_APP_PASSWORD=replace-with-your-16-char-gmail-app-password
MAIL_FROM_NAME=CODEATLAS AI
MAIL_ENABLED=true
```

### Frontend

```env
VITE_API_BASE_URL=http://localhost:8080
```

---

## API Overview

All endpoints are under `/api/v1`. Unless noted, endpoints require a Bearer JWT access token.

### Health

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| `GET` | `/health` | Public | Service liveness (`status`, `service`, `version`, `phase`, `timestamp`) |

### Authentication & users

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| `POST` | `/auth/register` | Public | Start registration (sends email OTP) |
| `POST` | `/auth/register/verify` | Public | Verify OTP and create the account |
| `POST` | `/auth/login` | Public | Login; sets HttpOnly refresh cookie |
| `POST` | `/auth/forgot-password` | Public | Request password-reset OTP |
| `POST` | `/auth/forgot-password/verify` | Public | Verify reset OTP |
| `POST` | `/auth/forgot-password/reset` | Public | Reset password with verified token |
| `POST` | `/auth/otp/resend` | Public | Resend an OTP (registration or reset) |
| `POST` | `/auth/refresh` | Cookie | Rotate refresh token, issue new access token |
| `POST` | `/auth/logout` | Cookie / Public | Revoke refresh token, clear cookie |
| `GET` | `/users/me` | Bearer | Current user profile |
| `PATCH` | `/users/me` | Bearer | Update profile name |
| `POST` | `/users/me/change-password` | Bearer | Change password |

### Repositories & analysis

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| `POST` | `/repositories` | Bearer | Connect a repository |
| `GET` | `/repositories` | Bearer | List the user's repositories |
| `GET` | `/repositories/{id}` | Bearer | Repository details |
| `GET` | `/repositories/{id}/files` | Bearer | Stored repository files |
| `GET` | `/repositories/{id}/files/{fileId}` | Bearer | Single file content |
| `DELETE` | `/repositories/{id}` | Bearer | Delete a repository |
| `POST` | `/repositories/{id}/analyze` | Bearer | Run JavaParser analysis |
| `GET` | `/repositories/{id}/analysis` | Bearer | Latest analysis run |
| `GET` | `/repositories/{id}/analysis/{analysisId}` | Bearer | Analysis run by ID |
| `GET` | `/repositories/{id}/analysis/{analysisId}/files` | Bearer | Analyzed Java files (paginated) |
| `GET` | `/repositories/{id}/analysis/{analysisId}/symbols` | Bearer | Code symbols (paginated) |
| `GET` | `/repositories/{id}/analysis/{analysisId}/relationships` | Bearer | Code relationships (paginated) |

### AI configuration (BYOK) & conversations

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| `GET` | `/ai/repositories` | Bearer | Repositories available for AI chat |
| `GET` | `/ai/providers` | Bearer | Supported provider catalogue |
| `GET` | `/ai/configurations` | Bearer | The user's provider configurations (keys masked) |
| `POST` | `/ai/configurations` | Bearer | Create a configuration (key encrypted at rest) |
| `PUT` | `/ai/configurations/{id}` | Bearer | Update a configuration |
| `DELETE` | `/ai/configurations/{id}` | Bearer | Delete a configuration |
| `POST` | `/ai/providers/test` | Bearer | Test a provider connection |
| `GET` | `/ai/conversations` | Bearer | List conversations |
| `POST` | `/ai/conversations` | Bearer | Create a conversation |
| `GET` | `/ai/conversations/{id}` | Bearer | Conversation details |
| `PATCH` | `/ai/conversations/{id}` | Bearer | Rename a conversation |
| `POST` | `/ai/conversations/{id}/repository-context` | Bearer | Bind a repository context |
| `DELETE` | `/ai/conversations/{id}` | Bearer | Delete a conversation |
| `GET` | `/ai/conversations/{id}/messages` | Bearer | Conversation messages |
| `POST` | `/ai/conversations/{id}/messages` | Bearer | Send a message (synchronous completion) |
| `POST` | `/ai/conversations/{id}/messages/stream` | Bearer | Send a message; streamed over SSE |

### Documentation

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| `GET` | `/repositories/{id}/documents` | Bearer | List generated documents |
| `POST` | `/repositories/{id}/documents/generate` | Bearer | Generate a document (uses the user's BYOK config) |
| `DELETE` | `/repositories/{id}/documents/{documentId}` | Bearer | Delete a document |

---

## Project Structure

```text
.
├── backend/
│   ├── pom.xml
│   ├── .env.example
│   └── src/
│       ├── main/java/com/codeatlas/
│       │   ├── ai/            # Provider registry, HTTP executors, RAG retrieval, doc context
│       │   ├── analysis/      # JavaParser source analysis
│       │   ├── config/        # CORS and application configuration
│       │   ├── controller/    # REST controllers (Auth, Users, Repositories, Analysis, AI, Docs, Health)
│       │   ├── dto/           # Request/response records
│       │   ├── entity/        # JPA entities
│       │   ├── exception/     # Domain exceptions + global handler
│       │   ├── repository/    # Spring Data repositories
│       │   ├── security/      # JWT filter, SecurityConfig
│       │   └── service/       # Auth, OTP, AI conversation, documentation services
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/migration/  # Flyway V1–V10
│       └── test/java/com/codeatlas/
├── frontend/
│   ├── package.json
│   ├── vite.config.js
│   └── src/
│       ├── App.jsx            # Routes (public + ProtectedRoute-guarded)
│       ├── components/        # auth, architecture, explorer, repositories, workspace, common
│       ├── context/           # AuthContext, ThemeContext, WorkspaceContext, AiSession
│       ├── data/              # Sample workspace dataset
│       ├── hooks/             # useBackendHealth, …
│       ├── layouts/           # MainLayout
│       ├── pages/             # Landing, Dashboard, RepositoryDetail, AiChat, AiSettings, …
│       ├── services/          # apiClient, authService, repositoryService, analysisService, aiChatService, …
│       └── utils/             # cn, formatters, architectureGraphMapper
└── docs/
    ├── AUTHENTICATION.md
    └── PROJECT_ARCHITECTURE.md
```

Frontend routes: `/` (landing), `/docs`, `/sign-in`, `/register`, `/forgot-password`, `/workspace/sample` (public demo), and protected `/dashboard`, `/repositories/:id`, `/ai/chat`, `/settings/ai`, `/profile`.

---

## Security Design

- **Passwords:** BCrypt hashes only; never logged or returned in payloads.
- **Access tokens:** short-lived HS256 JWTs (default 15 min), held in memory by the frontend and sent as `Authorization: Bearer`.
- **Refresh tokens:** 256-bit opaque tokens stored as SHA-256 hashes, delivered in an `HttpOnly` cookie scoped to `/api/v1/auth`, rotated on every refresh, with reuse detection (presenting a revoked token revokes the user's whole token family).
- **Email OTP:** hashed challenges with expiry, resend cooldown, per-email daily quota, max verify attempts, and disposable-domain rejection.
- **BYOK keys:** AES-256-GCM encryption with `CODEATLAS_CREDENTIAL_ENCRYPTION_KEY`; keys are masked in API responses and never exposed to the client after creation.
- **Configuration:** all secrets come from environment variables; `.env` files are git-ignored and only `.env.example` templates are committed.
- **CORS:** environment-driven allowlist (`CORS_ALLOWED_ORIGINS`) for credentialed requests.

---

## Testing

Backend tests run against an isolated H2 database in MySQL mode with Flyway migrations — no local MySQL required:

```bash
cd backend
mvn test
```

The suite covers authentication & OTP, repositories, analysis, AI configuration/conversations (including RAG and SSE streaming), documentation generation, JavaParser analysis, GitHub URL parsing, and Gmail SMTP sending.

You can also sanity-check the frontend production build:

```bash
cd frontend
npm run build
```

---

## Documentation

- [Authentication & security guide](docs/AUTHENTICATION.md)
- [Project architecture](docs/PROJECT_ARCHITECTURE.md)

---

*CODEATLAS AI — codebase intelligence for Java / Spring Boot systems.*
