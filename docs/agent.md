# agent.md — Instructions for AI agents and developers

Read this file first, before any work in this repository.

> **Always, without being asked:** when an epic's status changes (especially to **Done**), update it in **every** place it appears, in the same commit:
> 1. the §4 status board below,
> 2. the epic heading in `docs/TEAM_PLAN.md` §6 (`· Status: **Done**`) plus its story checkboxes,
> 3. the `| Status |` row and Definition-of-Done checkboxes in `docs/epics/E<n>-*.md`,
> 4. anywhere else the epic's status is mentioned (README, API.md notes, …).
>
> The developer should never have to remind you of this.

## 1. Read before working
1. [docs/PROJECT_GUIDELINE.md](PROJECT_GUIDELINE.md) is the course requirements and marking rubric. Everything must satisfy it.
2. [docs/TEAM_PLAN.md](TEAM_PLAN.md) holds the epics, stories, owners, DB design, pattern map and test quota.
3. [docs/epics/CONVENTIONS.md](epics/CONVENTIONS.md) is the shared package layout, REST/error/security/test conventions and Definition of Done.
4. **`docs/epics/E<n>-*.md` is the detailed spec of the epic you are working on** (entities, endpoints, roles, patterns, exact test names, acceptance criteria). Implement exactly what it says. If something is unclear or conflicts, ask the developer, then record the decision in §6 below.
5. [docs/GIT_WORKFLOW.md](GIT_WORKFLOW.md) covers branching, commit commands, PRs and the review process.
6. [docs/API.md](API.md) lists the endpoints that already exist. Append yours.

## 2. How to work on an epic
When a developer says "work on Epic E<n>":
1. Check the status board below. Confirm the epic's dependencies (listed in the epic spec header) are Done.
2. Branch from an up-to-date `develop`: `git switch develop && git pull && git switch -c feature/E<n>-<slug>`.
3. Set the epic to **In progress** on the board below.
4. Implement the stories in order. Make one or more small Conventional Commits per story, e.g. `feat(routine): add RoutineSlot entity` with `Refs E2-S1` in the body.
5. Write the epic's tests (the exact names are in the spec). `cd backend && mvn clean verify` must pass.
6. Tick finished stories in TEAM_PLAN §6, update the epic status in all 3 places (§3), update the test tracker (§5), and append endpoints to `docs/API.md`.
7. **AI agents must not push or open the PR themselves.** Commit locally, then tell the developer to push and open a PR into `develop` using GIT_WORKFLOW §3. Set the status to `In review`.

### Short version: what a developer does to complete an epic
1. **Sync**: `git switch develop && git pull origin develop`
2. **Branch**: `git switch -c feature/E<n>-<slug>`
3. **Tell the agent**: "Read docs/agent.md and implement Epic E<n>". The agent follows `docs/epics/E<n>-*.md`.
4. **Commit per story** (Conventional Commits) and run `cd backend && mvn clean verify`.
5. **Update docs in the same branch**: tick stories in TEAM_PLAN, set the status here to `In review`, update the test tracker, add rows to `docs/API.md`.
6. **Push and open a PR into `develop`**: `git push -u origin feature/E<n>-<slug>`, then a PR with base `develop`, reviewer **Dev1** (Dev2 for Dev1's PRs). Wait for green CI.
7. **Fix review comments** with new commits and push again.
8. **After the merge**: sync `develop`, delete the branch, and mark the epic `Done` via a small `docs/…` PR into `develop` (GIT_WORKFLOW §5.1).

## 3. Hard rules
- Never commit or push to `main` directly. Direct pushes to `main` are an automatic fail.
- **`docs/` is never updated on `main`.** All docs changes go to `develop`, either in the epic PR or in a `docs/<topic>` branch PR. `main` only gets docs through a `develop → main` release PR. Never open a docs PR into `main`.
- **Keep docs in sync.** Before starting work, check for new docs on `develop` (`git fetch origin && git log HEAD..origin/develop -- docs/`). If there are any, rebase on `develop` first (GIT_WORKFLOW §5.1).
- Never add a `Co-Authored-By:` AI trailer or a "Generated with …" line to commits or PRs.
- No hardcoded credentials. Read them from env vars (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, …).
- Every endpoint is under `/api/v1/**` and protected by role (TEAM_PLAN §2).
- Use design patterns only where they fit, and name classes after them (TEAM_PLAN §4).
- Use the global exception handler and return `ApiError` JSON. Never return raw stack traces.
- The frontend talks to the backend only through `frontend/js/api.js`.

## 4. Epic status board
Status values: `Not done` · `In progress` · `In review` (PR open) · `Done` (merged into develop)
Keep this board, the TEAM_PLAN §6 epic headings and the `| Status |` row of each epic spec identical (see §3).

| Epic | Title | Owner | Branch | Status |
|---|---|---|---|---|
| E0 | Project Setup & Git Workflow | Dev1 | `feature/E0-project-setup`, `feature/E0-followup` | Done |
| E1 | Security, Users & Platform Core | Dev1 | `feature/E1-security-core` | Done |
| E2 | Routine & Notices | Dev2 | `feature/E2-routine-notices` | Done |
| E3 | Assignments, Forms, Comments & Uploads | Dev2 | `feature/E3-assignments` | Done |
| E4 | Group Chat & Notifications | Dev3 | `feature/E4-classroom-chat-notifications` | In review |
| E5 | AI (RAG) Assistant | Dev3 | `feature/E5-rag-assistant` | Done |
| E6 | Docker, CI/CD & Render Deployment | Dev1 | `feature/E6-docker-cicd` | Not done |
| E7 | Bonus: Monitoring & Second Deployment | Dev3 | `feature/E7-observability` | In progress |
| E8 | Documentation & Demo | Dev2 | `feature/E8-docs` | In review |
| E9 | Classroom membership and onboarding | Unassigned | `feature/E9-classroom-membership` | In progress |
| E10 | Durable routine history, preview, undo and redo | Unassigned | Local work on the E9 baseline | Implemented and tested locally |
| E11 | Section routines and selective copy | Dev2 | `feature/E11-section-routines` | Done |
| E12 | Shared classroom feed, teacher workspace, tags, references & polls | Dev2 | `feature/E12-classroom-feed` | In review |
| E13 | Threaded public and private assignment discussions | Dev2 | `feature/E13-threaded-discussions` | In review |
| E14 | AI-assisted classroom changes | Dev2 | `feature/E14-ai-classroom-changes` | In review |
| E15 | Google Drive per classroom | Dev2 | `feature/E15-google-drive-storage` | In review |

## 5. Test count tracker
| | Target | Current |
|---|---|---|
| Unit tests (service layer) | ≥ 20 (aim 25) | 123 |
| Integration tests (controller, MockMvc) | ≥ 10 (aim 12) | 90 |

## 6. Notes / decisions log
- Classroom Leave Policy & Demo Routine: `POST /api/v1/classrooms/{roomId}/leave` supports pending join-request withdrawal, immediate student/teacher departure (preserving authored coursework), sole-CR/teacher-creator `409` guard with atomic `successorEmail` promotion, E15 Google Drive `HANDOVER_REQUIRED` + refresh-token purge when an owning CR departs, and `AFTER_COMMIT` WebSocket presence eviction (`ClassroomLeavePolicyIT`, 6 ITs). `DemoDataSeeder` + `ClassroomDemoSeeder` seed KUET CSE 3-2 (`SEC - A` & `SEC - B`, 44 slots), CR `Rafsun Riasat`, and teachers `Waliul Sir`, `Nabil Faiyaz Sadi Sir`, and `Md. Nazirul Hasan Shawon Sir`.
- E4: Finished classroom-scoped live chat, presence, and durable live notifications (`V016__classroom_chat_and_private_notifications.sql`, `chat_messages` with `client_message_id` dedup, `classroom_notification_recipients`). `/ws` STOMP connections authenticate JWTs on `CONNECT` and enforce approved classroom membership in `StompAuthChannelInterceptor` across `/topic/classrooms/{roomId}/*` and `/app/classrooms/{roomId}/chat.send` (`ClassChatRoom` Mediator + multi-session per-room presence). `WebSocketNotificationListener` (`AFTER_COMMIT`) dispatches room/section notifications to `/topic/classrooms/{roomId}/notifications` and E13 `privateTargeted=true` notifications exclusively to `/user/{email}/queue/notifications`. `ClassroomCourseworkService`, `SectionRoutineService`, and `ClassroomDiscussionService` persist notifications inside business transactions, `GET /api/v1/classrooms/{roomId}/notifications?afterId=` supports reconnect catch-up, and `frontend/js/chat.js` + `frontend/js/app.js` wire room chat, live presence, catch-up, and `#toast` popups.
- E15: Per-classroom Google Drive storage (`V015__google_drive_classroom_storage.sql`, `classroom_drive_connections`, `drive_oauth_states`, `StorageType.GOOGLE_DRIVE`, `GoogleDriveFileStorage` behind `FileStorage`, `HttpGoogleDriveClient` / `GoogleDriveClient` adapter). Uses `drive.file` per-file scope, AES-256-GCM encrypted refresh tokens (`TokenEncryptor`), bounded transient retries, `Idempotency-Key` upload deduplication, `REQUIRES_NEW` expiry state writer (`ClassroomDriveStateWriter`), CR reconnect & handover preserving folder IDs, future-only folder changes, strict ClassSync membership download authorization with Google-side sharing boundary notice, and assignment attachment detach/undo (`driveFileDeleted=false`) respecting `ClassroomAuthorshipGuard`.
- E14: Classroom-scoped AI assistant (`/api/v1/classrooms/{roomId}/assistant/**`) and durable deduplicated notifications (`classroom_notifications`, `GET /api/v1/classrooms/{roomId}/notifications`, `V014__classroom_assistant_and_notifications.sql`). Supports grounded classroom Q&A (`DocumentCollector.collectForClassroom` excludes comments and other teachers' drafts), teacher coursework URL/deadline batch updates via `ClassroomCourseworkService` + `ClassroomAuthorshipGuard`, and CR single-occurrence (`RoutineException`) vs recurring (`SectionRoutineService` + E10 `RoutineHistory`) class cancel/reschedule with overlap/conflict previews. Confirmations bind to creator, `roomId`, SHA-256 `previewHash`, and target version snapshots (`409` on concurrent edits with `/repreview`, idempotent retries, and undo/redo).
- E13: Threaded classroom assignment discussions (`parent_comment_id`, `classroom_id`, `comment_recipients`, `CommentVisibility.PRIVATE`, `PrivateVisibility` strategy). Private reply narrowing enforced server-side in `ClassroomDiscussionService` (rejects `PRIVATE` → `PUBLIC`, rejects adding outsiders/unincluded teachers, rejects replying to invisible parents); assignment teacher ownership never grants implicit access to private threads addressed to others. Removed/unapproved classroom members immediately lose access. `V013__threaded_comment_recipients.sql` explicitly backfills legacy `TEACHER_ONLY` comments into `comment_recipients`; filtered `visibleReplyCount`, search (`?q=`), and assignment `visibleCommentCount` prevent hidden reply leaks, and `DocumentCollector` never indexes comments.
- E12: Classroom-scoped shared feed, personal My Teaching view, multi-section/0..N-subject tags (`TagFormatter`), typed cross-post references (`PostReferenceService` hiding archived/inaccessible target titles), `AssignmentStatus.ARCHIVED`, classroom file upload (`validateFileOnly`), strict teacher-author lock (`ClassroomAuthorshipGuard` blocks CR & other teachers from mutating or viewing submissions on teacher posts), and classroom polls (`Poll`, `PollOption`, `PollVoterRecord` separate from nullable-voter `PollBallot`) covering all 4 `ANONYMOUS`/`NAMED` × `AFTER_VOTE`/`AFTER_CLOSE` combinations.
- E11: Section-scoped routine (`classroom_id`, `section_id` on `routine_slots`; `routine_exceptions` for dated `CANCELLED`/`RESCHEDULED` overrides), cross-section teacher conflict flags, section+week caching in `CachingRoutineServiceProxy` (`invalidateSection`/`invalidateRoom`), and atomic `RoutineCopyRequest` (`WEEK|DAY|SLOTS`) sharing one E10 `operationId` for grouped undo/redo. Legacy `/api/v1/routine` filters `classroom IS NULL` so E2/E9/E10 compatibility is preserved.
- E10: clean Maven verification passed on the E9 baseline. Regression checks include stable IDs after delete/restore, a retried reversal, redo, cross-user refusal, conflicting edits and loss of membership. See Routine → Action history. Section routine copies are scheduled for E11.
- E9 local acceptance passed: clean Maven verification, PostgreSQL V009 demo-data rehearsal and two-user Edge approval flow. Production roster, backup, restored-copy rehearsal and release are outstanding.
- E9 compatibility: legacy content routes require an approved membership in the migrated classroom. New rooms expose scoped modules only. See the E9 compatibility decision and V009 SQL migration before rollout.
- E9: classroom approval gates the room workspace and its notice feed. A student key requests admission; a teacher invitation grants room-specific teaching access. See the [implementation notes and release gates](epics/MULTI_CLASSROOM_PLAN.md).
- Roles are `ADMIN`, `CR`, `TEACHER`, `STUDENT`, the guideline's ADMIN/SELLER/BUYER adapted to the class domain.
- Dev1 reviews all PRs. Dev2 reviews Dev1's own PRs, because GitHub blocks self-approval.
- Tests run on H2 (`test` profile). Dev and prod run on PostgreSQL.
- E1: tests need `-Dnet.bytebuddy.experimental=true` (set in surefire `argLine`) only because some devs run JDK 25 locally; CI uses JDK 17.
- E1: self-registration allows only STUDENT or CR; ADMIN promotes users to TEACHER via `PUT /api/v1/admin/users/{id}/roles`.
- E1: logout uses an in-memory JWT blacklist (per instance, cleared on restart), an accepted trade-off for a single Render instance.
- E1: shared test helpers `@IntegrationTest` and `TestAuthHelper` (`src/test/java/edu/kuet/classsync/support/`) are to be reused by every later epic.
- E2: Subject delete checks `routine_slots` usage (the `assignments` check will be added in E3); `RoutineController` mutations/undo require `ROLE_CR`; `NoticeController` PUT/DELETE allow `CR`, `TEACHER`, or `ADMIN` with author-or-ADMIN ownership enforced in `NoticeService`.
- E3: `SubjectService.delete` now checks both `routine_slots` and `assignments`; `PostFactory` moved to `common.pattern`; `CommentVisibilityConfig` wires `Map<CommentVisibility, CommentVisibilityStrategy>`; local file uploads store under `app.upload.dir` (20MB servlet limit, 10MB `FileSizeValidator`, `CloudStorageFactory` stubbed for future S3).
- E5: Assistant Q&A uses a Gemini `LlmClient` adapter or deterministic no-key fallback and on-demand keyword retrieval from notices, published assignments, and routines. Rule-based commands create persisted pending actions; only their creator can confirm/cancel/undo, with CR/Teacher role checks on mutations and source-backed replies in the frontend.
- E5-S4/S6: focused tests cover action parsing and clarification, routine command undo, lifecycle conflicts, notice creation/undo, role enforcement, and the controller routes.
- E8 (S1–S3): `README.md` expanded with Live URLs placeholders, team/roles, features, verified design-pattern map, Mermaid Architecture/ER/CI-CD diagrams, and API overview; `docs/API.md` expanded with notice/assistant `curl` examples and audited against merged E1/E2/E3/E5 endpoints (E4/E6/E7 slots marked pending merge/deployment for E8-S4/S5 + final pass).
- E8 (S4–S5): Added `DemoDataSeeder` (gated by `app.demo-data=true` / `DEMO_DATA`), `DemoDataSeederIT`, `docs/DEMO_SCRIPT.md`, and README run/env-var/Git-workflow/CI-CD sections; Live URLs and E4 demo chat messages to be filled in once E4/E6/E7 merge.
- E7: Added Spring Boot Actuator + Micrometer Prometheus (`health`, `info`, `prometheus`, `metrics`, health probes, HTTP request percentiles histogram), dedicated HTTP Basic security chain for `/actuator/prometheus` (`PrometheusAuthenticationProvider`) with ADMIN-only guard on remaining `/actuator/**` endpoints, `BusinessMetrics` counters (`classsync_notices_created` exported as `classsync_notices_total` under Prometheus Client 1.x OpenMetrics rules, `classsync_assignments_completed_total`, `classsync_chat_messages_total`) wired across both legacy and classroom-scoped services (`NoticeService`, `AssignmentService`, `ClassroomCourseworkService`, `ClassChatRoom`), Prometheus (`:9090`) and Grafana (`:3001`, datasource `uid: prometheus`, 6-panel `ClassSync` default home dashboard) in `docker-compose.yml` + `monitoring/**`, Railway config (`deploy/railway/railway.json`), `ActuatorIT` (6 ITs) + metric unit test coverage, and Monitoring / Second Deployment docs in `README.md` and `docs/API.md` (pending live second deployment URL and Docker Compose live verification).
