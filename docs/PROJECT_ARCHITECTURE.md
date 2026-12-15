# CODEATLAS AI — Project Architecture

## 1. Architectural Overview

CODEATLAS AI uses a monorepo layout separating the React single-page application (`frontend/`) from the Spring Boot service (`backend/`).

```text
+-----------------------------------+        HTTP / JSON         +-----------------------------------+
|  Frontend (React + Vite + TW)     |  ----------------------->  |  Backend (Spring Boot 3.4 / Java) |
|  - Landing & Docs Pages           |     /api/v1/health         |  - HealthController               |
|  - /workspace/sample (Mock Data)  |     (Axios + Vite Proxy)   |  - WebConfig (CORS)               |
|  - services/ + context/           |                            |  - Actuator + JPA/MySQL 8        |
+-----------------------------------+                            +-----------------------------------+
```

## 2. Frontend Organization (`frontend/src/`)

| Directory | Responsibility |
| --- | --- |
| `layouts/` | Shared page chrome (`MainLayout`) wrapping `Navbar`, `<Outlet />`, and optional `Footer`. |
| `pages/` | Route-level views (`LandingPage`, `SampleWorkspacePage`, `DocumentationPage`, `SignInPage`, `NotFoundPage`). |
| `components/common/` | Reusable primitives (`Button`, `Badge`, `StatusIndicator`). |
| `components/landing/` | Landing page sections (`HeroSection`, `ProductPreviewSection`, `FeaturesSection`, `HowItWorksSection`, `TechStackSection`). |
| `components/workspace/` | Interactive sample workspace panes (`WorkspaceHeader`, `FileExplorerPanel`, `ArchitectureGraphPanel`, `CodePreviewPanel`, `AiAssistantPanel`). |
| `context/` | `WorkspaceContext` coordinates selected file and architecture node synchronization across workspace panels. |
| `services/` | `apiClient.js` (Axios), `healthService.js`, and `workspaceService.js` isolate data fetching from UI components. |
| `hooks/` | `useBackendHealth.js` checks `/api/v1/health` asynchronously without blocking standalone preview mode. |
| `data/` | `sampleOrderManagementRepo.js` provides the preloaded Order Management System sample dataset. |
| `utils/` | Pure helpers (`cn.js`, `formatters.js`). |

## 3. Backend Organization (`backend/src/main/java/com/codeatlas/`)

| Package / Class | Responsibility |
| --- | --- |
| `CodeAtlasApplication` | Spring Boot entry point. |
| `config.WebConfig` | Environment-driven CORS policy for `/api/**` routes. |
| `controller.HealthController` | Exposes `GET /api/v1/health` returning operational status, service name, version, phase, and UTC timestamp. |
| `dto.HealthResponse` | Immutable Java 21 `record` representing the health response payload. |

### Database & Persistence Strategy

`backend/pom.xml` uses MySQL 8 (`mysql-connector-j`), Spring Data JPA, Hibernate `validate`, and Flyway migrations configured exclusively via environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`). Automated tests run against an isolated H2 in-memory database configured in `MODE=MySQL` with Flyway enabled.

## 4. Integration Path

1. **Repository Ingestion API:** `workspaceService.js` resolves `SAMPLE_ORDER_REPO` for the zero-auth demo. Repository analysis is available via `POST /api/v1/repositories/{id}/analyze` and `GET /api/v1/repositories/{id}/analysis` through `apiClient.js` while keeping `/workspace/sample` available as a zero-auth demo.
2. **AST & Dependency Extraction:** Backend analysis services parse Java source trees using JavaParser and persist repository nodes/edges via Spring Data JPA repositories in MySQL 8.
3. **AI Codebase Assistant:** `AiAssistantPanel.jsx` streams or fetches cited answers from AI endpoints backed by indexed code chunks via RAG retrieval.
