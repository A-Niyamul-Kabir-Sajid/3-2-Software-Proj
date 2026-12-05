# ClassSync

[![CI](https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj/actions/workflows/ci.yml)
![Live Demo](https://img.shields.io/badge/Live%20Demo-Pending%20E6-lightgrey)

A Progressive Web App for the CSE 3220 class workflow at KUET: **CRs** manage routines, notices, assignments, and forms; **Teachers** post subject-tagged assignments, files, and private/public comments; **Students** track deadlines, chat in real time, and query an AI (RAG) assistant; **Admins** govern users and roles.

**Repository:** [A-Niyamul-Kabir-Sajid/3-2-Software-Proj](https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj)

---

## Live URLs

| Service | URL | Status |
|---|---|---|
| **Render Frontend (PWA)** | *Pending E6 deployment* (`http://localhost:3000` locally) | Pending E6 |
| **Render Backend API** | *Pending E6 deployment* (`http://localhost:8080/api/v1` locally) | Pending E6 |
| **Swagger UI (OpenAPI)** | *Pending E6 deployment* (`http://localhost:8080/swagger-ui.html` locally) | Pending E6 |
| **Second Deployment** | *Pending E7 deployment* | Pending E7 |

---

## Team

| Role | Developer | Roll | GitHub | Epics Owned | PR Reviewer Role |
|---|---|---|---|---|---|
| **Dev1** | A. Niyamul Kabir Sajid | *TBD* | `@A-Niyamul-Kabir-Sajid` | E0, E1, E6 | Reviews and approves all team PRs |
| **Dev2** | Ahmed Kaif | *TBD* | `@beyonder486` | E2, E3, E8 | Reviews Dev1's PRs |
| **Dev3** | Md. Manjar Hossan | `2207029` | `@Manjar_2207029` | E4, E5, E7 | — |

---

## Features by Role

| Role | Capabilities |
|---|---|
| **ADMIN** | List/inspect users, assign or update roles (`ADMIN`, `CR`, `TEACHER`, `STUDENT`), enable/disable accounts, delete users (`AdminUserController`), and moderate subjects, notices, assignments, comments, uploaded files, and forms. |
| **CR** | Create/update/delete subjects, manage weekly routine slots with overlap detection and Memento undo, post/edit notices (pinned or unpinned), publish/close assignments, upload files, create external forms with deadlines, and confirm/undo AI assistant routine or notice actions. |
| **TEACHER** | Publish notices, create/edit/publish/close subject-tagged assignments, upload attachments (pdf/docx/pptx/png/jpg/zip), inspect student submission lists, view & reply to `TEACHER_ONLY` comments, create forms, and confirm/undo AI assistant actions. |
| **STUDENT** | Self-register (`STUDENT` or `CR`), view weekly routine and pinned/searchable notices, filter/sort published assignments (`due`, `newest`, `subject`, `pending`/`completed`), mark assignments and forms complete/submitted, post `PUBLIC` or private `TEACHER_ONLY` questions, download attachments, chat in real time *(E4, pending merge)*, and ask the AI RAG assistant. |

---

## Tech Stack

- **Backend:** Java 17, Spring Boot 3.3.5 (Web, Data JPA, Security, Validation, WebSocket/STOMP)
- **Auth & Security:** Stateless JWT (`jjwt` 0.12.6), BCrypt password hashing, `@EnableMethodSecurity` (`@PreAuthorize`), structured `ApiError` JSON responses
- **Database:** PostgreSQL 16 (dev/prod), H2 in-memory database (`test` profile)
- **API Docs:** `springdoc-openapi-starter-webmvc-ui` 2.6.0 (`/swagger-ui.html`)
- **AI (RAG) Assistant:** `LlmClient` adapter supporting Google Gemini API (`GEMINI_API_KEY` / `LLM_API_KEY`) with deterministic keyword-retrieval fallback
- **Frontend:** Vanilla HTML/CSS/JS Progressive Web App (`frontend/`), Service Worker offline shell cache (`frontend/sw.js`), single API client (`frontend/js/api.js`)
- **Testing & CI/CD:** JUnit 5, Mockito, Spring MockMvc (**115 tests**: 74 unit + 41 integration), GitHub Actions CI (`mvn -B clean verify`)
- **Infra & Observability *(E6 / E7)*:** Multi-stage Docker & `docker-compose`, Render deploy hook, Micrometer + Prometheus + Grafana

---

## Design Patterns

Verified against the current backend codebase under `backend/src/main/java/edu/kuet/classsync/`:

| Pattern | Implementation Classes | Epic | Why It Fits |
|---|---|---|---|
| **Builder** | `User.Builder`, `ApiError.Builder`, `Assignment.Builder` | E1, E3 | Clean, validated construction of immutable/complex domain and error objects. |
| **Strategy** | `PasswordPolicy` (`DefaultPasswordPolicy`), `CommentVisibilityStrategy` (`PublicVisibility`, `TeacherOnlyVisibility`), `AssignmentSortStrategy` (`DueDateSort`, `NewestSort`, `SubjectSort`, `AssignmentSortRegistry`), `Retriever` (`KeywordRetriever`) | E1, E3, E5 | Swappable validation, visibility filtering, sort ordering, and document retrieval rules without conditionals. |
| **Proxy** | `CachingRoutineServiceProxy` (`RoutineQueryService`); offline-aware `frontend/js/api.js` | E1, E2 | Transparently caches weekly routine reads and centralizes frontend auth/offline caching. |
| **Composite** | `RoutineComponent`, `WeekRoutine`, `DayRoutine`, `SlotLeaf`, `RoutineAssembler` | E2 | Models the hierarchical schedule Week → Day → Slot uniformly. |
| **Memento** | `RoutineMemento`, `RoutineCaretaker` | E2 | Snapshots routine slot state to support one-step CR undo (`POST /api/v1/routine/undo`). |
| **Factory Method** | `PostFactory` (`PostDraft`, `PostType`), `CommandFactory` | E3, E5 | Instantiates domain posts (`Notice`, `Assignment`, `ClassForm`) and assistant commands from parsed intents. |
| **State** | `AssignmentState` (`DraftState`, `PublishedState`, `ClosedState`, `AssignmentStateFactory`); `AssistantActionState` (`PendingState`, `AppliedState`, `CancelledState`, `UndoneState`, `AssistantActionStateFactory`) | E3, E5 | Enforces valid lifecycle transitions and operations per assignment or assistant action state. |
| **Chain of Responsibility** | `UploadValidator` (`FileNotEmptyValidator`, `FileSizeValidator`, `ContentTypeValidator`, `RoleValidator`), `UploadValidationChain` | E3 | Sequential, composable multipart upload checks with clear failure exceptions. |
| **Template Method** | `AbstractUploadHandler` (`AttachmentUploadHandler`) | E3 | Fixes the `final handle()` pipeline (`validate` → `store` → `persist` → `afterUpload`) while allowing custom persistence hooks. |
| **Abstract Factory** | `StorageFactory` (`LocalStorageFactory`, `CloudStorageFactory`, `FileStorage`, `UrlResolver`) | E3 | Pairs storage backends and URL resolvers cleanly (local disk active; cloud/S3 stubbed). |
| **Facade** | `UploadFacade`, `RagFacade` | E3, E5 | Hides multi-step upload validation/storage and RAG retrieval/LLM/action orchestration behind single entry points. |
| **Adapter** | `LlmClient` (`GeminiLlmAdapter`, `FallbackLlmClient`) | E5 | Unifies Google Gemini HTTP calls and deterministic offline fallback behind one `generate()` contract. |
| **Command** | `AssistantCommand` (`UpdateRoutineSlotCommand`, `CreateNoticeCommand`) | E5 | Encapsulates assistant-proposed mutations with persisted payloads, `execute()`, and `undo()`. |
| **Mediator & Observer** | `ChatRoom` & notice/assignment notification events *(pending E4 merge)* | E4 | Coordinates STOMP WebSocket broadcast sessions and decouples real-time event notifications. |

---

## Architecture, ER & CI/CD Diagrams

### Architecture Diagram

```mermaid
flowchart LR
    User["Browser / Installable PWA"] --> Static["Render Static Site (frontend/)"]
    User -->|"REST JSON (/api/v1/**)"| Api["Spring Boot 3 API (Controllers -> Services -> Repositories)"]
    User -.->|"STOMP WebSocket (/ws, E4)"| Api
    Api -->|"Spring Data JPA"| Db[("PostgreSQL 16 (H2 in test)")]
    Api -->|"UploadFacade"| Disk[("Upload Volume (app.upload.dir)")]
    Api -->|"LlmClient Adapter"| Gemini["Google Gemini API (or Fallback)"]
    Prom["Prometheus (E7)"] -->|"/actuator/prometheus"| Api
    Grafana["Grafana Dashboard (E7)"] --> Prom
    Actions["GitHub Actions CI/CD"] -->|"Deploy Hook (E6)"| Api
```

### Entity-Relationship Diagram

Generated from the JPA entities in `edu.kuet.classsync.*` (`chat_messages` shown for E4 pending merge):

```mermaid
erDiagram
    users {
        bigint id PK
        string name
        string email UK
        string password_hash
        boolean enabled
        timestamp created_at
        timestamp updated_at
    }
    roles {
        bigint id PK
        string name UK
    }
    user_roles {
        bigint user_id FK
        bigint role_id FK
    }
    subjects {
        bigint id PK
        string code UK
        string title
    }
    teacher_subjects {
        bigint subject_id FK
        bigint teacher_id FK
    }
    routine_slots {
        bigint id PK
        string day_of_week
        time start_time
        time end_time
        string room
        bigint subject_id FK
        bigint teacher_id FK
    }
    notices {
        bigint id PK
        string title
        text body
        boolean pinned
        bigint author_id FK
    }
    attachments {
        bigint id PK
        string original_name
        string stored_name UK
        string content_type
        bigint size_bytes
        string storage_type
        bigint uploaded_by_id FK
    }
    assignments {
        bigint id PK
        string title
        text description
        bigint subject_id FK
        bigint author_id FK
        timestamp due_at
        string link
        bigint attachment_id FK
        string status
    }
    submissions {
        bigint id PK
        bigint assignment_id FK
        bigint student_id FK
        timestamp completed_at
    }
    comments {
        bigint id PK
        bigint assignment_id FK
        bigint author_id FK
        string text
        string visibility
    }
    forms {
        bigint id PK
        string title
        text description
        string url
        timestamp deadline
        bigint author_id FK
    }
    form_responses {
        bigint id PK
        bigint form_id FK
        bigint student_id FK
        timestamp submitted_at
    }
    assistant_actions {
        bigint id PK
        bigint created_by_id FK
        string prompt
        string command_type
        text payload_json
        string status
        text result_json
    }
    chat_messages {
        bigint id PK
        bigint sender_id FK
        string content
        timestamp sent_at
    }

    users ||--o{ user_roles : has
    roles ||--o{ user_roles : assigned_to
    subjects ||--o{ teacher_subjects : taught_via
    users ||--o{ teacher_subjects : teaches
    subjects ||--o{ routine_slots : scheduled_in
    users ||--o{ routine_slots : teaches
    users ||--o{ notices : authors
    users ||--o{ attachments : uploads
    subjects ||--o{ assignments : tags
    users ||--o{ assignments : authors
    assignments |o--o| attachments : attaches
    assignments ||--o{ submissions : tracks
    users ||--o{ submissions : completes
    assignments ||--o{ comments : receives
    users ||--o{ comments : writes
    users ||--o{ forms : publishes
    forms ||--o{ form_responses : collects
    users ||--o{ form_responses : submits
    users ||--o{ assistant_actions : initiates
    users ||--o{ chat_messages : "sends (E4)"
```

### CI/CD Workflow Diagram

```mermaid
flowchart LR
    Feature["feature/* Branch"] -->|"Pull Request"| PrCheck["CI: mvn -B clean verify (JDK 17, 115 tests)"]
    PrCheck -->|"Dev1 Approval (Dev2 for Dev1)"| Develop["develop Branch"]
    Develop -->|"Release PR"| MainCheck["CI: Build, Test & Docker Image (E6)"]
    MainCheck -->|"Merge to main"| Deploy["GitHub Actions -> Render Deploy Hook (E6)"]
    Deploy --> Render["Live Render Services"]
```

---

## API Overview

Full request/response schemas, query parameters, error codes, and `curl` examples are in [`docs/API.md`](docs/API.md). Interactive documentation is available at `/swagger-ui.html`.

| Module | Base Path | Key Endpoints | Roles | Key Status Codes |
|---|---|---|---|---|
| **Common** | `/api/v1/health` | `GET` health check | Public | `200` |
| **Auth (E1)** | `/api/v1/auth` | `POST /register`, `POST /login`, `POST /logout`, `GET /me` | Public / Authenticated | `200`, `201`, `204`, `400`, `401`, `403`, `409` |
| **Admin Users (E1)** | `/api/v1/admin/users` | `GET` list/detail, `PUT /{id}/roles`, `PATCH /{id}/status`, `DELETE /{id}` | `ADMIN` | `200`, `204`, `400`, `401`, `403`, `404` |
| **Subjects (E2)** | `/api/v1/subjects` | `GET` list/detail, `POST`, `PUT /{id}`, `DELETE /{id}` | All read; `CR`, `ADMIN` write | `200`, `201`, `204`, `400`, `401`, `403`, `404`, `409` |
| **Routine (E2)** | `/api/v1/routine` | `GET /routine`, `GET /slots/{id}`, `POST /slots`, `PUT /slots/{id}`, `DELETE /slots/{id}`, `POST /undo` | All read; `CR` write/undo | `200`, `201`, `204`, `400`, `401`, `403`, `404`, `409` |
| **Notices (E2)** | `/api/v1/notices` | `GET` paginated + search `q`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` | All read; `CR`, `TEACHER` create; author/`ADMIN` edit/delete | `200`, `201`, `204`, `400`, `401`, `403`, `404` |
| **Assignments (E3)** | `/api/v1/assignments` | `GET` (filter/sort), `GET /{id}`, `POST`, `PUT /{id}`, `POST /{id}/publish`, `POST /{id}/close`, `DELETE /{id}`, `POST/DELETE /{id}/complete`, `GET /{id}/submissions` | `TEACHER`, `CR` author; `STUDENT` complete | `200`, `201`, `204`, `400`, `401`, `403`, `404`, `409` |
| **Comments (E3)** | `/api/v1` | `GET /assignments/{id}/comments`, `POST /assignments/{id}/comments`, `DELETE /comments/{id}` | Authenticated; author/`ADMIN` delete | `200`, `201`, `204`, `400`, `401`, `403`, `404` |
| **Files (E3)** | `/api/v1/files` | `POST` multipart upload, `GET /{id}` download, `DELETE /{id}` | `TEACHER`, `CR` upload; Authenticated download | `200`, `201`, `204`, `400`, `401`, `403`, `404` |
| **Forms (E3)** | `/api/v1/forms` | `GET` (`status`), `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}`, `POST/DELETE /{id}/submit` | `CR`, `TEACHER` create; `STUDENT` submit | `200`, `201`, `204`, `400`, `401`, `403`, `404`, `409` |
| **AI Assistant (E5)** | `/api/v1/assistant` | `POST /ask`, `GET /actions`, `POST /actions/{id}/confirm`, `POST /actions/{id}/cancel`, `POST /actions/{id}/undo` | Authenticated ask/cancel; `CR`, `TEACHER` confirm/undo/list | `200`, `400`, `401`, `403`, `404`, `409`, `503` |
| **Chat (E4)** | `/api/v1/chat`, `/ws` | *Pending E4 merge into `develop`* | Authenticated | — |

---

## Run Locally

### 1. With Docker Compose *(E6)*

```bash
cp .env.example .env
# Edit .env with strong DB_PASSWORD, JWT_SECRET (>= 32 chars), and ADMIN_PASSWORD
docker compose up --build
```

Once healthy:
- **Frontend PWA (Nginx):** `http://localhost:3000`
- **Backend REST API:** `http://localhost:8080/api/v1`
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **Prometheus *(E7)*:** `http://localhost:9090`
- **Grafana *(E7)*:** `http://localhost:3001`

> **Note:** `backend/Dockerfile` compiles the JAR with `-DskipTests` because automated unit and integration tests run in GitHub Actions CI before any image or deployment proceeds.

### 2. Without Docker

#### Option A — Quick In-Memory H2 *(no PostgreSQL installation required)*
```powershell
# Terminal 1: Backend (H2 test profile; optional --app.demo-data=true seeds demo accounts & data)
cd backend
mvn spring-boot:test-run "-Dspring-boot.run.profiles=test"

# Terminal 2: Frontend static server
cd frontend
npx serve -l 3000 .
```
Default test admin when running the `test` profile without `--app.demo-data=true`: `admin@test.local` / `admin12345`.

#### Option B — Local PostgreSQL (`dev` profile)
Ensure PostgreSQL 16 is running with a `classsync` database, set the variables from [`.env.example`](.env.example), and run:
```powershell
cd backend
mvn spring-boot:run
```
Serve `frontend/` on `http://localhost:3000` (`npx serve -l 3000 .`).

### 3. Running Tests

```powershell
cd backend
mvn clean verify
```
Runs the full JUnit 5 + Mockito + Spring MockMvc suite against H2 (**117 tests total: 73 unit + 44 integration**). Surefire configures `-Dnet.bytebuddy.experimental=true` in `backend/pom.xml` so Mockito/ByteBuddy also works if developers run a newer local JDK than Java 17.

---

## Environment Variables

All secrets and environment-specific settings are supplied via environment variables (no credentials committed in git; see [`.env.example`](.env.example) and [`backend/src/main/resources/application.properties`](backend/src/main/resources/application.properties)):

| Name | Purpose | Example / Default | Required |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Active Spring profile (`dev`, `prod`, `test`) | `prod` (default `dev`) | Prod / Docker |
| `PORT` | HTTP port bound by Spring Boot (set by Render) | `8080` | No |
| `DB_NAME` | PostgreSQL database name used by `docker-compose.yml` | `classsync` | Docker |
| `DB_URL` | JDBC connection URL for PostgreSQL | `jdbc:postgresql://db:5432/classsync` | Yes (`dev`/`prod`) |
| `DB_USERNAME` | PostgreSQL username | `classsync` | Yes (`dev`/`prod`) |
| `DB_PASSWORD` | PostgreSQL password | `change-me` | Yes (`dev`/`prod`) |
| `JWT_SECRET` | HMAC-SHA signing key (>= 32 chars) | `replace-with-32+-char-random-secret` | Yes |
| `JWT_EXPIRATION_MINUTES` | JWT token lifetime in minutes | `120` | No |
| `ADMIN_EMAIL` | Seeded initial `ADMIN` email | `admin@classsync.local` | No |
| `ADMIN_PASSWORD` | Password for initial `ADMIN` seed (skipped if blank) | `change-me-123` | Recommended |
| `CORS_ALLOWED_ORIGIN` | Comma-separated allowed frontend origins | `http://localhost:3000` | Yes in prod |
| `UPLOAD_DIR` | Directory where `LocalFileStorage` saves uploads | `./uploads` (`/app/uploads` in Docker) | No |
| `UPLOAD_MAX_SIZE_MB` | Application-level max file upload size in MB | `10` | No |
| `STORAGE_TYPE` | Storage factory selector (`local` or future `cloud`) | `local` | No |
| `LLM_API_KEY` | Google Gemini API key (blank enables offline fallback) | *(empty)* | No |
| `LLM_MODEL` | Gemini model identifier | `gemini-flash-latest` | No |
| `LLM_BASE_URL` | Gemini REST API base URL | `https://generativelanguage.googleapis.com` | No |
| `DEMO_DATA` | Enables `DemoDataSeeder` (`app.demo-data`) on startup | `false` (`true` for demo only) | No |

---

## Git Workflow & CI/CD

### Branching & Review Process
Defined in [`docs/GIT_WORKFLOW.md`](docs/GIT_WORKFLOW.md):
- Protected branches: `main` (production releases only) and `develop` (integration branch). Direct pushes to `main` are blocked.
- Feature branches follow `feature/E<n>-<slug>` branched from `develop` and merged back via Pull Request.
- Every PR requires **1 approval** (**Dev1** reviews all PRs; **Dev2** reviews **Dev1**'s PRs) and a green CI `build-and-test` status check.
- Commits follow **Conventional Commits** (`feat(...)`, `fix(...)`, `docs(...)`, `ci(...)`, `test(...)`).

> **Branch Protection Screenshot:** *Add GitHub Settings → Branches protection screenshot here once final E6 release check is captured.*

### CI/CD Pipeline
Configured in [`.github/workflows/ci.yml`](.github/workflows/ci.yml):
1. **`build-and-test`** *(PRs to `develop`/`main` and pushes to `develop`/`main`)*: Sets up Temurin JDK 17 with Maven cache, runs `mvn -B clean verify` against H2, and uploads `backend/target/surefire-reports/`.
2. **`docker-build`** *(E6)*: Runs after `build-and-test` succeeds to verify `backend/Dockerfile` builds cleanly.
3. **`deploy`** *(E6, `push` to `main` only)*: Calls Render deploy hooks stored in GitHub Actions Secrets (`RENDER_DEPLOY_HOOK_URL`, `RENDER_FRONTEND_DEPLOY_HOOK_URL`) and polls `/api/v1/health`.
- **Why Render Auto-Deploy is Off:** Disabling Render's automatic branch watcher ensures production only redeploys after GitHub Actions passes all 117 tests and builds the Docker image on `main`.

---

## Demo Mode & 15-Minute Demo Script

Setting `DEMO_DATA=true` (`--app.demo-data=true`) activates [`DemoDataSeeder`](backend/src/main/java/edu/kuet/classsync/common/config/DemoDataSeeder.java), which idempotently seeds 5 demo accounts (password **`DemoPass123!`**, **demo only** — keep disabled in normal production):
- `admin@classsync.demo` (`ADMIN`) · `cr@classsync.demo` (`CR`) · `teacher@classsync.demo` (`TEACHER`) · `student1@classsync.demo` (`STUDENT`) · `student2@classsync.demo` (`STUDENT`)
- Plus 3 subjects (`CSE 3220`, `CSE 3201`, `CSE 3207`), 6 weekly routine slots, 3 notices, 3 assignments (`2 PUBLISHED` + `1 DRAFT`), 1 submission, 2 comments (`PUBLIC` + `TEACHER_ONLY`), and 1 form.

Full 15-minute presenter rundown and talking points: **[`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md)**.

---

## Documentation
- [docs/PROJECT_GUIDELINE.md](docs/PROJECT_GUIDELINE.md) — CSE 3220 requirements & marking rubric
- [docs/TEAM_PLAN.md](docs/TEAM_PLAN.md) — Epics, stories, DB tables, pattern map & test quota
- [docs/epics/](docs/epics/) — Detailed specs per epic & shared conventions
- [docs/agent.md](docs/agent.md) — AI/developer rules, epic status board & test count tracker
- [docs/GIT_WORKFLOW.md](docs/GIT_WORKFLOW.md) — Branching, commit conventions, PR & review rules
- [docs/API.md](docs/API.md) — Full REST API reference & `curl` examples
- [docs/DEMO_SCRIPT.md](docs/DEMO_SCRIPT.md) — 15-minute presentation script & demo checklist
