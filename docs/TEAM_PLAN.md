# ClassSync — Team Plan (Epics & Stories)

A Progressive Web App for a class. The **CR** uploads the routine, notices, assignments and forms. A **Teacher** posts assignments and documents tagged by subject, with comments. **Students** view everything, chat in a group and ask an AI (RAG) assistant. An **Admin** manages users and roles.

This plan must satisfy [PROJECT_GUIDELINE.md](PROJECT_GUIDELINE.md) (CSE 3220). Live epic status is tracked in [`agent.md`](agent.md). The Git and PR process is in [GIT_WORKFLOW.md](GIT_WORKFLOW.md).

---

## 1. Team & roles

| Dev | Epics owned | PR reviewer |
|---|---|---|
| **Dev1** | E0, E1, E6 | Dev1 reviews and approves **all** PRs. Dev1's own PRs are approved by **Dev2**, because GitHub does not let an author approve their own PR. |
| **Dev2** | E2, E3, E8 | |
| **Dev3** | E4, E5, E7 | |

> GitHub usernames: Dev1 = `A-Niyamul-Kabir-Sajid`, Dev2 = `beyonder486` (Ahmed Kaif), Dev3 = Manjar (`________`, fill in the GitHub username)

### Progress snapshot (2026-12-03)
| Epic | Owner | Status | Where the work is |
|---|---|---|---|
| E0 | Dev1 | Done | merged into `develop` (#1, #2, #4) |
| E1 | Dev1 | Done | merged into `develop` (#4) |
| E2 | Dev2 | Done | merged into `develop` (#5, #6) |
| E3 | Dev2 | In progress, 4/8 merged | S1–S3, S8 merged (#7); S4 comments + S5 uploads pushed on `feature/E3-assignments`, PR not opened yet; S6 forms API and S7 frontend not started |
| E4 | Dev3 | In progress, 0/6 merged | S1–S3 pushed on `feature/E4-chat` (1 commit, branched before #7, so it needs a rebase onto `develop`); S4 Observer, S5 frontend not started; S6 tests partial (2 unit + 1 IT) |
| E5 | Dev3 | Not started | — |
| E6 | Dev1 | Not started | CI workflow exists from E0; no Dockerfile / compose / Render yet |
| E7 | Dev3 | Not started | — |
| E8 | Dev2 | Not started | README is still the short E0 version |

Tests on `develop`: 14 unit-test classes, 6 integration-test classes (both feature branches add more).

## 2. Architecture (summary)
- **Backend**: Java 17, Spring Boot 3, package-by-module under `edu.kuet.classsync.*`. It exposes a REST API under `/api/v1/**` plus WebSocket (STOMP) at `/ws`.
- **Database**: PostgreSQL (dev/prod, via Docker) with JPA/Hibernate. Tests use H2 (profile `test`).
- **Security**: Spring Security, BCrypt, JWT (stateless) and method-level security (`@PreAuthorize`).
- **Application roles**: `ADMIN`, `CR`, `TEACHER`, `STUDENT`. These are the guideline's ADMIN/SELLER/BUYER adapted to the class domain: CR and TEACHER act as content producers, STUDENT as consumer.
- **Frontend**: a static PWA in `frontend/` that talks to the backend only through `js/api.js`.
- **AI assistant (E5)**: the Google Gemini API (key from Google AI Studio), called over REST behind an `LlmClient` adapter. The app falls back to a template answer when no key is set.
- **Delivery**: Docker and docker-compose (app + PostgreSQL), GitHub Actions CI/CD, and auto-deploy to Render from `main`.

## 3. Database (target ≥ 6 tables, all relationship types)
| Table | Relationships |
|---|---|
| `users` | M:M `roles` via `user_roles`; 1:M notices, assignments, comments, chat_messages |
| `roles` | M:M `users` |
| `user_roles` | join table (M:M) |
| `subjects` | 1:M assignments, routine_slots; M:M teachers via `teacher_subjects` |
| `routine_slots` | M:1 subject, M:1 teacher (user) |
| `notices` | M:1 author (user) |
| `assignments` | M:1 subject, M:1 author; 1:M comments, submissions |
| `submissions` | M:1 assignment, M:1 student (per-student complete/pending) |
| `comments` | M:1 assignment, M:1 author; visibility PUBLIC / TEACHER_ONLY |
| `forms`, `form_responses` | 1:M responses, M:1 user |
| `chat_messages` | M:1 sender (user) |
| `attachments` | uploaded files; 1:1 from assignment, M:1 uploader |
| `assistant_actions` | M:1 created_by (user); RAG pending/applied commands |

## 4. Design-pattern map (use only where it genuinely fits)
| Pattern | Where | Epic |
|---|---|---|
| Builder | `User`, `ApiError`, `Assignment` builders | E1, E3 |
| Strategy | Password policy; comment visibility; sort/filter by subject/date | E1, E3 |
| Proxy | `CachingRoutineServiceProxy`; frontend offline-aware `api.js` | E2, E1 |
| Composite | Routine = Week → Day → Slot | E2 |
| Memento | Routine editor undo | E2 |
| Factory Method | `PostFactory` (Notice / Assignment / Form) | E3 |
| Chain of Responsibility | Upload validation (size → type → role) | E3 |
| Template Method | `AbstractUploadHandler` (validate → store → persist) | E3 |
| State | Assignment status Draft → Published → Closed | E3 |
| Abstract Factory | `StorageFactory` (local / cloud storage) | E3 |
| Mediator | `ChatRoom` between sessions | E4 |
| Observer | Notify on new notice/assignment | E4 |
| Adapter | `GeminiLlmAdapter` (Google Gemini API → `LlmClient` interface) | E5 |
| Facade | `RagFacade.ask()` | E5 |
| Command | RAG actions with `undo()` after confirmation | E5 |

## 5. Testing quota (guideline: ≥ 20 unit, ≥ 10 integration; target 25 / 12)
| Epic | Unit (Service, JUnit + Mockito) | Integration (Controller, SpringBootTest + MockMvc) |
|---|---|---|
| E1 | 6 | 3 |
| E2 | 5 | 2 |
| E3 | 6 | 3 |
| E4 | 3 | 2 |
| E5 | 5 | 2 |
| **Total** | **25** | **12** |

---

## 6. Epics & stories

This section is the summary. **The detailed, implementable spec for each epic is in [`docs/epics/`](epics/)**, and shared rules are in [epics/CONVENTIONS.md](epics/CONVENTIONS.md). Each story is one or more commits on the epic's branch. Branch names follow `feature/E<n>-<slug>`. Tick a story `[x]` when it is merged.

### E0 — Project Setup & Git Workflow · **Dev1** · `feature/E0-project-setup` · Status: **Done**

> **Full spec:** [epics/E0-project-setup.md](epics/E0-project-setup.md)
- [x] E0-S1 Save the project guideline, Jira-style team plan and detailed epic specs in `docs/`
- [x] E0-S2 Add `docs/agent.md` (agent instructions and epic status board)
- [x] E0-S3 Add `docs/GIT_WORKFLOW.md` (branching, PR, review guide)
- [x] E0-S4 Add a PR template (`.github/pull_request_template.md`)
- [x] E0-S5 Add a CI workflow `.github/workflows/ci.yml` (build + test on PRs)
- [x] E0-S6 GitHub settings: collaborators, `develop` branch, branch protection on `main` and `develop` (manual, see GIT_WORKFLOW §1)

**Done when**: `develop` exists, `main` and `develop` are protected, and CI runs on this PR.

### E1 — Security, Users & Platform Core · **Dev1** · `feature/E1-security-core` · Status: **Done**

> **Full spec:** [epics/E1-security-core.md](epics/E1-security-core.md)
- [x] E1-S1 PostgreSQL config with profiles (`dev`, `test` = H2, `prod`) and all credentials taken from env vars
- [x] E1-S2 Entities `User`, `Role` (M:M `user_roles`) and repositories; seed roles at startup
- [x] E1-S3 Register / Login / Logout / Me (`/api/v1/auth/**`): BCrypt, JWT, `Builder` for User, `Strategy` password policy
- [x] E1-S4 `SecurityConfig`: stateless JWT filter, URL rules, `@EnableMethodSecurity`, 401/403 JSON responses
- [x] E1-S5 `GlobalExceptionHandler` + `ApiError` (Builder) + custom exceptions (`NotFoundException`, `ConflictException`, …)
- [x] E1-S6 `UserController` (ADMIN): list, get, change role, delete user
- [x] E1-S7 Frontend: login/register screens, JWT stored and attached in `js/api.js`, role-aware navigation
- [x] E1-S8 Tests: 6 unit + 3 integration

### E2 — Routine & Notices · **Dev2** · `feature/E2-routine-notices` · Status: **Done**

> **Full spec:** [epics/E2-routine-notices.md](epics/E2-routine-notices.md)
- [x] E2-S1 Entities `Subject`, `RoutineSlot` (M:1 subject, M:1 teacher), `Notice` (M:1 author)
- [x] E2-S2 `SubjectController` CRUD (CR/ADMIN write, all read)
- [x] E2-S3 `RoutineController`: `GET /routine` (Composite Week → Day → Slot view), CRUD slots (CR only), `POST /routine/undo` (Memento)
- [x] E2-S4 `CachingRoutineServiceProxy` (Proxy) for the latest routine
- [x] E2-S5 `NoticeController` CRUD (CR/TEACHER write, all read), pagination, proper status codes
- [x] E2-S6 Frontend Routine and Notice pages wired to the API (replace mock data)
- [x] E2-S7 Tests: 5 unit + 2 integration

### E3 — Assignments, Forms, Comments & Uploads · **Dev2** · `feature/E3-assignments` · Status: **Done**

> **Full spec:** [epics/E3-assignments.md](epics/E3-assignments.md)
- [x] E3-S1 Entities `Assignment` (State: Draft/Published/Closed), `Submission`, `Comment`, `Form`, `FormResponse`
- [x] E3-S2 `AssignmentController` CRUD (TEACHER/CR), filter/sort by subject/date (Strategy); `PostFactory` reused
- [x] E3-S3 Per-student completion: `POST /assignments/{id}/complete`, `GET /assignments?status=pending|completed`
- [x] E3-S4 `CommentController`: `POST /assignments/{id}/comments {text, visibility}`; visibility Strategy hides TEACHER_ONLY comments from students
- [x] E3-S5 File upload: `AbstractUploadHandler` (Template Method) + validator chain (Chain of Responsibility) + `StorageFactory` (Abstract Factory)
- [x] E3-S6 `FormController` CRUD + submit a response
- [x] E3-S7 Frontend Assignments / Forms pages wired to the API
- [x] E3-S8 Tests: 6 unit + 3 integration

### E4 — Group Chat & Notifications · **Dev3** · `feature/E4-classroom-chat-notifications` · Status: **In review**

> **Full spec:** [epics/E4-chat.md](epics/E4-chat.md) and [epics/MULTI_CLASSROOM_PLAN.md](epics/MULTI_CLASSROOM_PLAN.md#6-finish-e4--classroom-chat-and-notifications)
- [x] E4-S1 Entity `ChatMessage` (M:1 sender & classroom, `client_message_id` dedup) and `ChatMessageRepository` (`V016__classroom_chat_and_private_notifications.sql`)
- [x] E4-S2 WebSocket/STOMP `/ws`, room topics `/topic/classrooms/{roomId}/chat`, `/presence`, `/notifications`, private `/user/queue/notifications`, JWT + membership auth in `StompAuthChannelInterceptor`, `ClassChatRoom` Mediator
- [x] E4-S3 `ClassroomChatController` REST (`/api/v1/classrooms/{roomId}/chat/messages`, `?afterId=`, `DELETE`, `/online`) + legacy `/api/v1/chat/**` compatibility
- [x] E4-S4 Observer: durable `ClassroomNotification` records written in business transactions + `AFTER_COMMIT` `WebSocketNotificationListener` / `NotificationChannel` toast fan-out & E13 private-thread filtering
- [x] E4-S5 Frontend room chat UI (`frontend/js/chat.js` + `frontend/js/app.js`) with live messages, presence, history, toast notifications, and `?afterId=` reconnect catch-up
- [x] E4-S6 Tests: 12 unit (`StompAuthChannelInterceptorTest`, `ClassChatRoomTest`, `WebSocketNotificationListenerTest`) + 2 integration (`ClassroomChatAndNotificationsIT`) — full suite 188/188 passed

### E5 — AI (RAG) Assistant · **Dev3** · `feature/E5-rag-assistant` · Status: **Done**

> **Full spec:** [epics/E5-rag-assistant.md](epics/E5-rag-assistant.md)
- [x] E5-S1 `LlmClient` interface, Gemini adapter, no-key fallback and fake for tests
- [x] E5-S2 On-demand keyword retrieval over notices, published assignments and routine
- [x] E5-S3 `RagFacade.ask(prompt)` and authenticated `POST /api/v1/assistant/ask` (answer + sources)
- [x] E5-S4 Rule-based intent parsing, persisted Command/State actions, confirm/cancel/undo/list endpoints, and role/creator checks
- [x] E5-S5 API-backed assistant UI with source links, clarification, before/after preview, Confirm/Cancel, and Undo
- [x] E5-S6 Parser, command undo, lifecycle, permission, and controller integration tests

### E6 — Docker, CI/CD & Render Deployment · **Dev1** · `feature/E6-docker-cicd` · Status: **Not done**

> **Full spec:** [epics/E6-docker-cicd.md](epics/E6-docker-cicd.md)
- [ ] E6-S1 Multi-stage `backend/Dockerfile` (Maven build → JRE runtime, non-root user)
- [ ] E6-S2 `docker-compose.yml` (app + postgres, healthcheck, volume) + `.env.example`; `docker compose up --build` works
- [ ] E6-S3 Extend CI: build, test, upload test report, build the Docker image
- [ ] E6-S4 Render: PostgreSQL + Web Service (backend) + Static Site (frontend); env vars set in the Render dashboard
- [ ] E6-S5 CD: on push to `main`, after tests pass, trigger the Render deploy hook (`RENDER_DEPLOY_HOOK_URL` secret)
- [ ] E6-S6 Verify the live URL and record it in the README

### E7 — Bonus: Monitoring & Second Deployment · **Dev3** · `feature/E7-observability` · Status: **In progress**

> **Full spec:** [epics/E7-observability.md](epics/E7-observability.md)
- [x] E7-S1 Spring Boot Actuator (`health`, `info`, `prometheus`, `metrics`), HTTP Basic on `/actuator/prometheus`, and `BusinessMetrics` counters across classroom & legacy services
- [x] E7-S2 Micrometer Prometheus registry + `monitoring/prometheus/prometheus.yml` + `prometheus` service in compose
- [x] E7-S3 Grafana service in compose + provisioned datasource (`uid: prometheus`) + 6-panel `classsync.json` dashboard
- [ ] E7-S4 Second deployment (Railway / Fly.io / Koyeb …) live URL wired and verified
- [x] E7-S5 Document monitoring and the second deployment in the README

### E8 — Documentation & Demo · **Dev2** · `feature/E8-docs` · Status: **In review**

> **Full spec:** [epics/E8-docs.md](epics/E8-docs.md)
- [x] E8-S1 README: description, features, tech stack, roles
- [x] E8-S2 Architecture diagram (Mermaid) + ER diagram (Mermaid)
- [x] E8-S3 API endpoint table (method, path, role, status codes)
- [x] E8-S4 Run instructions (local, Docker) + CI/CD explanation + live URL + repo link
- [x] E8-S5 Demo script for 15 minutes (who shows what) + seed demo data/users

---

### E9 — Classroom membership and onboarding · Status: **In progress**

- [x] Create rooms, request student admission, accept requests as the room CR, and appoint CRs.
- [x] Select an approved room and section; rotate student keys and issue expiring, revocable teacher invitations.
- [x] Scope new room notice publication, search and reads to approved members.
- [x] Restrict legacy coursework, attachments, routines and assistant routes to approved legacy-room members; keep those modules unavailable in new rooms.
- [x] Rehearse V009 on isolated PostgreSQL demo data; verify the two-room approval journey in Edge.
- [ ] Before production rollout, approve the actual legacy roster, back up production and rehearse against its restored copy.

Record implementation differences and acceptance evidence in the [multi-classroom plan](epics/MULTI_CLASSROOM_PLAN.md).

## 7. Suggested order

### E10 — Action history and undo/redo

- Persistent routine snapshots and operation grouping are implemented locally on the E9 baseline.
- CRs preview and reverse their own routine changes. Existing assistant routine commands participate when applied and recheck the slot before modifying it.
- Production rollout and the E11 multi-section copy workflow remain separate. See [E10 acceptance criteria](epics/MULTI_CLASSROOM_PLAN.md).

### E11 — Section routines and selective copy · **Dev2** · `feature/E11-section-routines` · Status: **Done**

- [x] Per-section `routine_slots` (`classroom_id`, `section_id`) and single-date `routine_exceptions` (`CANCELLED` / `RESCHEDULED` without mutating next week's recurring timetable).
- [x] Section selector, week selector, CR editing, same-section overlap check, cross-section teacher conflict flags, and section+week cache in `CachingRoutineServiceProxy`.
- [x] `Copy routine` (`WEEK` / `DAY` / `SLOTS`) with clash preview, explicit replacement confirmation, independent copied records, and atomic E10 undo/redo (`operationId`).
- [x] Tests: 6 unit (`SectionRoutineServiceTest`) + 6 integration (`ClassroomRoutineControllerIT`).

### E12 — Shared classroom feed, teacher workspace, tags, references & polls · **Dev2** · `feature/E12-classroom-feed` · Status: **In review**

- [x] Unified deduplicated classroom feed (`/feed`), personal `My teaching` workspace (`/teaching`), `ARCHIVED` assignment/form/notice/poll lifecycle, and classroom-scoped file upload/download/delete.
- [x] Multi-section (`All sections` or named subset) and `0..N` subject (`No subject` / `Subject 3200`) tags (`TagFormatter`) + typed cross-post references (`PostReferenceService`) hiding archived/inaccessible titles.
- [x] Strict teacher authorship lock (`ClassroomAuthorshipGuard`) preventing CR edits or other teachers inspecting submissions.
- [x] Classroom Polls (`/polls`) covering all 4 `ANONYMOUS`/`NAMED` × `AFTER_VOTE`/`AFTER_CLOSE` combinations (`PollVoterRecord` physically separate from nullable-voter `PollBallot`).
- [x] Tests: 7 unit (`TagFormatterTest` + `ClassroomPollServiceTest`) + 7 integration (`ClassroomFeedAndTeachingIT` + `ClassroomPollControllerIT`).

### E13 — Threaded public and private assignment discussions · **Dev2** · `feature/E13-threaded-discussions` · Status: **In review**

- [x] Extended `Comment` (`parent_comment_id`, `classroom_id`, `comment_recipients`), `CommentVisibility.PRIVATE`, `PrivateVisibility`, and verified SQL migration `V013__threaded_comment_recipients.sql` backfilling legacy `TEACHER_ONLY` recipients.
- [x] `ClassroomDiscussionService` & `ClassroomDiscussionController` (`/api/v1/classrooms/{roomId}/assignments/{id}/comments`, `/discussion/recipients`, `/comments/{id}`) with server-enforced narrowing (`public → private → narrower-private`; rejects `private → public` and added outsiders/teachers), membership revocation enforcement, and author-only cascade delete.
- [x] Filtered `visibleCommentCount`, `visibleReplyCount`, and `?q=` discussion search per viewer (zero teacher-ownership bypass; verified `DocumentCollector` never indexes comments), plus threaded discussion UI in `frontend/js/app.js` with live "Who can read this" preview and one-click "Private to assignment teacher".
- [x] Tests: 7 unit (`ClassroomDiscussionServiceTest`) + 5 integration (`ClassroomDiscussionControllerIT`).

### E14 — AI-assisted classroom changes · **Dev2** · `feature/E14-ai-classroom-changes` · Status: **In review**

- [x] Classroom-scoped Q&A (`DocumentCollector.collectForClassroom`) excluding comments and other teachers' drafts, plus `V014__classroom_assistant_and_notifications.sql` extending `assistant_actions` and adding `classroom_notifications`.
- [x] Teacher batch coursework updates (`ClassroomIntentParser` + `ClassroomAssistantService`) with ambiguity/date clarification, timezone-aware before/after previews, and strict `ClassroomAuthorshipGuard` enforcement via `ClassroomCourseworkService`.
- [x] CR routine cancel & reschedule (`SINGLE_OCCURRENCE` via `RoutineException` vs `RECURRING_TIMETABLE` via `SectionRoutineService` + E10 `RoutineHistory`) with 0/2+ match handling, overlap checks, and cross-section teacher conflict warnings.
- [x] Version-bound confirmation (`previewHash` + target version snapshots returning `409` with `/repreview`), idempotent confirm retries, undo/redo, durable deduplicated `ClassroomNotification` records, and workspace assistant + notifications UI in `frontend/js/app.js`.
- [x] Tests: 6 unit (`ClassroomIntentParserTest`) + 4 integration (`ClassroomAssistantControllerIT`).

### E15 — Google Drive per classroom · **Dev2** · `feature/E15-google-drive-storage` · Status: **In review**

- [x] Backend OAuth config + dummy `.env.example` vars (`GOOGLE_DRIVE_CLIENT_ID`, `GOOGLE_DRIVE_CLIENT_SECRET`, `GOOGLE_DRIVE_REDIRECT_URI`, `GOOGLE_DRIVE_SCOPE=https://www.googleapis.com/auth/drive.file`, `DRIVE_TOKEN_ENCRYPTION_KEY`) and `V015__google_drive_classroom_storage.sql`.
- [x] Per-classroom `ClassroomDriveConnection` (folder ID, CR owner, AES-256-GCM encrypted refresh token via `TokenEncryptor`, `DriveOAuthState`), `ClassroomDriveController`, and `ClassroomDriveService` supporting connect, folder create/select (future uploads only), reconnect, CR handover, and disconnect.
- [x] `GoogleDriveFileStorage` (`FileStorage`) + `GoogleDriveClient` / `HttpGoogleDriveClient` wired into `UploadFacade` with existing `UploadValidationChain`, `Idempotency-Key` deduplication, bounded transient retries, `REQUIRES_NEW` expired-auth persistence, cross-room download denial, Google-side sharing boundary notice, and assignment attachment detach/undo (`ClassroomCourseworkService` + `ClassroomAuthorshipGuard`).
- [x] **Settings → Storage → Google Drive** UI, file inventory, idempotent upload key, and detach/undo controls in `frontend/js/app.js` + `frontend/js/api.js`.
- [x] Tests: 4 unit (`TokenEncryptorTest`) + 3 integration (`ClassroomDriveStorageIT`).
1. **E0** (blocks everything) →
2. **E1** (security and core, which blocks every API epic) →
3. **E2, E3, E4** in parallel (E6-S1/S2 Docker can start in parallel) →
4. **E5, E6** →
5. **E7, E8** last (E8 is updated continuously).

## 8. Mandatory rules (every person and every AI assistant)
1. **No AI co-author.** Never add a `Co-Authored-By:` AI trailer or a "Generated with" line to any commit or PR.
2. **Never push to `main` directly.** Work goes into a feature branch, then a PR into `develop`. Releases go through a PR from `develop` into `main`.
3. **Keep this plan current.** When a story is done, tick it here, and update the epic status in [`agent.md`](agent.md) in the same PR.
4. No secrets in git. Use env vars and `.env` (git-ignored); `.env.example` is committed.
