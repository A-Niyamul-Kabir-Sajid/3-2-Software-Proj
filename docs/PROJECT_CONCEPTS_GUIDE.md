# ClassSync — Complete Project Concepts, Stories, Patterns & Infrastructure Guide

This guide explains **every concept, story, developer contribution, epic dependency, design pattern, and tool/cloud service** in **ClassSync** (KUET CSE 3220 Software Engineering Lab Project), derived directly from the repository architecture, Java/JS codebases, CI/CD workflows, and epic specifications.

---

## Table of Contents
1. [Project Overview & Core Concepts](#1-project-overview--core-concepts)
2. [Every Epic & Story Explained by Developer](#2-every-epic--story-explained-by-developer)
   - [Dev1 — A. Niyamul Kabir Sajid (`@A-Niyamul-Kabir-Sajid`)](#21-dev1--a-niyamul-kabir-sajid-a-niyamul-kabir-sajid)
   - [Dev2 — Ahmed Kaif (`@beyonder486`)](#22-dev2--ahmed-kaif-beyonder486)
   - [Dev3 — Md. Manjar Hossan (`2207029`, `@Manjar_2207029`)](#23-dev3--md-manjar-hossan-2207029-manjar_2207029)
   - [Planned Multi-Classroom Extensions (E14–E16)](#24-planned-multi-classroom-extensions-e14e16)
3. [How Epics & Stories Link to One Another](#3-how-epics--stories-link-to-one-another)
4. [Design Patterns Used in ClassSync](#4-design-patterns-used-in-classsync)
5. [Tools, Cloud Platforms, Infrastructure & Observability Deep Dive](#5-tools-cloud-platforms-infrastructure--observability-deep-dive)
   - [Spring Boot 3, Security & Stateless JWT](#51-spring-boot-335-spring-security-jwt--bcrypt)
   - [PostgreSQL 16, H2 Test Profile & SQL Migrations](#52-postgresql-16-h2-test-profile--sql-migrations)
   - [Docker & Docker Compose](#53-docker--docker-compose)
   - [Git Workflow, Branch Protection & GitHub Actions CI/CD](#54-git-workflow-branch-protection--github-actions-cicd)
   - [Render (Cloud Hosting, Managed DB & Deploy Hooks)](#55-render-cloud-hosting-managed-db--deploy-hooks)
   - [Observability: Spring Boot Actuator, Micrometer, Prometheus & Grafana](#56-observability-spring-boot-actuator-micrometer-prometheus--grafana)
   - [Second Deployment Platform (Railway / Fly.io / Koyeb)](#57-second-deployment-platform-railway--flyio--koyeb)
   - [AI (RAG) Assistant & Google Gemini API](#58-ai-rag-assistant--google-gemini-api)
   - [Progressive Web App (PWA), Service Worker & Offline Sync](#59-progressive-web-app-pwa-service-worker--offline-sync)
   - [Automated Testing Stack](#510-automated-testing-stack-junit-5-mockito-mockmvc)

---

## 1. Project Overview & Core Concepts

ClassSync solves everyday academic coordination inside university cohorts (demonstrated on KUET CSE batches):

- **4 Application Roles** (`RoleName`):
  - **`ADMIN`** — Platform administrator: lists/manages users, promotes accounts to `TEACHER`/`CR`/`ADMIN`, enables/disables accounts.
  - **`CR`** (Class Representative) — Manages class routines (slots, dated exceptions, multi-section copies, undo/redo), sections, join keys, teacher invitations, notices, forms, and polls.
  - **`TEACHER`** — Authors subject-tagged notices, assignments, attachments, forms, and polls; inspects student submissions; answers private assignment questions. Strict **teacher authorship protection** ensures CRs and other teachers cannot edit/delete teacher-owned coursework or inspect another teacher's submissions.
  - **`STUDENT`** — Self-registers, joins classrooms via student key (pending CR approval), views section schedules and shared classroom feeds, marks assignments/forms done, votes in polls, participates in public/private assignment discussions, chats, and asks the AI assistant.

- **Architecture Style:**
  - **Backend (`backend/`):** Java 17 + Spring Boot 3.3.5 modular monolith organized **by domain package** (`auth`, `user`, `subject`, `routine`, `notice`, `assignment`, `comment`, `form`, `upload`, `poll`, `classroom`, `rag`, `chat`, `common`). Strict **Controller → Service → Repository → Entity** layering with global exception handling (`ApiError`).
  - **Frontend (`frontend/`):** Zero-build vanilla HTML/CSS/JS **Progressive Web App** (`index.html`, `css/theme.css`, `js/config.js`, `js/api.js`, `js/app.js`, `sw.js`, `manifest.webmanifest`) that communicates with the backend exclusively through `frontend/js/api.js`.

- **Evolution from Single-Classroom (E0–E8) to Multi-Classroom (E9–E16):**
  - **Phase 1 (E0–E8):** Single shared class deployment (global `/api/v1/routine`, `/notices`, `/assignments`, `/forms`, `/files`, `/assistant`, `/chat`).
  - **Phase 2 (E9–E13):** Multi-classroom workspace model where one account can hold different roles in different rooms (`TEACHER` in one, `CR` in another, `STUDENT` in a third). Historical global routes stay strictly isolated to the designated migrated classroom (`LegacyClassroomAccess`, `V009__legacy_classroom.sql`, `classroom IS NULL`), while new rooms operate under `/api/v1/classrooms/{roomId}/**`.

---

## 2. Every Epic & Story Explained by Developer

### 2.1 Dev1 — A. Niyamul Kabir Sajid (`@A-Niyamul-Kabir-Sajid`)
Dev1 built the engineering workflow, platform core, authentication/security, Dockerization/CI-CD, and multi-classroom membership + persistent routine history foundations. Dev1 also serves as the mandatory PR reviewer for all Dev2 and Dev3 pull requests.

#### **E0 — Project Setup & Git Workflow** · `feature/E0-project-setup` · **Status: Done**
- **E0-S1 (Project Plan & Specs):** Added `docs/PROJECT_GUIDELINE.md`, `docs/TEAM_PLAN.md`, `docs/epics/CONVENTIONS.md`, and individual `docs/epics/E0..E8.md` blueprints before coding began.
- **E0-S2 (`docs/agent.md`):** Created the live epic status board, test-count tracker, and design/decisions log so developers and AI assistants share consistent repository rules.
- **E0-S3 (`docs/GIT_WORKFLOW.md`):** Documented branching rules (`main` ← `develop` ← `feature/*`), Conventional Commits, rebasing after squash merges, and release PRs.
- **E0-S4 (PR Template):** Added `.github/pull_request_template.md` requiring linked epic/stories, tests added, and verification checklists on every PR.
- **E0-S5 (CI Workflow):** Created `.github/workflows/ci.yml` with the `build-and-test` job on JDK 17 (`mvn -B clean verify`) and `dorny/test-reporter` / Surefire artifact uploads.
- **E0-S6 (GitHub Branch Protection):** Configured protected `main` (merge commits, PR approval, passing CI) and `develop` (squash-only, linear history, passing CI), guaranteeing no direct pushes to `main`.

#### **E1 — Security, Users & Platform Core** · `feature/E1-security-core` · **Status: Done**
- **E1-S1 (Env-Var Profiles):** Configured `application.properties`, `application-dev.properties`, `application-prod.properties` (PostgreSQL via `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_PASSWORD`), and `application-test.properties` (in-memory H2 in PostgreSQL mode). No secrets exist in code.
- **E1-S2 (`User` & `Role` Data Model):** Built `BaseEntity` (`id`, `createdAt`, `updatedAt`), `RoleName` (`ADMIN`, `CR`, `TEACHER`, `STUDENT`), `Role`, M:M `user_roles`, hand-written `User.Builder`, and `DataSeeder` (`ApplicationRunner` seeding the 4 roles and initial admin account).
- **E1-S3 (Auth API):** Built `AuthController` & `AuthService` (`/api/v1/auth/register`, `/login`, `/logout`, `/me`) with BCrypt (strength 10), `DefaultPasswordPolicy` (Strategy: `>= 8` chars, letter + digit), self-registration restricted to `STUDENT`/`CR` (`400` otherwise), duplicate email `409 ConflictException`, `JwtService` (`HS256`, `roles`, `uid`, `jti` claims), and `TokenBlacklistService` (`ConcurrentHashMap` keyed by `jti` to revoke tokens on logout).
- **E1-S4 (`SecurityConfig`):** Enabled `@EnableWebSecurity` + `@EnableMethodSecurity`, stateless sessions, `CorsConfigurationSource` driven by `CORS_ALLOWED_ORIGIN`, `JwtAuthenticationFilter` (`OncePerRequestFilter`), `CurrentUserProvider`, and JSON `401`/`403` handlers (`RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`, `ApiErrorWriter`).
- **E1-S5 (Global Error Handling):** Created immutable `ApiError` (with `ApiError.Builder`), `FieldErrorItem`, domain exceptions (`ResourceNotFoundException` → `404`, `ConflictException` → `409`, `BadRequestException` → `400`, `ForbiddenOperationException` → `403`, `ServiceUnavailableException` → `503`), and `@RestControllerAdvice` `GlobalExceptionHandler`.
- **E1-S6 (Admin User Management):** Built `AdminUserController` (`/api/v1/admin/users`, `@PreAuthorize("hasRole('ADMIN')")`) & `AdminUserService` for paginated user listing, role assignment (`TEACHER`/`CR`/`ADMIN`), account enable/disable toggling, and user deletion (blocking self-delete).
- **E1-S7 (Frontend Auth & Offline API Proxy):** Built `frontend/js/config.js` (environment-aware `API_BASE`) and `frontend/js/api.js` (JWT storage/attachment, `ApiError` parsing, 401 redirect, and offline write queue), plus Login/Register UI and role-filtered navigation in `app.js`.
- **E1-S8 (Core Tests & Test Harness):** Created reusable `@IntegrationTest` and `TestAuthHelper` alongside `AuthServiceTest`, `JwtServiceTest`, `TokenBlacklistServiceTest`, `DefaultPasswordPolicyTest`, `AdminUserServiceTest`, `AuthControllerIT`, and `AdminUserControllerIT`.

#### **E6 — Docker, CI/CD & Render Deployment** · `feature/E6-docker-cicd` · **Status: Partial on `develop` (S1–S3 active; S4–S6 Render setup & CD hook pending final setup)**
- **E6-S1 (Multi-Stage Backend Dockerfile — Done):** Created `backend/Dockerfile` (`maven:3.9.9-eclipse-temurin-17` build stage with offline dependency caching → `eclipse-temurin:17-jre-alpine` minimal runtime running as non-root `app` user, `-XX:MaxRAMPercentage=75`, Docker `HEALTHCHECK` hitting `/api/v1/health`) and `backend/.dockerignore`.
- **E6-S2 (Docker Compose & Env Template — Done):** Created root `docker-compose.yml` orchestrating `db` (`postgres:16-alpine` with `pg_isready` healthcheck and `pgdata` volume), `app` (depending on healthy `db`, mounting `uploads` volume), and `frontend` (`nginx:1.27-alpine` serving `./frontend` on port `3000`), parameterized by `.env.example`.
- **E6-S3 (CI Pipeline Extended — Done):** Extended `.github/workflows/ci.yml` with `dorny/test-reporter@v1` JUnit check annotations, artifact upload of Surefire XML reports, and a `docker-build` job (`needs: build-and-test`) verifying `docker build ./backend` passes on every PR.
- **E6-S4 (Render Blueprint & Services — Partially configured / Manual dashboard pending):** `frontend/js/config.js` already targets the Render API domain (`https://classsync-api-86ns.onrender.com/api/v1`), while provisioning Render PostgreSQL + Web Service + Static Site, setting deploy hooks, and committing `render.yaml` remain to be completed.
- **E6-S5 (CD Auto-Deploy Job — Planned in `ci.yml`):** Adding a `deploy` job triggered strictly on pushes to `main` after `build-and-test` and `docker-build` succeed (`curl -X POST` to Render Deploy Hook secrets + post-deploy health polling).
- **E6-S6 (Verify Live URLs — Pending S4/S5):** Live smoke verification and recording production URLs in `README.md`.

#### **E9 — Classroom Membership, Onboarding & Migration** · Merged via `#18` (`3857602`) · **Status: Done (local acceptance verified; prod DB cutover held until release)**
- Built `Classroom`, `ClassSection` (auto-creates `"General"`), and `ClassroomMember` (unique `(room_id, user_id)`, per-room `RoleName`, `approved` flag, selected `ClassSection`).
- Implemented `ClassroomController` & `ClassroomService` supporting room creation (`CR` or `TEACHER`), student admission requests via `studentKey` requiring CR approval, 24-hour single-use revocable teacher invitations (`teacherKey` / `teacherKeyExpires`), rotating `studentKey`, appointing/promoting CRs, and section selection.
- Added `ClassroomNoticeController` for room-scoped notices and `LegacyClassroomAccess` restricting pre-existing flat routes (`/api/v1/routine`, `/notices`, `/assignments`, `/forms`, `/files`, `/assistant`) strictly to approved members of the designated `"original"` legacy classroom.
- Authored idempotent PostgreSQL backfill script `backend/migrations/V009__legacy_classroom.sql` with roster validation before cutover.

#### **E10 — Durable Routine Action History & Undo/Redo** · Merged via `#18` (`3857602`) · **Status: Done**
- Replaced volatile in-memory undo with database-persisted `RoutineChange` / `RoutineHistory` storing actor, classroom, stable slot ID, `operationId` (grouping multi-row edits), revision numbers, and serialized before/after JSON snapshots.
- Supports **Undo** and **Redo** with plain-language previews, `409 Conflict` detection when a concurrent edit or time overlap has occurred since the snapshot, closing of superseded redo branches, and re-verification of active classroom membership & CR permissions.

---

### 2.2 Dev2 — Ahmed Kaif (`@beyonder486`)
Dev2 implemented the academic domain features (routine, subjects, notices, assignments, forms, uploads, comments), documentation/demo infrastructure, and all three Phase-2 academic workflow extensions (E11, E12, E13). Dev2 also reviews Dev1's pull requests.

#### **E2 — Routine & Notices** · `feature/E2-routine-notices` · **Status: Done**
- **E2-S1 (Academic Core Entities):** Created `Subject` (M:M teachers via `teacher_subjects`), `RoutineSlot` (weekday, start/end `LocalTime`, room, subject, optional teacher), and `Notice` (title, body, `pinned`, author).
- **E2-S2 (`SubjectController` & `SubjectService`):** Full Subject CRUD (`CR`/`ADMIN` write, authenticated read, duplicate code `409`, non-teacher rejection `400`, delete conflict `409` if referenced by routine slots or assignments).
- **E2-S3 (`RoutineController`, Composite & Memento):** Modeled schedule hierarchy via **Composite** (`WeekRoutine` → `DayRoutine` → `SlotLeaf`, assembled by `RoutineAssembler`), enforced time validation & day overlap `409` checks, and added **Memento** (`RoutineMemento`, `RoutineCaretaker`) undo on `/api/v1/routine/undo`.
- **E2-S4 (`CachingRoutineServiceProxy`):** Implemented **Proxy** (`@Primary`) over `RoutineQueryServiceImpl` caching weekly reads and invalidating on any slot mutation/undo.
- **E2-S5 (`NoticeController` & `NoticeService`):** Paginated, pinned-first, keyword-searchable notices (`CR`/`TEACHER` create; author or `ADMIN` edit/delete).
- **E2-S6 (Frontend Routine & Notices):** Wired `#routine` (weekly timetable + CR editor + Undo modal) and `#notices` (pinned badges + search + create/edit/delete) in `frontend/js/app.js`.
- **E2-S7 (Tests):** `RoutineAssemblerTest`, `CachingRoutineServiceProxyTest`, `RoutineServiceTest`, `NoticeServiceTest`, `SubjectServiceTest`, `RoutineControllerIT`, `NoticeControllerIT`, `SubjectControllerIT`.

#### **E3 — Assignments, Forms, Comments & Uploads** · `feature/E3-assignments` · **Status: Done**
- **E3-S1 (Coursework Entities):** Created `Assignment` (with `Assignment.Builder`), `AssignmentStatus` (`DRAFT`, `PUBLISHED`, `CLOSED`), `Submission` (unique `(assignment_id, student_id)`), `Comment` (`PUBLIC`, `TEACHER_ONLY`), `ClassForm`, `FormResponse`, and `Attachment`.
- **E3-S2 (`AssignmentController`, State, Strategy & Factory Method):** Applied **State** (`DraftState`, `PublishedState`, `ClosedState`, `AssignmentStateFactory`) to guard edit/publish/close/student-visibility rules, **Strategy** (`DueDateSort`, `NewestSort`, `SubjectSort`, `AssignmentSortRegistry`) for sorting, and **Factory Method** (`common.pattern.PostFactory`) for uniform post creation.
- **E3-S3 (Per-Student Completions):** Added `POST`/`DELETE /api/v1/assignments/{id}/complete` (`STUDENT`), status filter (`pending`/`completed`), and `GET /assignments/{id}/submissions` (`TEACHER`/`CR`).
- **E3-S4 (`CommentController` & Visibility Strategy):** Built flat assignment comments with **Strategy** (`CommentVisibilityConfig` injecting `Map<CommentVisibility, CommentVisibilityStrategy>` with `PublicVisibility` and `TeacherOnlyVisibility` hiding `TEACHER_ONLY` questions from other students).
- **E3-S5 (File Upload Pipeline):** Implemented **Chain of Responsibility** (`FileNotEmptyValidator` → `FileSizeValidator` → `ContentTypeValidator` → `RoleValidator`), **Abstract Factory** (`StorageFactory`: `LocalStorageFactory` active, `CloudStorageFactory` stubbed for future S3), **Template Method** (`AbstractUploadHandler.handle()` → `AttachmentUploadHandler`), and **Facade** (`UploadFacade`) backing `FileController` (`/api/v1/files`).
- **E3-S6 (`FormController`):** External form links with deadlines (`CR`/`TEACHER` CRUD), student submission toggles (`400` after deadline), and response counts.
- **E3-S7 (Frontend Assignments & Forms):** Wired `#assignments` (filter chips, status tabs, upload via `Api.upload`, inline comment drawer, student completion) and `#forms`.
- **E3-S8 (Tests):** `AssignmentStateTest`, `AssignmentServiceTest`, `CommentServiceTest`, `UploadValidationChainTest`, `FormServiceTest`, `PostFactoryTest`, `AssignmentControllerIT`, `CommentControllerIT`, `FileControllerIT`, `FormControllerIT`.

#### **E8 — Documentation & Demo** · `feature/E8-docs` · **Status: In review / Continuous**
- **E8-S1 (`README.md` Overview):** Authored badges, live URL table, team roster, role capabilities table, tech stack, and verified design pattern table matching actual packages.
- **E8-S2 (Mermaid Diagrams):** Built Architecture flowchart, complete ER diagram matching JPA entities, and CI/CD pipeline flowchart in `README.md`.
- **E8-S3 (`docs/API.md`):** Documented every REST module (`Auth`, `Admin`, `Subjects`, `Routine`, `Notices`, `Assignments`, `Comments`, `Files`, `Forms`, `Assistant`, `E11`, `E12`, `E13`) with roles, payloads, error codes, and `curl` examples; OpenAPI Swagger UI active at `/swagger-ui.html`.
- **E8-S4 (Run & CI/CD Docs):** Documented local run steps, Docker commands, `.env` variables, Git workflow, and CI/CD behavior.
- **E8-S5 (`DemoDataSeeder` & Demo Script):** Built `DemoDataSeeder` (`@ConditionalOnProperty("app.demo-data=true")` creating demo admin/CR/teacher/student accounts, 3 subjects, 6 routine slots, 3 notices, 3 assignments, comments, and 1 form), `DemoDataSeederIT`, and a 15-minute team walkthrough in `docs/DEMO_SCRIPT.md`.

#### **E11 — Section Routines & Selective Copy** · `feature/E11-section-routines` (Merged via `#19`, `2af26ea`) · **Status: Done**
- Scoped `RoutineSlot` with nullable `classroom_id` and `section_id` (`ClassroomRoutineController` & `SectionRoutineService` under `/api/v1/classrooms/{roomId}/routine/**`) while keeping `/api/v1/routine` strictly isolated (`classroom IS NULL`).
- Added `RoutineException` (`routine_exceptions`: `CANCELLED` / `RESCHEDULED` keyed by `(slot_id, exception_date)`) so single-date cancellations/reschedules do not mutate recurring weekly templates.
- Computed cross-section `TeacherConflict` flags when a teacher is scheduled simultaneously across two sections in the same room.
- Extended `CachingRoutineServiceProxy` with section + week-date cache keys (`invalidateSection`, `invalidateRoom`).
- Implemented atomic `Copy routine` (`CopyScope`: `WEEK`, `DAY`, `SLOTS`) with clash preview (`RoutineCopyPreview`), explicit replacement confirmation (`409` otherwise), independent record cloning, and shared E10 `operationId` so undoing a copy restores overwritten slots and removes copied slots atomically.
- Tested by `SectionRoutineServiceTest` (6 unit) and `ClassroomRoutineControllerIT` (6 integration).

#### **E12 — Shared Classroom Feed, Teacher Workspace, Tags, References & Polls** · `feature/E12-classroom-feed` (Merged via `#20`, `fb6cbce`) · **Status: Done (merged in `develop`)**
- Unified deduplicated shared feed (`GET /feed`) + personal teacher/CR workspace (`GET /teaching`) in `ClassroomCourseworkController` / `ClassroomCourseworkService`, plus `AssignmentStatus.ARCHIVED` (`ArchivedState`) and archived notices/forms/polls.
- Multi-section tags (`All sections` or named sections) and `0..N` subject tags via `@ManyToMany` join tables formatted by `TagFormatter` (`"Sections A + B · Subject 3200"`, `"All sections · No subject"`), ensuring shared posts appear once and filter cleanly.
- Strict teacher authorship protection (`ClassroomAuthorshipGuard`): CRs and other teachers receive `403` when attempting to edit, delete, re-tag, attach, upload, or view student submissions on a teacher-authored post.
- Typed cross-post links (`PostReference`, `PostReferenceService`) connecting notices, assignments, and forms while validating source authorship + target visibility and hiding archived/inaccessible target titles (`accessible=false`).
- Classroom attachment upload/download/delete using `UploadValidationChain.validateFileOnly`.
- Classroom **Polls** (`Poll`, `PollOption`, `ClassroomPollController`, `ClassroomPollService`): supports all 4 modes of **`ANONYMOUS` / `NAMED`** voter identity × **`AFTER_VOTE` / `AFTER_CLOSE`** result visibility, enforcing strict ballot privacy by storing voter eligibility in `PollVoterRecord` physically separate from nullable-voter `PollBallot` rows.
- Tested by `TagFormatterTest` (3), `ClassroomPollServiceTest` (4), `ClassroomFeedAndTeachingIT` (5), and `ClassroomPollControllerIT` (2).

#### **E13 — Threaded Public & Private Assignment Discussions** · `feature/E13-threaded-discussions` (`04445a7`) · **Status: In review (PR #21)**
- Extended `Comment` with `classroom_id`, `parent_comment_id`, `comment_recipients`, and `CommentVisibility.PRIVATE` + `PrivateVisibility` strategy (`V013__threaded_comment_recipients.sql` backfills legacy `TEACHER_ONLY` comments into explicit `comment_recipients`).
- Implemented `ClassroomDiscussionController` & `ClassroomDiscussionService`:
  - `GET /assignments/{id}/discussion/recipients` lists eligible approved classroom members and flags the assignment author.
  - `POST /assignments/{id}/comments` enforces the **narrowing rule** server-side: public parents accept public or private replies; private parents reject `PRIVATE → PUBLIC` (`400`), reject adding outsiders or unincluded assignment teachers outside the parent's audience (`400`), and reject replies to invisible private parents (`403`). **Teacher ownership of the assignment does NOT implicitly grant access to private threads addressed to others.**
  - Removing or unapproving classroom membership (`approved=false`) immediately revokes read, write, and recipient-selection access (`403` / `400`).
  - Filtered `visibleReplyCount`, `?q=` search results, and assignment preview `visibleCommentCount` prevent hidden reply snippets/counts from leaking to excluded users; `DocumentCollector` never indexes comments.
  - Added frontend nested thread rendering, reply audience locking, one-click `"Private to assignment teacher"` shortcut, member checkboxes, and live `"Who can read this"` preview in `frontend/js/app.js`.
- Tested by `ClassroomDiscussionServiceTest` (7 unit) and `ClassroomDiscussionControllerIT` (5 integration).

---

### 2.3 Dev3 — Md. Manjar Hossan (`2207029`, `@Manjar_2207029`)
Dev3 owns real-time group chat & event notifications (E4), the Google Gemini AI (RAG) assistant (E5), and Prometheus/Grafana observability + second deployment (E7).

#### **E4 — Group Chat & Notifications** · `feature/E4-chat` · **Status: In progress (S1–S3 pushed on feature branch, pending rebase & completion into `develop`)**
- **E4-S1 (`ChatMessage` Entity):** Persisted sender, content (`<= 2000`), `sentAt`, soft-`deleted` flag in `chat_messages`.
- **E4-S2 (WebSocket/STOMP + Mediator):** Configured `/ws` STOMP broker (`WebSocketConfig`), `StompAuthChannelInterceptor` authenticating JWTs on `CONNECT`, and `ClassChatRoom` (**Mediator**) coordinating message validation, DB persistence, `/topic/class` broadcasts, and live `/topic/presence` online rosters.
- **E4-S3 (REST Chat History):** `ChatController` providing paginated message history (`before=<ISO>`), sender/ADMIN soft-delete broadcast, and active user list.
- **E4-S4 (Observer Live Notifications — Remaining):** `ContentPublishedEvent` published via `ApplicationEventPublisher` from notices, assignments, and forms, consumed by `WebSocketNotificationListener` (**Observer**) over `NotificationChannel` (optional `LoggingChannel` **Decorator**) pushing live `/topic/notifications` events (and bound to approved room membership + E13 privacy when integrated onto `develop`).
- **E4-S5 (Frontend Chat & Toasts — Remaining):** Replacing mock `D.chat` in `app.js` with `@stomp/stompjs` client, history fetch, reconnect recovery, and notification toasts.
- **E4-S6 (Tests):** `ClassChatRoomTest`, `ChatServiceTest`, `WebSocketNotificationListenerTest`, `ChatControllerIT`, optional `ChatWebSocketIT`.

#### **E5 — AI (RAG) Assistant** · `feature/E5-rag-assistant` · **Status: Done**
- **E5-S1 (Google Gemini Adapter + Fallback):** Defined `LlmClient` (**Adapter**) implemented by `GeminiLlmAdapter` (REST calls to Gemini `generateContent` using `x-goog-api-key` header, 5s connect / 20s read timeouts, `ServiceUnavailableException` `503` on 429/5xx) and `FallbackLlmClient` (deterministic context-summary answer when `LLM_API_KEY` is blank), configured cleanly by `LlmConfiguration`.
- **E5-S2 (On-Demand Retrieval):** `DocumentCollector` reads live notices (`classroom IS NULL`), published assignments, and routine slots on demand without stale caches; `KeywordRetriever` (**Strategy** implementing `Retriever`) performs stop-word-filtered TF-IDF-style token scoring to rank top documents.
- **E5-S3 (`RagFacade` & `AssistantController`):** Exposed `/api/v1/assistant/ask` (`POST`), `/actions/{id}/confirm`, `/cancel`, `/undo`, and `/actions?status=PENDING` behind **Facade** `RagFacade.ask(user, prompt)`, returning `ANSWER` (with cited `AssistantSource` chips), `CLARIFY` (for ambiguous/incomplete inputs), or `CONFIRM` (before/after preview card).
- **E5-S4 (Command + State Action Pipeline):** Deterministic rule-based `IntentParser` + **Command** (`UpdateRoutineSlotCommand`, `CreateNoticeCommand`, `CommandFactory`) persisted as `AssistantAction` (`assistant_actions`). **State** (`PendingState`, `AppliedState`, `CancelledState`, `UndoneState`) enforces legal lifecycle transitions and creator/role authorization (enhanced in E10 to integrate with durable `RoutineHistory` revision checks).
- **E5-S5 (Frontend Assistant UI):** Built chat-like `#assistant` workspace in `app.js` with source chips linking to notices/assignments/routine, clarification memory, before→after diff grid, and Confirm/Cancel/Undo controls bypassing the offline queue.
- **E5-S6 (Tests):** `KeywordRetrieverTest`, `IntentParserTest`, `UpdateRoutineSlotCommandTest`, `CreateNoticeCommandTest`, `CommandFactoryTest`, `ActionStateTest`, `RagFacadeTest`, `AssistantControllerIT`.

#### **E7 — Bonus: Monitoring & Second Deployment** · `feature/E7-observability` · **Status: Not done (specified in `docs/epics/E7-observability.md`)**
- **E7-S1 (Spring Boot Actuator):** Add `spring-boot-starter-actuator` & `micrometer-registry-prometheus`, expose `health`, `info`, `prometheus`, `metrics`, secure `/actuator/prometheus` via HTTP Basic or Compose network isolation, and track business counters (`classsync_notices_created_total`, `classsync_assignments_completed_total`, `classsync_chat_messages_total`).
- **E7-S2 (Prometheus):** Add `prom/prometheus:v2.54.1` service to Compose scraping `app:8080/actuator/prometheus` every 15s via `monitoring/prometheus/prometheus.yml`.
- **E7-S3 (Grafana Dashboard):** Add `grafana/grafana:11.2.0` (`3001:3000`) with auto-provisioned Prometheus datasource and JSON dashboard (request rate, p95 latency, 5xx errors, JVM heap, business counters, uptime).
- **E7-S4 (Second Cloud Deployment):** Deploy the Docker image (`backend/Dockerfile`) to **Railway**, **Fly.io**, or **Koyeb** with managed PostgreSQL and platform config (`fly.toml` / `railway.json` / `koyeb.yaml`).
- **E7-S5 (Observability Docs):** Document Prometheus, Grafana screenshots, and second platform URL in `README.md`.

---

### 2.4 Planned Multi-Classroom Extensions (E14–E16)
Specified in `docs/epics/MULTI_CLASSROOM_PLAN.md` (not yet started):
- **E14 — AI-Assisted Classroom Changes:** Scope E5 assistant parsing/retrieval/actions to the active classroom & caller permissions (e.g., teacher bulk URL/deadline edits, CR dated class cancellations) with versioned re-preview and E10 undo.
- **E15 — Google Drive per Classroom:** Classroom CR connects Google Drive OAuth; uploads land in the room's dedicated Drive folder behind `StorageFactory` / `FileStorage` with handover/reconnect and compensating undo on attachment detach.
- **E16 — Migration Rehearsal, Two-Classroom Demo & Release:** Full staging rehearsal across two classrooms, sections, teachers, CRs, E10 undo, E12 feed/tags/polls, E13 private threads, E4 live chat, E14 AI batch actions, and E15 Drive uploads.

---

## 3. How Epics & Stories Link to One Another

Epics form a strict dependency DAG so data models, security contracts, and shared abstractions stabilize before downstream features depend on them:

```mermaid
flowchart TD
    E0["E0: Repo, CI, Branch Rules (Dev1)"] --> E1["E1: Security, JWT, User/Role, ApiError (Dev1)"]
    E1 --> E2["E2: Subjects, Routine, Notices (Dev2)"]
    E1 --> E4["E4: STOMP Chat & Notifications (Dev3)"]
    E1 --> E6["E6: Docker, Compose, CI Build & Render (Dev1)"]
    E2 --> E3["E3: Assignments, Forms, Comments, Uploads (Dev2)"]
    E2 --> E5["E5: AI RAG Assistant (Dev3)"]
    E3 --> E5
    E3 --> E4S4["E4-S4: Notice/Assignment Notification Observer"]
    E1 --> E9["E9: Multi-Classroom Membership & V009 (Dev1)"]
    E2 --> E10["E10: Durable Routine History & Undo/Redo (Dev1)"]
    E9 --> E10
    E9 --> E11["E11: Section Routines & Selective Copy (Dev2)"]
    E10 --> E11
    E9 --> E12["E12: Shared Feed, My Teaching, Tags, Refs & Polls (Dev2)"]
    E3 --> E12
    E12 --> E13["E13: Threaded Public & Private Discussions (Dev2)"]
    E11 --> E14["E14: Classroom AI Assistant (Planned)"]
    E12 --> E14
    E13 --> E4
    E12 --> E15["E15: Per-Classroom Google Drive (Planned)"]
    E6 --> E7["E7: Actuator, Prometheus, Grafana & 2nd Deploy (Dev3)"]
    E2 & E3 & E5 & E6 --> E8["E8: README, Mermaid Diagrams, API Docs & Demo (Dev2)"]
    E13 & E4 & E14 & E15 & E7 --> E16["E16: Migration Rehearsal & Release (Planned)"]
```

### Concrete Cross-Epic Code Chains
1. **Identity → Authorization → Multi-Room Isolation (`E1 → E9 → E11/E12/E13`):**
   - `E1` creates `JwtAuthenticationFilter` + `CurrentUserProvider` + `ApiError`.
   - `E9` wraps room membership lookup inside `ClassroomService.requireMember(roomId)` and protects pre-E9 flat endpoints via `LegacyClassroomAccess`.
   - `E11`, `E12`, and `E13` all gate every route by calling `ClassroomService.requireMember` / `requireCrMember`, while reusing E1's `GlobalExceptionHandler` so `403`/`404`/`409` JSON error bodies remain identical across the app.
2. **Academic Content Progression (`E2 → E3 → E12 → E13`):**
   - `E2` establishes `Subject` and `Notice`. `E3` attaches `Assignment` to `Subject` + `Attachment`, adds `ClassForm`, and introduces flat `Comment` (`PUBLIC`/`TEACHER_ONLY`).
   - `E12` lifts `Notice`, `Assignment`, `ClassForm`, and `Attachment` into classrooms with nullable `classroom_id`, multi-section/subject `@ManyToMany` tags, `AssignmentStatus.ARCHIVED`, `PostReference`, `ClassroomAuthorshipGuard`, and polls.
   - `E13` upgrades `E3`'s `Comment` entity with `parent_comment_id`, `classroom_id`, `comment_recipients`, and `PrivateVisibility`, feeding filtered `visibleCommentCount` directly back into `E12`'s `ClassroomCourseworkService`, feed cards, and `AssignmentService` delete cleanup.
3. **Schedule & Reversal Pipeline (`E2 → E5 → E10 → E11`):**
   - `E2` creates `RoutineSlot`, `CachingRoutineServiceProxy`, and in-memory Memento undo.
   - `E5` adds `UpdateRoutineSlotCommand` that delegates slot updates through `RoutineService`.
   - `E10` makes every routine change durable (`RoutineChange` snapshots, revisions, conflict detection) and binds `E5`'s applied routine actions to persisted history.
   - `E11` extends `RoutineSlot` per section (`section_id`), adds `RoutineException`, and groups multi-slot `Copy routine` mutations under a single E10 `operationId`.
4. **RAG Privacy Boundary (`E2 + E3 + E5 + E9 + E12 + E13`):**
   - `DocumentCollector` indexes `Notice` (`classroom IS NULL`), `Assignment` (`PUBLISHED` only), and `RoutineSlot`. It intentionally **excludes** `DRAFT`/`ARCHIVED` assignments, `TEACHER_ONLY`/`PRIVATE` comments, and unpublished classroom rooms so private discussions never leak into AI responses.
5. **DevOps & Observability Stack (`E0 → E1 → E6 → E7`):**
   - `E0` establishes the `build-and-test` CI check and branch protection; `E1` externalizes all secrets to env vars; `E6` containerizes the app (`Dockerfile`), networks PostgreSQL + Backend + Nginx (`docker-compose.yml`), adds Docker CI verification, and deploys to Render; `E7` plugs Actuator + Prometheus + Grafana into the same Compose network and SecurityConfig.

---

## 4. Design Patterns Used in ClassSync

Verified against `backend/src/main/java/edu/kuet/classsync/` and `frontend/js/api.js`:

| # | Pattern | Epic | Concrete Classes / Modules | How & Why It Works Here |
|---|---|---|---|---|
| 1 | **Builder** | E1, E3 | `User.Builder`, `ApiError.Builder`, `Assignment.Builder` | Fluent, readable, validated construction of multi-field entities and immutable error DTOs without Lombok hiding intent. |
| 2 | **Factory Method** | E3, E5 | `common.pattern.PostFactory` (`PostType`, `PostDraft`), `rag.command.CommandFactory` | `PostFactory.create()` returns the right entity (`Notice`, `Assignment`, `ClassForm`) uniformly; `CommandFactory` instantiates `AssistantCommand` implementations from `ParsedIntent`. |
| 3 | **Abstract Factory** | E3 | `upload.storage.StorageFactory`, `LocalStorageFactory`, `CloudStorageFactory`, `FileStorage`, `UrlResolver` | Couples matching `FileStorage` + `UrlResolver` families selected at runtime by `app.storage.type=local\|cloud`, enabling seamless future migration from disk to S3/Google Drive. |
| 4 | **Strategy** | E1, E3, E5, E13 | `PasswordPolicy` (`DefaultPasswordPolicy`); `AssignmentSortStrategy` (`DueDateSort`, `NewestSort`, `SubjectSort`, `AssignmentSortRegistry`); `CommentVisibilityStrategy` (`PublicVisibility`, `TeacherOnlyVisibility`, `PrivateVisibility`, `CommentVisibilityConfig`); `Retriever` (`KeywordRetriever`) | Swaps validation rules, sorting queries, comment authorization filters, and RAG retrieval scoring cleanly without `if/else` chains. |
| 5 | **State** | E3, E5, E12 | `AssignmentState` (`DraftState`, `PublishedState`, `ClosedState`, `ArchivedState`, `AssignmentStateFactory`); `AssistantActionState` (`PendingState`, `AppliedState`, `CancelledState`, `UndoneState`, `AssistantActionStateFactory`) | Encapsulates valid lifecycle transitions per status (`DRAFT → PUBLISHED → CLOSED → ARCHIVED`; `PENDING → APPLIED/CANCELLED`, `APPLIED → UNDONE`) and student visibility rules cleanly, throwing `400`/`409` on illegal transitions. |
| 6 | **Proxy** | E1, E2, E11 | `CachingRoutineServiceProxy` (`@Primary` implementing `RoutineQueryService` over `RoutineQueryServiceImpl`); `frontend/js/api.js` | Caches legacy and section+week routine views transparently with targeted cache invalidation (`invalidateSection`, `invalidateRoom`), while `api.js` proxies all frontend HTTP calls to inject JWTs, catch 401s, and queue offline writes. |
| 7 | **Adapter** | E1, E5 | `LlmClient` (`GeminiLlmAdapter`, `FallbackLlmClient`); `frontend/js/api.js` | Adapts Google Gemini's `generateContent` HTTP JSON schema (and a deterministic offline fallback) behind one `LlmClient.complete()`/`completeJson()` contract; `api.js` adapts browser `fetch` + `ApiError`. |
| 8 | **Composite** | E2, E11 | `RoutineComponent`, `WeekRoutine`, `DayRoutine`, `SlotLeaf`, `RoutineAssembler` | Represents the schedule tree (`Week → Day → Slot`) uniformly so `totalSlots()` and structured API serialization traverse one clean tree. |
| 9 | **Facade** | E3, E5 | `UploadFacade`, `RagFacade` | Simplifies multi-subsystem coordination (`UploadFacade.uploadClassroomFile()` runs validation chain → storage factory → template upload handler → URL resolver; `RagFacade.ask()` runs intent parsing → retrieval → LLM → command creation) behind a single controller call. |
| 10 | **Memento** | E2, E10 | `RoutineMemento`, `RoutineCaretaker`; persisted `RoutineChange` / `RoutineHistory` | Captures before/after routine slot snapshots (`RoutineMemento`) and durable DB snapshots (`RoutineChange`) so CRs can undo/redo slot mutations safely without exposing internal storage representation. |
| 11 | **Chain of Responsibility** | E3, E12 | `UploadValidator` (`FileNotEmptyValidator` → `FileSizeValidator` → `ContentTypeValidator` → `RoleValidator`), `UploadValidationChain` | Passes uploaded files through composable validation links in order, halting immediately on empty files, oversized payloads (`>10MB`), disallowed MIME/extensions, or unauthorized student roles. |
| 12 | **Template Method** | E3 | `AbstractUploadHandler` (`final handle()`), `AttachmentUploadHandler` | Fixes the upload lifecycle algorithm skeleton (`validate → store → persist → afterUpload`) while letting subclasses specialize persistence and post-upload hooks. |
| 13 | **Command** | E5, E10 | `AssistantCommand`, `UpdateRoutineSlotCommand`, `CreateNoticeCommand` | Encapsulates AI-proposed state mutations as serializable, reviewable objects supporting preview (`before()`/`after()`), deferred `execute()` on user confirmation, and deterministic `undo()`. |
| 14 | **Mediator & Observer** *(E4)* | E4 | `ChatMediator` / `ClassChatRoom` (Mediator); `ContentPublishedEvent` + `WebSocketNotificationListener` (Observer) | `ClassChatRoom` decouples WebSocket clients so nobody addresses peers directly; Spring's `ApplicationEventPublisher` decouples content services from STOMP notification delivery. |

---

## 5. Tools, Cloud Platforms, Infrastructure & Observability Deep Dive

### 5.1 Spring Boot 3.3.5, Spring Security, JWT & BCrypt
- **Spring Boot Starter Web & Validation:** Exposes `/api/v1/**` REST controllers validated with Jakarta Bean Validation (`@Valid`, `@NotBlank`, `@Size`) and converted into uniform `ApiError` responses by `GlobalExceptionHandler`.
- **Spring Security + JWT (`io.jsonwebtoken:jjwt` 0.12.6):**
  - Configured in `SecurityConfig` with `SessionCreationPolicy.STATELESS` and CSRF disabled (no server session cookies).
  - Passwords are hashed using **BCrypt** (cost factor 10) via `PasswordEncoder` (`PasswordConfig`).
  - On `/login`, `JwtService` mints an **HS256** signed token containing `sub` (normalized email), `uid`, `roles`, `jti` (random UUID), issued-at, and expiration (`app.jwt.expiration-minutes`, default 120).
  - Every request passes through `JwtAuthenticationFilter`, which parses the `Bearer` header, rejects tokens revoked in `TokenBlacklistService` (`/logout`), and populates `SecurityContextHolder`.
- **Spring Data JPA + Hibernate 6.5:** Object-relational mapping across `users`, `roles`, `subjects`, `routine_slots`, `routine_exceptions`, `routine_changes`, `notices`, `assignments`, `submissions`, `comments`, `comment_recipients`, `forms`, `form_responses`, `attachments`, `polls`, `poll_options`, `poll_voter_records`, `poll_ballots`, `post_references`, `classroom`, `class_section`, `classroom_member`, `assistant_actions`, plus E4's `chat_messages`. Uses `spring.jpa.open-in-view=false` and explicit `@EntityGraph` queries to prevent N+1/lazy-loading leaks.
- **OpenAPI / Swagger UI (`springdoc-openapi-starter-webmvc-ui` 2.6.0):** Automatically inspects all `@RestController` routes and DTO records to serve interactive API documentation at `/swagger-ui.html` and raw spec at `/v3/api-docs`.

### 5.2 PostgreSQL 16, H2 Test Profile & SQL Migrations
- **PostgreSQL 16 (`postgresql` runtime driver):** Used in local development (`dev` profile) and production (`prod` profile via Docker/Render). Configured strictly through environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`).
- **H2 In-Memory DB (`test` profile):** Configured in `application-test.properties` with `jdbc:h2:mem:testdb;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE` so tests emulate PostgreSQL identifiers/SQL behavior at high speed with zero external DB setup.
- **Explicit Versioned SQL Migrations (`backend/migrations/`):**
  - `V009__legacy_classroom.sql` — Backfills historical users into the designated `"Legacy classroom"` and `"General"` section inside an atomic transaction locked via `SHARE ROW EXCLUSIVE`, validating roles from an approved `e9_roster` temporary table before committing.
  - `V013__threaded_comment_recipients.sql` — Adds `classroom_id`, `parent_comment_id`, and `comment_recipients`, migrates legacy `TEACHER_ONLY` comments into explicit recipient rows (author + assignment author + approved room teachers), and asserts completeness in a `DO $$` verification block.

### 5.3 Docker & Docker Compose
- **Multi-Stage `backend/Dockerfile`:**
  1. **Build Stage (`maven:3.9.9-eclipse-temurin-17`):** Copies `pom.xml` first and runs `mvn dependency:go-offline` so Docker layer caching avoids re-downloading dependencies when Java code changes; then compiles and packages `app.jar` (`-DskipTests` because CI already executes tests).
  2. **Runtime Stage (`eclipse-temurin:17-jre-alpine`):** Minimal JRE-only Alpine image, creates non-root user/group `app`, creates `/app/uploads`, copies only the fat JAR, caps JVM heap via `JAVA_OPTS="-XX:MaxRAMPercentage=75"`, enables `SPRING_PROFILES_ACTIVE=prod`, exposes port `8080`, and runs a `HEALTHCHECK` calling `/api/v1/health` every 30s.
- **`docker-compose.yml`:** Starts the entire stack with a single `docker compose up --build`:
  - **`db` (`postgres:16-alpine`):** Persists DB storage in named volume `pgdata` and exposes a `pg_isready` healthcheck.
  - **`app`:** Built from `./backend`, injected with secrets from `.env` (git-ignored, modeled by `.env.example`), waits on `db` (`condition: service_healthy`), mounts named volume `uploads:/app/uploads`, and exposes `:8080`.
  - **`frontend` (`nginx:1.27-alpine`):** Serves static `./frontend` read-only on port `3000:80`.

### 5.4 Git Workflow, Branch Protection & GitHub Actions CI/CD
- **Git Branching Model (`docs/GIT_WORKFLOW.md`):**
  - `main`: Production branch — direct push blocked, requires PR + passing CI + 1 reviewer approval + merge commit.
  - `develop`: Default integration branch — squash-merge only, linear history, requires PR + passing `build-and-test` CI + approval.
  - `feature/E<n>-<slug>`: Short-lived feature branches rebased cleanly onto `origin/develop` after upstream squash-merges.
- **GitHub Actions (`.github/workflows/ci.yml`):** Triggers on pushes/PRs targeting `develop` or `main`:
  1. **`build-and-test`:** Sets up Temurin JDK 17 with Maven cache, executes `mvn -B clean verify` in `backend/`, uploads `target/surefire-reports/`, and publishes inline JUnit check annotations via `dorny/test-reporter@v1`.
  2. **`docker-build`:** Runs after `build-and-test` passes and validates `docker build -t classsync-api:ci ./backend` succeeds without regressions.
  3. **`deploy` (E6-S5 target):** Triggered only on push to `main` (post-merge), firing Render Deploy Hook webhooks via GitHub repository secrets and polling `/api/v1/health`.

### 5.5 Render (Cloud Hosting, Managed DB & Deploy Hooks)
**Render** hosts the public three-tier production stack specified in `docs/epics/E6-docker-cicd.md`:
1. **Managed PostgreSQL (`classsync-db`):** Free-tier Render PostgreSQL instance connected internally via `jdbc:postgresql://<internal-hostname>:5432/classsync`.
2. **Backend Docker Web Service (`classsync-api`):** Builds directly from `./backend/Dockerfile` (`rootDir: backend`, `runtime: docker`). Render injects `PORT` dynamically (read by Spring Boot `server.port=${PORT:8080}`), checks `/api/v1/health`, and reads `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (auto-generated), `CORS_ALLOWED_ORIGIN`, `ADMIN_*`, and `LLM_*` from Render environment variables.
3. **Frontend Static Site (`classsync-frontend`):** Publishes `./frontend` with zero build step. At runtime in the browser, `frontend/js/config.js` detects whether `location.hostname` is `localhost`/`127.0.0.1` (using `http://localhost:8080/api/v1`) or production (switching to the Render API URL `https://classsync-api-86ns.onrender.com/api/v1`).
4. **Why Auto-Deploy Is Disabled:** Render's native auto-deploy is set to `false` so every production release passes GitHub Actions (`build-and-test` + `docker-build`) first; only then does GitHub Actions trigger Render's `RENDER_DEPLOY_HOOK_URL` and `RENDER_FRONTEND_DEPLOY_HOOK_URL` secrets.
5. **Free-Tier Behavior:** Render free web services spin down after ~15 minutes of inactivity, causing a cold-start delay of ~30–60s on the first request after idle.

### 5.6 Observability: Spring Boot Actuator, Micrometer, Prometheus & Grafana
Planned and fully specified under **E7** (`docs/epics/E7-observability.md`) and wired into the architecture diagram:
1. **Spring Boot Actuator & Micrometer (`E7-S1`):**
   - Adding `spring-boot-starter-actuator` and `micrometer-registry-prometheus` turns Spring Boot runtime telemetry (HTTP latency histograms, Tomcat threads, HikariCP DB pool, JVM heap/GC, process uptime) into Prometheus-formatted metrics at `/actuator/prometheus`, plus Kubernetes/Render-ready probes at `/actuator/health` and build metadata at `/actuator/info`.
   - Domain services emit custom business **Counters**: `classsync_notices_created_total`, `classsync_assignments_completed_total`, and `classsync_chat_messages_total`.
   - `SecurityConfig` leaves `/actuator/health/**` and `/actuator/info` public while protecting `/actuator/prometheus` via HTTP Basic (`PROMETHEUS_USER`/`PROMETHEUS_PASSWORD`) or internal Docker Compose network isolation.
2. **Prometheus (`E7-S2`, `prom/prometheus:v2.54.1`):**
   - Runs in `docker-compose.yml` on port `9090` mounting `monitoring/prometheus/prometheus.yml`, scraping `app:8080/actuator/prometheus` every **15 seconds** and storing time-series samples locally.
3. **Grafana (`E7-S3`, `grafana/grafana:11.2.0`):**
   - Runs in `docker-compose.yml` on port `3001` (`GRAFANA_ADMIN_PASSWORD` from `.env`).
   - Uses **IaC provisioning** so dashboards appear automatically on startup without manual UI clicks:
     - `datasources/prometheus.yml` sets `http://prometheus:9090` as default datasource.
     - `dashboards/dashboards.yml` + `dashboards/classsync.json` load a 6-panel dashboard querying PromQL:
       1. **HTTP Request Rate:** `sum(rate(http_server_requests_seconds_count[1m])) by (uri)`
       2. **p95 Latency:** `histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket[5m])) by (le, uri))` (with percentile histograms enabled)
       3. **5xx Error Rate:** `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))`
       4. **JVM Heap Memory:** `jvm_memory_used_bytes{area="heap"}`
       5. **Business Counters:** Notices created, assignments completed, chat messages
       6. **Service Uptime:** `process_uptime_seconds`

### 5.7 Second Deployment Platform (Railway / Fly.io / Koyeb)
Because the backend packages as a self-contained non-root container via `backend/Dockerfile` and reads 100% of configuration from standard 12-factor environment variables (`PORT`, `SPRING_PROFILES_ACTIVE`, `DB_*`, `JWT_*`, `CORS_ALLOWED_ORIGIN`, `LLM_*`), E7-S4 deploys the exact same image + managed PostgreSQL database to a second cloud provider (**Railway**, **Fly.io**, or **Koyeb**) via its declarative config (`railway.json` / `fly.toml` / `koyeb.yaml`), demonstrating cloud portability and bonus zero-lock-in deployment.

### 5.8 AI (RAG) Assistant & Google Gemini API
- **Retrieval-Augmented Generation (`edu.kuet.classsync.rag`):**
  - Instead of maintaining an out-of-date vector database, `DocumentCollector` dynamically builds live `Document` records from notices, published assignments, and routine slots on each query.
  - `KeywordRetriever` tokenizes queries, drops stop words, and ranks top-matching sources deterministically.
  - `LlmConfiguration` binds `GeminiLlmAdapter` when an API key is configured (`POST {baseUrl}/models/{model}:generateContent` with `x-goog-api-key` header and strict 5s/20s HTTP timeouts via Spring `RestClient`), falling back to `FallbackLlmClient` when offline or unconfigured (and `FakeLlmClient` during automated CI tests).
  - Action mutations never rely blindly on LLM hallucinations: `IntentParser` deterministically extracts move/notice intents, asks `CLARIFY` questions when ambiguous, persists a `PENDING` `AssistantAction` with `before`/`after` previews, and executes only upon explicit confirmation by an authorized `CR` or `TEACHER`.

### 5.9 Progressive Web App (PWA), Service Worker & Offline Sync
- **`frontend/manifest.webmanifest`:** Defines app name, theme color (`#e8300f`), background (`#120605`), SVG icon, and `"display": "standalone"` so desktop/mobile browsers can install ClassSync directly from the **Install app** prompt.
- **Service Worker (`frontend/sw.js`):** Caches core shell assets (`index.html`, `theme.css`, `config.js`, `api.js`, `data.js`, `app.js`, `manifest.webmanifest`, `icons/icon.svg`) using a **network-first with cache fallback** strategy so deploys reflect immediately when online while keeping the UI launchable offline. API routes bypass SW cache (`cache: 'no-store'`) to ensure session/classroom permissions are always verified live.
- **Offline Queue (`frontend/js/api.js`):** Mutation requests made when offline (excluding `FormData` uploads and `{queueable: false}` sensitive classroom/assistant/auth actions) are queued in `localStorage` bound to the current `userId`, automatically replayed in FIFO order on the browser `online` event, and cleared on logout.

### 5.10 Automated Testing Stack (JUnit 5, Mockito, MockMvc)
- **Unit Tests (`*Test.java`):** Fast JUnit 5 + Mockito tests mocking repositories and external collaborators (strategies, state machines, upload validators, RAG parser/commands, tag formatting, poll privacy, discussion narrowing).
- **Integration Tests (`*IT.java`):** Full `@SpringBootTest` + `MockMvc` suites annotated with `@IntegrationTest` (`@ActiveProfiles("test")`) exercising Spring Security filters, real SQL/JPA persistence on H2, transaction rollbacks/cleanups, HTTP status codes, and JSON contracts via `TestAuthHelper`.
- **Current Suite Totals (`mvn -B clean verify` at `feature/E13-threaded-discussions`):** **157 tests passing** (**93 unit + 64 integration**, 0 failures, 0 errors, 0 skipped), enforced cleanly on every Pull Request by GitHub Actions.
