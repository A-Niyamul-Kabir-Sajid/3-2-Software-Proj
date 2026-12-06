# ClassSync

[![CI](https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-17-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue)
![Tests](https://img.shields.io/badge/Tests-188%20passing-success)

ClassSync is a multi-classroom Progressive Web App built for the **CSE 3220 (Software Engineering Lab)** workflow at KUET. It unifies section-scoped class routines, notices, assignments, external forms, live polls, threaded public/private discussions, real-time STOMP classroom chat and notifications, per-classroom Google Drive storage, and a grounded AI (RAG) assistant behind role-based access control.

**Repository:** [A-Niyamul-Kabir-Sajid/3-2-Software-Proj](https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj)

---

## Live URLs & Endpoints

| Service | Production (Render) | Local Development | Notes |
|---|---|---|---|
| **Backend API** | `https://classsync-api-86ns.onrender.com/api/v1` | `http://localhost:8080/api/v1` | Configured in [`frontend/js/config.js`](frontend/js/config.js) |
| **Health Check** | `https://classsync-api-86ns.onrender.com/api/v1/health` | `http://localhost:8080/api/v1/health` | Public `GET` returning `{"status":"UP"}` |
| **Actuator Health / Info** | `https://classsync-api-86ns.onrender.com/actuator/health` | `http://localhost:8080/actuator/health` | Public probes (`/actuator/health/**`, `/actuator/info`); `/actuator/prometheus` uses HTTP Basic |
| **Swagger UI (OpenAPI)** | `https://classsync-api-86ns.onrender.com/swagger-ui.html` | `http://localhost:8080/swagger-ui.html` | Interactive API docs (`springdoc-openapi`) |
| **Frontend PWA** | *Pending final static-site URL* | `http://localhost:3000` | Served via Nginx in Docker or `npx serve frontend` |
| **Prometheus** | *(Docker Compose local stack)* | `http://localhost:9090` | Scrapes `app:8080/actuator/prometheus` (`Status → Targets` = `UP`) |
| **Grafana** | *(Docker Compose local stack)* | `http://localhost:3001` | Preloaded **ClassSync** dashboard (6 live panels) |
| **Second Deployment** | *Pending second cloud URL (E7-S4)* | — | Same Docker image; verify `/api/v1/health` returns `{"status":"UP"}` |

---

## Team

| Role | Developer | Roll | GitHub | Epics Owned | PR Review Role |
|---|---|---|---|---|---|
| **Dev1** | A. Niyamul Kabir Sajid | *TBD* | `@A-Niyamul-Kabir-Sajid` | E0, E1, E6, E14-E16 | Code owner; reviews and approves all team PRs |
| **Dev2** | Ahmed Kaif | *TBD* | `@beyonder486` | E2, E3, E8, E11–E13 | Reviews Dev1's PRs |
| **Dev3** | Md. Manjar Hossan | `2207029` | `@Manjar_2207029` | E4, E5, E7 | — |

---

## Key Capabilities & Features by Role

### Platform Highlights
- **Multi-Classroom & Section Onboarding:** Create isolated classrooms, join via rotatable CR-approved student keys or expiring single-use teacher invitation tokens, appoint classroom representatives, and select a section.
- **Section Routines, Exceptions & Selective Copy:** Manage per-section weekly timetables with dated single-occurrence `CANCELLED`/`RESCHEDULED` overrides, cross-section teacher conflict flags, `WEEK`/`DAY`/`SLOTS` selective copy with clash preview, and persistent atomic Memento undo/redo.
- **Shared Classroom Feed, Teaching Workspace & Polls:** Browse a deduplicated classroom feed (`/feed`) or a personal `My Teaching` workspace (`/teaching`), tag posts with multi-section and `0..N` subject labels, create typed cross-post references, archive items, enforce strict teacher authorship locks (`ClassroomAuthorshipGuard`), and run classroom polls (`ANONYMOUS` or `NAMED` × `AFTER_VOTE` or `AFTER_CLOSE`).
- **Threaded Public & Private Assignment Discussions:** Reply in nested assignment comment threads with server-enforced visibility narrowing (`PUBLIC` → `PRIVATE` → narrower `PRIVATE`), explicit `comment_recipients`, and per-viewer filtered counts and search.
- **Real-Time Classroom Chat & Live Notifications:** Communicate over WebSocket/STOMP (`/ws`) with JWT + approved-membership enforcement, online presence tracking, `clientMessageId` deduplication, `?afterId=` reconnect catch-up, and `AFTER_COMMIT` live toast notifications (routing private thread alerts exclusively to `/user/queue/notifications`).
- **Classroom-Scoped AI (RAG) Assistant:** Ask grounded questions over classroom notices, published assignments, and routines (excluding comments and other teachers' drafts) via Google Gemini or deterministic keyword-retrieval fallback, and propose version-bound (`previewHash`) coursework updates or routine cancellations/reschedules with confirm, repreview, cancel, undo, and redo.
- **Per-Classroom Google Drive Storage:** Connect a classroom's Google Drive folder (`drive.file` scope) with AES-256-GCM encrypted refresh tokens, CR handover/reconnect flows, `Idempotency-Key` upload deduplication, assignment attachment detach/reattach, and transparent local disk fallback.

### Features by Role

| Role | Global & Classroom Capabilities |
|---|---|
| **ADMIN** | List and inspect users, update user roles (`ADMIN`, `CR`, `TEACHER`, `STUDENT`), enable/disable accounts, delete users (`AdminUserController`), and moderate legacy or classroom content (including deleting chat messages). |
| **CR** | Self-register (`CR`), create classrooms and sections, approve student join requests, rotate student keys, issue/revoke 24h teacher invites, appoint CRs, manage subjects and section routines (slots, dated exceptions, selective copy, persistent undo/redo), publish notices/assignments/forms/polls, configure classroom Google Drive storage, and confirm/undo CR-scoped AI assistant routine actions. |
| **TEACHER** | Redeem expiring teacher invitations (or be assigned by `ADMIN`), manage own coursework in `My Teaching`, publish subject- and section-tagged notices, assignments (`DRAFT` → `PUBLISHED` → `CLOSED` → `ARCHIVED`), forms, and polls, upload attachments (local or classroom Drive), inspect student submissions on own posts, participate in private/public assignment discussions, and confirm/undo AI assistant coursework updates on own items. |
| **STUDENT** | Self-register (`STUDENT`), join classrooms with a student key and select a section, view section routines and the classroom feed, filter/sort published assignments (`due`, `newest`, `subject`, `pending`/`completed`), mark assignments and forms completed/submitted, vote in polls, post `PUBLIC` or `PRIVATE` threaded questions, download attachments, chat in real time, receive live notifications, and query the AI assistant. |

---

## Tech Stack

- **Backend:** Java 17, Spring Boot 3.3.5 (Web, Data JPA, Security, Validation, WebSocket/STOMP)
- **Auth & Security:** Stateless JWT (`jjwt` 0.12.6) with logout token blacklist, BCrypt password hashing, `@EnableMethodSecurity` (`@PreAuthorize`), AES-256-GCM token encryption (`TokenEncryptor`), and uniform `ApiError` JSON responses
- **Database & Migrations:** PostgreSQL 16 (`postgres:16-alpine`) for dev/prod, H2 in-memory database for the `test` profile, and SQL migration scripts in [`backend/migrations/`](backend/migrations/) (`V009`–`V016`)
- **API Documentation:** `springdoc-openapi-starter-webmvc-ui` 2.6.0 (`/swagger-ui.html`)
- **AI (RAG) Assistant:** `LlmClient` adapter supporting Google Gemini REST API (`GeminiLlmAdapter`) with a deterministic keyword-retrieval fallback (`FallbackLlmClient`) when `LLM_API_KEY` is blank
- **File Storage:** Per-classroom Google Drive (`HttpGoogleDriveClient` / `drive.file` scope) + local disk storage (`app.upload.dir`) behind `StorageFactory`
- **Frontend PWA:** Vanilla HTML/CSS/JS (`frontend/`), Service Worker offline shell cache (`frontend/sw.js`), Web App Manifest (`frontend/manifest.webmanifest`), SockJS 1.6.1, `@stomp/stompjs` 7.0.0, centralized API client (`frontend/js/api.js`), served via Nginx `1.27-alpine` in Docker
- **Testing & CI/CD:** JUnit 5, Mockito, Spring MockMvc (**188 automated tests**: 114 unit + 74 integration across 53 test classes), multi-stage Docker & Docker Compose, GitHub Actions CI (`mvn -B clean verify` + Docker image build)

---

## Design Patterns

Verified against the current backend codebase under `backend/src/main/java/edu/kuet/classsync/`:

| Pattern | Implementation Classes | Where / Why It Fits |
|---|---|---|
| **Builder** | `User.Builder`, `ApiError.Builder`, `Assignment.Builder` | Validated, fluent construction of domain entities and structured API error payloads. |
| **Strategy** | `PasswordPolicy` (`DefaultPasswordPolicy`), `CommentVisibilityStrategy` (`PublicVisibility`, `TeacherOnlyVisibility`, `PrivateVisibility`), `AssignmentSortStrategy` (`DueDateSort`, `NewestSort`, `SubjectSort`, `AssignmentSortRegistry`), `Retriever` (`KeywordRetriever`) | Swappable password rules, comment visibility filtering, assignment sorting, and document retrieval without branching clutter. |
| **Proxy** | `CachingRoutineServiceProxy` (`RoutineQueryService`), `frontend/js/api.js` | Caches section/week and legacy routine reads with explicit invalidation, and centralizes auth + offline caching on the frontend. |
| **Composite** | `RoutineComponent`, `WeekRoutine`, `DayRoutine`, `SlotLeaf`, `RoutineAssembler` | Represents the hierarchical timetable (`Week` → `Day` → `Slot`) uniformly. |
| **Memento** | `RoutineMemento`, `RoutineCaretaker`, `RoutineChange`, `RoutineHistory` | Captures per-slot before/after snapshots for preview, persistent undo, and redo of routine changes. |
| **Factory Method** | `PostFactory` (`PostDraft`, `PostType`), `CommandFactory` | Instantiates domain posts (`Notice`, `Assignment`, `ClassForm`) and assistant commands from parsed intents. |
| **State** | `AssignmentState` (`DraftState`, `PublishedState`, `ClosedState`, `ArchivedState`, `AssignmentStateFactory`), `AssistantActionState` (`PendingState`, `AppliedState`, `CancelledState`, `UndoneState`, `AssistantActionStateFactory`) | Enforces legal lifecycle transitions and allowed operations per assignment or assistant action state. |
| **Chain of Responsibility** | `UploadValidator` (`FileNotEmptyValidator`, `FileSizeValidator`, `ContentTypeValidator`, `RoleValidator`), `UploadValidationChain` | Composes sequential multipart file validation checks with clear failure responses. |
| **Template Method** | `AbstractUploadHandler` (`AttachmentUploadHandler`) | Fixes the upload pipeline (`validate` → `store` → `persist` → `afterUpload`) while letting subclasses customize persistence. |
| **Abstract Factory** | `StorageFactory` (`LocalStorageFactory`, `CloudStorageFactory`, `FileStorage`, `UrlResolver`) | Pairs storage backends and URL resolvers cleanly across local disk and cloud storage. |
| **Facade** | `UploadFacade`, `RagFacade` | Hides multi-step upload validation/storage routing and RAG retrieval/LLM/action orchestration behind single entry points. |
| **Adapter** | `LlmClient` (`GeminiLlmAdapter`, `FallbackLlmClient`), `GoogleDriveClient` (`HttpGoogleDriveClient`) | Unifies Google Gemini HTTP calls, offline fallback, and Google Drive API v3 behind clean internal interfaces. |
| **Command** | `AssistantCommand` (`UpdateRoutineSlotCommand`, `CreateNoticeCommand`) | Encapsulates assistant-proposed mutations with persisted payloads, `execute()`, and `undo()`. |
| **Mediator** | `ChatMediator` (`ClassChatRoom`) | Coordinates per-classroom WebSocket STOMP chat broadcasts and multi-session online presence. |
| **Observer** | `ContentPublishedEvent`, `ClassroomNotificationCreatedEvent`, `WebSocketNotificationListener` (`NotificationChannel`, `WebSocketChannel`) | Decouples transactional business writes from `AFTER_COMMIT` STOMP notification fan-out. |

---

## Architecture, ER & CI/CD Diagrams

### Architecture Diagram

```mermaid
flowchart LR
    User["Browser / Installable PWA"] --> Static["Static Frontend (Nginx / Render)"]
    User -->|"REST JSON (/api/v1/**)"| Api["Spring Boot 3 API (Controllers -> Services -> Repositories)"]
    User <-->|"STOMP WebSocket (/ws)"| Api
    Api -->|"Spring Data JPA"| Db[("PostgreSQL 16 (H2 in test)")]
    Api -->|"UploadFacade / LocalFileStorage"| Disk[("Upload Volume (app.upload.dir)")]
    Api -->|"GoogleDriveClient (OAuth drive.file)"| Drive["Google Drive API v3"]
    Api -->|"LlmClient Adapter"| Gemini["Google Gemini API (or FallbackLlmClient)"]
    Actions["GitHub Actions CI"] -->|"mvn verify & docker build"| Image["classsync-api Docker Image"]
```

### Entity-Relationship Diagram

Generated from the JPA entities in `edu.kuet.classsync.*` (multi-section and multi-subject tag join tables `notice_sections`, `notice_subjects`, `assignment_sections`, `assignment_subjects`, `form_sections`, `form_subjects`, `poll_sections`, and `poll_subjects` follow the same many-to-many pattern against `class_section` and `subjects`):

```mermaid
erDiagram
    users {
        bigint id PK
        string name
        string email UK
        string password_hash
        boolean enabled
    }
    roles {
        bigint id PK
        string name UK
    }
    user_roles {
        bigint user_id FK
        bigint role_id FK
    }
    classroom {
        bigint id PK
        string name
        string legacy_marker UK
        string student_key UK
        string teacher_key UK
        timestamp teacher_key_expires
        bigint creator_id FK
    }
    class_section {
        bigint id PK
        bigint room_id FK
        string name
    }
    classroom_member {
        bigint id PK
        bigint room_id FK
        bigint user_id FK
        string role
        boolean approved
        bigint section_id FK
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
        bigint classroom_id FK
        bigint section_id FK
        string day_of_week
        time start_time
        time end_time
        string room
        bigint subject_id FK
        bigint teacher_id FK
    }
    routine_exceptions {
        bigint id PK
        bigint classroom_id FK
        bigint section_id FK
        bigint slot_id FK
        date exception_date
        string type
        time override_start_time
        time override_end_time
        string override_room
        bigint override_teacher_id FK
    }
    routine_change {
        bigint id PK
        uuid operation_id
        bigint room_id
        bigint actor_id
        bigint section_id
        bigint slot_id
        string state
        bigint revision
    }
    notices {
        bigint id PK
        bigint classroom_id FK
        string title
        text body
        boolean pinned
        boolean archived
        bigint author_id FK
    }
    attachments {
        bigint id PK
        bigint classroom_id FK
        string original_name
        string stored_name UK
        string content_type
        bigint size_bytes
        string storage_type
        string provider_file_id
        string provider_folder_id
        string idempotency_key
        bigint uploaded_by_id FK
    }
    classroom_drive_connections {
        bigint id PK
        bigint classroom_id FK
        bigint owner_user_id FK
        string folder_id
        string status
        text encrypted_refresh_token
    }
    drive_oauth_states {
        bigint id PK
        string state_token UK
        bigint classroom_id FK
        bigint user_id FK
        string mode
        boolean consumed
    }
    assignments {
        bigint id PK
        bigint classroom_id FK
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
        bigint classroom_id FK
        bigint assignment_id FK
        bigint parent_comment_id FK
        bigint author_id FK
        string text
        string visibility
    }
    comment_recipients {
        bigint comment_id FK
        bigint user_id FK
    }
    forms {
        bigint id PK
        bigint classroom_id FK
        string title
        text description
        string url
        timestamp deadline
        boolean archived
        bigint author_id FK
    }
    form_responses {
        bigint id PK
        bigint form_id FK
        bigint student_id FK
        timestamp submitted_at
    }
    polls {
        bigint id PK
        bigint classroom_id FK
        bigint author_id FK
        string question
        string identity_mode
        string result_visibility
        string status
    }
    poll_options {
        bigint id PK
        bigint poll_id FK
        string label
        int sort_order
    }
    poll_voter_records {
        bigint id PK
        bigint poll_id FK
        bigint voter_id FK
        timestamp voted_at
    }
    poll_ballots {
        bigint id PK
        bigint poll_id FK
        bigint option_id FK
        bigint voter_id FK
    }
    post_references {
        bigint id PK
        bigint classroom_id FK
        string source_type
        bigint source_id
        string target_type
        bigint target_id
        bigint created_by_id FK
    }
    assistant_actions {
        bigint id PK
        bigint classroom_id FK
        bigint created_by_id FK
        string command_type
        string preview_hash
        uuid operation_id
        string status
        bigint revision
    }
    classroom_notifications {
        bigint id PK
        bigint classroom_id FK
        bigint section_id FK
        bigint actor_id FK
        string event_type
        string title
        boolean private_targeted
        string dedupe_key UK
    }
    classroom_notification_recipients {
        bigint notification_id FK
        bigint user_id FK
    }
    chat_messages {
        bigint id PK
        bigint classroom_id FK
        bigint sender_id FK
        string content
        timestamp sent_at
        boolean deleted
        string client_message_id
    }

    users ||--o{ user_roles : has
    roles ||--o{ user_roles : assigned_to
    users ||--o{ classroom : creates
    classroom ||--o{ class_section : defines
    classroom ||--o{ classroom_member : enrolls
    users ||--o{ classroom_member : joins
    class_section |o--o{ classroom_member : groups
    subjects ||--o{ teacher_subjects : taught_via
    users ||--o{ teacher_subjects : teaches
    classroom |o--o{ routine_slots : scopes
    class_section |o--o{ routine_slots : schedules
    subjects ||--o{ routine_slots : scheduled_in
    users |o--o{ routine_slots : teaches
    classroom ||--o{ routine_exceptions : scopes
    class_section ||--o{ routine_exceptions : overrides
    routine_slots ||--o{ routine_exceptions : modifies
    classroom |o--o{ notices : scopes
    users ||--o{ notices : authors
    classroom |o--o{ attachments : scopes
    users ||--o{ attachments : uploads
    classroom ||--o| classroom_drive_connections : connects
    users ||--o{ classroom_drive_connections : owns
    classroom ||--o{ drive_oauth_states : authorizes
    classroom |o--o{ assignments : scopes
    subjects |o--o{ assignments : tags
    users ||--o{ assignments : authors
    assignments |o--o| attachments : attaches
    assignments ||--o{ submissions : tracks
    users ||--o{ submissions : completes
    assignments ||--o{ comments : receives
    comments |o--o{ comments : replies_to
    users ||--o{ comments : writes
    comments ||--o{ comment_recipients : targets
    users ||--o{ comment_recipients : receives
    classroom |o--o{ forms : scopes
    users ||--o{ forms : publishes
    forms ||--o{ form_responses : collects
    users ||--o{ form_responses : submits
    classroom ||--o{ polls : scopes
    users ||--o{ polls : creates
    polls ||--o{ poll_options : offers
    polls ||--o{ poll_voter_records : records
    users ||--o{ poll_voter_records : votes_in
    polls ||--o{ poll_ballots : collects
    poll_options ||--o{ poll_ballots : receives
    classroom ||--o{ post_references : scopes
    classroom |o--o{ assistant_actions : scopes
    users ||--o{ assistant_actions : initiates
    classroom ||--o{ classroom_notifications : emits
    users ||--o{ classroom_notifications : triggers
    classroom_notifications ||--o{ classroom_notification_recipients : notifies
    users ||--o{ classroom_notification_recipients : receives
    classroom |o--o{ chat_messages : scopes
    users ||--o{ chat_messages : sends
```

### Git & CI/CD Workflow Diagram

```mermaid
flowchart LR
    Feature["feature/* or docs/* Branch"] -->|"Pull Request -> develop"| BuildTest["CI: build-and-test (JDK 17, mvn -B clean verify, 188 tests)"]
    BuildTest -->|"Needs build-and-test"| DockerCI["CI: docker-build (./backend)"]
    BuildTest -->|"1 Approval (Dev1; Dev2 for Dev1)"| Squash["Squash & Merge -> develop"]
    Squash -->|"Release PR -> main"| MainCheck["CI: build-and-test + docker-build"]
    MainCheck -->|"Merge Commit -> main"| Render["Render Service Deployment"]
```

---

## API Overview

Full request/response schemas, query parameters, error codes, and `curl` examples are documented in [`docs/API.md`](docs/API.md). Interactive OpenAPI documentation is available at `/swagger-ui.html`.

### Platform & Classroom-Scoped Modules

| Module | Base Path | Key Endpoints | Roles | Key Status Codes |
|---|---|---|---|---|
| **Health** | `/api/v1/health` | `GET` service status | Public | `200` |
| **Auth** | `/api/v1/auth` | `POST /register`, `POST /login`, `POST /logout`, `GET /me` | Public / Authenticated | `200`, `201`, `204`, `400`, `401`, `403`, `409` |
| **Admin Users** | `/api/v1/admin/users` | `GET` list/detail, `PUT /{id}/roles`, `PATCH /{id}/status`, `DELETE /{id}` | `ADMIN` | `200`, `204`, `400`, `401`, `403`, `404` |
| **Classrooms & Onboarding** | `/api/v1/classrooms` | `GET`/`POST /`, `POST /join`, `GET /{roomId}`, `/requests`, `/representatives`, `/sections`, `/student-key/rotate`, `/teacher-invite` | Authenticated / Room `CR` & `TEACHER` | `200`, `201`, `400`, `401`, `403`, `404`, `409` |
| **Section Routines & Copy** | `/api/v1/classrooms/{roomId}/routine` | `GET` (`?sectionId&weekOf`), `/meta`, `/subjects`, `/slots`, `/slots/{slotId}/exceptions`, `/copy/preview`, `/copy`, `/history`, `/history/{changeId}/{undo\|redo}` | Approved member read; Room `CR` write | `200`, `201`, `204`, `400`, `401`, `403`, `404`, `409` |
| **Classroom Feed & Coursework** | `/api/v1/classrooms/{roomId}` | `GET /feed`, `GET /teaching`, `/notices`, `/assignments` (`publish`/`close`/`archive`/`complete`/`submissions`), `/forms` (`archive`/`submit`/`responses`), `/files`, `/references` | Member read; `CR`/`TEACHER` author write (`ClassroomAuthorshipGuard`); `STUDENT` submit | `200`, `201`, `204`, `400`, `401`, `403`, `404`, `409` |
| **Classroom Polls** | `/api/v1/classrooms/{roomId}/polls` | `GET`, `POST`, `POST /{pollId}/vote`, `POST /{pollId}/close`, `POST /{pollId}/archive` | Member read; Staff create; `STUDENT` vote; Author close/archive | `200`, `201`, `400`, `401`, `403`, `404`, `409` |
| **Threaded Discussions** | `/api/v1/classrooms/{roomId}` | `GET /assignments/{id}/discussion/recipients`, `GET`/`POST /assignments/{id}/comments`, `DELETE /comments/{commentId}` | Approved member (`PRIVATE` & `TEACHER_ONLY` strictly recipient-filtered) | `200`, `201`, `204`, `400`, `401`, `403`, `404` |
| **Classroom AI Assistant & Notifications** | `/api/v1/classrooms/{roomId}` | `POST /assistant/ask`, `/actions/{id}/{confirm\|repreview\|cancel\|undo\|redo}`, `GET /assistant/actions`, `GET /notifications?afterId` | Member ask/read; Creator + live `CR`/`TEACHER` mutate | `200`, `400`, `401`, `403`, `404`, `409`, `503` |
| **Google Drive Storage** | `/api/v1/classrooms/{roomId}/storage/google-drive` | `GET` status, `POST /authorize`, `POST /callback`, `GET`/`POST /folders`, `PUT /folder`, `POST /disconnect`; `/files`, `/assignments/{id}/attachment/{detach\|reattach}` | Member status/download; Room `CR` Drive config; Staff upload; Author detach | `200`, `201`, `400`, `401`, `403`, `404`, `409`, `503` |
| **Classroom Chat & WebSocket** | `/api/v1/classrooms/{roomId}/chat`, `/ws` | `GET`/`POST /messages`, `DELETE /messages/{messageId}`, `GET /online`; STOMP `/topic/classrooms/{roomId}/{chat\|presence\|notifications}`, `/app/classrooms/{roomId}/chat.send`, `/user/queue/notifications` | Approved classroom member; Author/Room `CR`/`ADMIN` delete | `200`, `201`, `204`, `400`, `401`, `403`, `404` |

### Legacy Single-Classroom Compatibility Routes

Historical routes under `/api/v1/subjects`, `/api/v1/routine`, `/api/v1/notices`, `/api/v1/assignments`, `/api/v1/comments`, `/api/v1/files`, `/api/v1/forms`, `/api/v1/assistant`, and `/api/v1/chat` remain available for migrated single-classroom compatibility and are gated by `LegacyClassroomAccess` to approved members of the designated legacy classroom (`legacy_marker = 'original'`). See [`docs/API.md`](docs/API.md) for details.

---

## Project Structure

```text
.
├── .github/
│   ├── CODEOWNERS
│   ├── pull_request_template.md
│   └── workflows/ci.yml           # Maven verify + Docker build CI workflow
├── backend/
│   ├── migrations/                # PostgreSQL SQL migrations (V009 - V016)
│   ├── src/main/java/edu/kuet/classsync/
│   │   ├── assignment/            # Assignments, submissions, state & sort strategy
│   │   ├── auth/                  # JWT, SecurityConfig, password policy, register/login
│   │   ├── chat/                  # STOMP WebSocket chat, mediator, notifications
│   │   ├── classroom/             # Classrooms, sections, feed, teaching, references
│   │   ├── comment/               # Legacy & threaded private/public discussions
│   │   ├── common/                # Health, ApiError, PostFactory, DemoDataSeeder
│   │   ├── form/                  # External class forms & submissions
│   │   ├── notice/                # Notices CRUD & search
│   │   ├── poll/                  # Anonymous/named polls & voter separation
│   │   ├── rag/                   # AI RAG assistant, Gemini adapter, commands & actions
│   │   ├── routine/               # Composite routines, exceptions, copy & Memento history
│   │   ├── subject/               # Subjects & teacher mapping
│   │   ├── upload/                # UploadFacade, validator chain, local & Google Drive storage
│   │   └── user/                  # User/Role entities & AdminUserController
│   ├── src/test/java/edu/kuet/classsync/  # 56 test classes (213 unit + integration tests)
│   ├── Dockerfile                 # Multi-stage Maven -> JRE Alpine image (non-root)
│   └── pom.xml
├── deploy/                        # Second cloud deployment configuration (Railway)
│   └── railway/railway.json
├── docs/                          # Project guideline, API reference, team plan, epic specs
├── frontend/                      # Installable vanilla JS PWA + Nginx static bundle
│   ├── css/theme.css
│   ├── icons/icon.svg
│   ├── js/{api,app,chat,config,data}.js
│   ├── index.html
│   ├── manifest.webmanifest
│   └── sw.js
├── monitoring/                    # Prometheus scrape config + provisioned Grafana datasource & dashboard
│   ├── prometheus/prometheus.yml
│   └── grafana/
│       ├── provisioning/{datasources,dashboards}/
│       └── dashboards/classsync.json
├── .env.example                   # Environment variable template (never commit .env)
└── docker-compose.yml             # PostgreSQL 16 + Spring Boot API + Nginx frontend + Prometheus + Grafana
```

---

## Getting Started (Run Locally)

### Prerequisites
- **Option 1 (Docker):** Docker & Docker Compose
- **Option 2 / 3 (Manual):** JDK 17+, Maven 3.9+, PostgreSQL 16 (not needed for Demo H2 mode), and Node.js (for `npx serve`)

### Option 1 — Docker Compose (Recommended)

1. Copy the environment template and update values (`DB_PASSWORD`, `JWT_SECRET`, `ADMIN_PASSWORD`, `PROMETHEUS_PASSWORD`, `GRAFANA_ADMIN_PASSWORD`, etc.):
   ```bash
   cp .env.example .env
   ```
2. Create the gitignored Prometheus scrape password file (matching `PROMETHEUS_PASSWORD` in `.env`, without a trailing BOM/newline):
   - **Bash / macOS / Linux:**
     ```bash
     mkdir -p .secrets
     printf '%s' 'change-this-prometheus-password' > .secrets/prometheus_password
     ```
   - **Windows PowerShell:**
     ```powershell
     New-Item -ItemType Directory -Force -Path .secrets | Out-Null
     [System.IO.File]::WriteAllText((Join-Path (Get-Location) ".secrets\prometheus_password"), "change-this-prometheus-password", (New-Object System.Text.UTF8Encoding($false)))
     ```
3. Build and start PostgreSQL, the Spring Boot API, the Nginx PWA frontend, Prometheus, and Grafana:
   ```bash
   docker compose up --build
   ```
4. Open the services:
   - **Frontend PWA:** `http://localhost:3000`
   - **Backend API Health:** `http://localhost:8080/api/v1/health`
   - **Actuator Health:** `http://localhost:8080/actuator/health`
   - **Swagger UI:** `http://localhost:8080/swagger-ui.html`
   - **Prometheus:** `http://localhost:9090` (`Status → Targets`)
   - **Grafana:** `http://localhost:3001` (default home dashboard: **ClassSync**)

### Option 2 — Run Without Docker (PostgreSQL)

1. Ensure PostgreSQL 16 is running with a database (e.g., `classsync`) and export the required environment variables from [`.env.example`](.env.example) (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, plus optional `LLM_API_KEY` and Google Drive settings).
2. Start the backend (`dev` profile is the default):
   ```bash
   cd backend
   mvn spring-boot:run
   ```
3. Serve the frontend PWA in a second terminal:
   ```bash
   cd frontend
   npx serve -l 3000 .
   ```

### Option 3 — Quick Demo Mode (H2 In-Memory, No PostgreSQL Required)

Run the backend against H2 with [`DemoDataSeeder`](backend/src/main/java/edu/kuet/classsync/common/config/DemoDataSeeder.java) enabled (`DEMO_DATA=true` / `app.demo-data=true`):

```powershell
cd backend
mvn spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.arguments=--app.demo-data=true"
```

Then serve `frontend/` on port `3000` with `npx serve -l 3000 frontend`.

#### Seeded Demo Accounts *(Demo Only — password: `DemoPass123!`)*

| Role | Email | Display Name | Section |
|---|---|---|---|
| `ADMIN` | `admin@classsync.demo` | Demo Admin | — |
| `CR` | `cr@classsync.demo` | Rafsun Riasat | `SEC - A` |
| `CR` | `cr2@classsync.demo` | Farhan Sadik | `SEC - B` |
| `TEACHER` | `teacher@classsync.demo` | Waliul Sir | Staff |
| `TEACHER` | `nabil.teacher@classsync.demo` | Nabil Faiyaz Sadi Sir | Staff |
| `TEACHER` | `shawon.teacher@classsync.demo` | Md. Nazirul Hasan Shawon Sir | Staff |
| `STUDENT` | `alif@classsync.demo` | Alif Al Ahad | `SEC - A` |
| `STUDENT` | `sulaiman@classsync.demo` | Md. Sulaiman | `SEC - B` |
| `STUDENT` | `rusho@classsync.demo` | Rusho Podder | `SEC - B` |
| `STUDENT` | `student1@classsync.demo` | Nadia Student | `SEC - A` |
| `STUDENT` | `student2@classsync.demo` | Tariq Student | Pending |

> Keep `DEMO_DATA=false` in production once real data exists. See [`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md) for the full 15-minute presentation walkthrough.

---

## Environment Variables

Configure these in `.env` (for Docker Compose) or your deployment environment (Render). Never commit `.env` to Git.

| Variable | Purpose | Example / Default | Required |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Active Spring profile (`dev`, `prod`, `test`) | `prod` (`dev` default) | No |
| `PORT` | Backend HTTP port | `8080` | No |
| `DB_NAME` | PostgreSQL database name (used by Compose `db` service) | `classsync` | Yes (Compose) |
| `DB_URL` | JDBC connection URL | `jdbc:postgresql://db:5432/classsync` | Yes (`dev`/`prod`) |
| `DB_USERNAME` | PostgreSQL username | `classsync` | Yes (`dev`/`prod`) |
| `DB_PASSWORD` | PostgreSQL password | `change-me` | Yes (`dev`/`prod`) |
| `JWT_SECRET` | HMAC-SHA signing secret (minimum 32 characters) | `replace-with-a-random-string-of-at-least-32-chars` | Yes |
| `JWT_EXPIRATION_MINUTES` | JWT access token lifetime in minutes | `120` | No |
| `ADMIN_EMAIL` | Initial admin account email seeded at startup | `admin@classsync.local` | No |
| `ADMIN_PASSWORD` | Initial admin account password (skipped if blank) | `change-me-123` | No |
| `CORS_ALLOWED_ORIGIN` | Comma-separated allowed frontend origins | `http://localhost:3000` | No |
| `DEMO_DATA` | Enables `DemoDataSeeder` (`true`/`false`) | `false` | No |
| `LLM_API_KEY` | Google Gemini API key; leave blank for deterministic fallback mode | *(blank)* | No |
| `LLM_MODEL` | Gemini model identifier | `gemini-flash-latest` (`.env.example`) / `gemini-2.0-flash` (code default) | No |
| `LLM_BASE_URL` | Gemini API base URL | `https://generativelanguage.googleapis.com` | No |
| `UPLOAD_DIR` | Local filesystem upload directory | `./uploads` (`/app/uploads` in Compose) | No |
| `UPLOAD_MAX_SIZE_MB` | Maximum validated upload file size in MB | `10` | No |
| `STORAGE_TYPE` | Storage factory mode (`local` / `cloud`) | `local` | No |
| `GOOGLE_DRIVE_CLIENT_ID` | Google OAuth 2.0 client ID for per-classroom Drive storage | *(blank)* | No |
| `GOOGLE_DRIVE_CLIENT_SECRET` | Google OAuth 2.0 client secret | *(blank)* | No |
| `GOOGLE_DRIVE_REDIRECT_URI` | OAuth callback URL registered in Google Cloud | `http://localhost:3000/drive-callback.html` | No |
| `GOOGLE_DRIVE_SCOPE` | Google Drive OAuth scope | `https://www.googleapis.com/auth/drive.file` | No |
| `DRIVE_TOKEN_ENCRYPTION_KEY` | Key used by `TokenEncryptor` (AES-256-GCM) for Drive refresh tokens | `replace-with-random-32-char-secret` | When Drive enabled |
| `APP_VERSION` | Application version reported by `/actuator/info` | `0.1.0` | No |
| `PROMETHEUS_USER` | HTTP Basic username for `/actuator/prometheus` | `prometheus` | No |
| `PROMETHEUS_PASSWORD` | HTTP Basic password for `/actuator/prometheus` (must match `.secrets/prometheus_password`) | `change-this-prometheus-password` | Yes (Monitoring) |
| `GRAFANA_ADMIN_USER` | Grafana admin login username | `admin` | No |
| `GRAFANA_ADMIN_PASSWORD` | Grafana admin login password | `change-this-grafana-password` | Yes (Monitoring) |

---

## Monitoring

ClassSync includes full observability via **Spring Boot Actuator**, **Micrometer Prometheus**, **Prometheus**, and **Grafana** in [`docker-compose.yml`](docker-compose.yml).

### 1. Spring Boot Actuator & Custom Metrics
- **Public health & info:** `GET /actuator/health` (plus Kubernetes-ready `/actuator/health/liveness` and `/actuator/health/readiness`) and `GET /actuator/info` (`info.app.name=ClassSync`, `info.app.version`).
- **Protected Prometheus scrape endpoint:** `GET /actuator/prometheus` uses dedicated stateless HTTP Basic authentication (`PROMETHEUS_USER` / `PROMETHEUS_PASSWORD` via `PrometheusAuthenticationProvider`); all other `/actuator/**` endpoints (such as `/actuator/metrics`) require a JWT with `ROLE_ADMIN`.
  ```bash
  curl http://localhost:8080/actuator/health
  curl -u prometheus:change-this-prometheus-password http://localhost:8080/actuator/prometheus | head -n 30
  ```
- **Custom business counters (`BusinessMetrics`):**
  - `classsync_notices_total` (registered in Micrometer as `classsync_notices_created`; Prometheus Client 1.x / OpenMetrics reserves `_created` for counter creation timestamps) — incremented on both legacy and classroom notice creation.
  - `classsync_assignments_completed_total` — incremented when students/CRs complete legacy or classroom assignments.
  - `classsync_chat_messages_total` — incremented when new classroom or legacy chat messages are sent (deduplicated retries are not double-counted).

### 2. Prometheus (`http://localhost:9090`)
- Configured in [`monitoring/prometheus/prometheus.yml`](monitoring/prometheus/prometheus.yml) with a `15s` scrape interval targeting `app:8080/actuator/prometheus` and reading the scrape password from the read-only mounted secret file `.secrets/prometheus_password` (gitignored).
- Open `http://localhost:9090` → **Status → Targets** and verify the **`classsync`** target reports **UP**.

### 3. Grafana (`http://localhost:3001`)
- Provisioned automatically via [`monitoring/grafana/provisioning/datasources/prometheus.yml`](monitoring/grafana/provisioning/datasources/prometheus.yml) (`uid: prometheus`), [`monitoring/grafana/provisioning/dashboards/dashboards.yml`](monitoring/grafana/provisioning/dashboards/dashboards.yml), and [`monitoring/grafana/dashboards/classsync.json`](monitoring/grafana/dashboards/classsync.json).
- Sign in at `http://localhost:3001` using `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD`. The **ClassSync** dashboard opens as the default home dashboard (also under **Dashboards → ClassSync**) with six live panels:
  1. **HTTP request rate** — `sum(rate(http_server_requests_seconds_count[1m])) by (uri)`
  2. **HTTP p95 latency** — `histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket[5m])) by (le, uri))` (backed by `management.metrics.distribution.percentiles-histogram.http.server.requests=true`)
  3. **HTTP 5xx error rate** — `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) or vector(0)`
  4. **JVM heap used** — `jvm_memory_used_bytes{area="heap"}`
  5. **Class activity counters** — `classsync_notices_total`, `classsync_assignments_completed_total`, `classsync_chat_messages_total`
  6. **Application uptime** — `process_uptime_seconds`

---

## Second Deployment

In addition to the primary **Render** deployment (`https://classsync-api-86ns.onrender.com`), the same multi-stage Docker backend image ([`backend/Dockerfile`](backend/Dockerfile)) supports deploying to a second cloud platform with managed PostgreSQL and the same environment variables (`SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `CORS_ALLOWED_ORIGIN`, `PROMETHEUS_USER`, `PROMETHEUS_PASSWORD`).

- **Config File:** [`deploy/railway/railway.json`](deploy/railway/railway.json) (Docker builder, `/api/v1/health` healthcheck, `ON_FAILURE` restart policy) alongside [`backend/Dockerfile`](backend/Dockerfile) and [`frontend/Dockerfile`](frontend/Dockerfile).
- **Walkthrough:** See [`docs/RAILWAY_DEPLOYMENT.md`](docs/RAILWAY_DEPLOYMENT.md) for the step-by-step Railway setup (managed Postgres + `/backend` Docker service + `/frontend` static service).
- **Live Second Deployment URL:** *Pending URL — update here once verified.*
- **Verification:** Open `<second-deployment-url>/api/v1/health` and confirm `{"status":"UP"}` (and `<second-deployment-url>/actuator/health` returns `{"status":"UP"}`).

---

## Testing

All backend unit and integration tests run against the in-memory H2 database (`test` profile), so no external PostgreSQL instance is needed:

```bash
cd backend
mvn clean verify
```

- **Verified Test Suite:** **213 tests** across **56 test classes** (**123 unit tests** using JUnit 5 + Mockito and **90 integration tests** using `@SpringBootTest` + MockMvc).
- **JDK Compatibility:** `maven-surefire-plugin` passes `-Dnet.bytebuddy.experimental=true` in [`backend/pom.xml`](backend/pom.xml) so local developers running newer JDKs can execute Mockito tests cleanly while CI enforces Temurin JDK 17.

---

## Git Workflow & CI/CD

### Branch & Review Strategy
- **`main`** *(protected)* — Release branch only; receives changes exclusively via Merge Commit PRs from `develop`. Direct pushes and force pushes are blocked.
- **`develop`** *(protected)* — Integration branch; receives changes via Squash & Merge PRs from `feature/*` and `docs/*` branches. Requires an up-to-date branch, resolved review conversations, **1 approval** (Dev1 reviews all PRs; Dev2 reviews Dev1's PRs per [`.github/CODEOWNERS`](.github/CODEOWNERS)), and a passing `build-and-test` status check.
- **`feature/E<n>-<slug>`** & **`docs/<topic>`** — Working branches using Conventional Commits (`feat`, `fix`, `test`, `docs`, `refactor`, `chore`, `ci`, `build`).

### CI Pipeline ([`.github/workflows/ci.yml`](.github/workflows/ci.yml))
Triggers on `push` and `pull_request` targeting `develop` or `main` (plus manual `workflow_dispatch`):
1. **`build-and-test`** (`ubuntu-latest`, Temurin JDK 17 with Maven cache): runs `mvn -B clean verify` in `backend/`, uploads Surefire reports as workflow artifacts, and publishes JUnit test summaries.
2. **`docker-build`** (`needs: build-and-test`): builds the multi-stage backend Docker image (`docker build -t classsync-api:ci ./backend`) only after all 213 tests pass.

---

## Documentation Index

- [`docs/API.md`](docs/API.md) — Complete REST & WebSocket/STOMP API reference with `curl` examples
- [`docs/PROJECT_GUIDELINE.md`](docs/PROJECT_GUIDELINE.md) — CSE 3220 requirements and evaluation rubric
- [`docs/TEAM_PLAN.md`](docs/TEAM_PLAN.md) — Epic breakdown, story checklist, and architecture plan
- [`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md) — 15-minute live demo script and seeded demo walkthrough
- [`docs/GIT_WORKFLOW.md`](docs/GIT_WORKFLOW.md) — Branch rulesets, PR checklist, and commit conventions
- [`docs/CODEOWNERS_GUIDE.md`](docs/CODEOWNERS_GUIDE.md) — GitHub CODEOWNERS setup and review rules
- [`docs/agent.md`](docs/agent.md) — Live epic status board and implementation decisions log
- [`docs/epics/MULTI_CLASSROOM_PLAN.md`](docs/epics/MULTI_CLASSROOM_PLAN.md) — Multi-classroom evolution plan (E4, E9–E15)
- [`docs/epics/`](docs/epics/) — Individual epic specifications (`E0`–`E8`) and shared [`CONVENTIONS.md`](docs/epics/CONVENTIONS.md)
