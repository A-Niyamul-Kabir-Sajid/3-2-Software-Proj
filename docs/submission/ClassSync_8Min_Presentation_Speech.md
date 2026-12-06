# ClassSync — 8-Minute Presentation Script (20 Slides, 3 Developers)

**Course:** CSE 3220 — Software Engineering Laboratory (KUET)  
**Total Spoken Length:** 1145 words (~8 minutes at ~138 words/minute)  
**Google Slides Deck:** https://docs.google.com/presentation/d/14QCmGssPZ4hanrLWe4ye1kM_pKracucTE9_XZnPqsZo/edit
**GitHub Repository:** https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj  
**Render Deployed App (Swagger / Health):** https://classsync-api-86ns.onrender.com/swagger-ui.html (`https://classsync-api-86ns.onrender.com/api/v1/health`)

## Presenter Timing Breakdown

| Presenter | Slides | Time Window | Duration | Word Count | Focus |
|---|---|---|---|---|---|
| **Dev 1 — A. Niyamul Kabir Sajid** | Slides 1–7 | `0:00 – 2:45` | 2 min 45 sec | 434 words | Problem, architecture, DB, security, setup flow, Git/CI |
| **Dev 2 — Ahmed Kaif** | Slides 8–14 | `2:45 – 5:30` | 2 min 45 sec | 379 words | 6 design patterns (where/why/flow), features, API, testing |
| **Dev 3 — Md. Manjar Hossan** | Slides 15–20 | `5:30 – 8:00` | 2 min 30 sec | 332 words | STOMP chat, RAG AI, Google Drive, Render/Railway, summary |

---

### Slide 1: Title & Team Introduction  
**Speaker:** Dev 1 (Niyamul) · **Time:** `0:00–0:20` · **Length:** 57 words

> Good afternoon everyone. We are presenting ClassSync, our CSE 3220 Software Engineering Lab project built by A. Niyamul Kabir Sajid, Ahmed Kaif, and Md. Manjar Hossan. Rather than building an oversized feature demo, our focus was running a clean, production-style workflow from Spring Boot and PostgreSQL through Docker, protected Git branches, GitHub Actions CI, and Render deployment.

### Slide 2: Problem Statement & Role Mapping  
**Speaker:** Dev 1 (Niyamul) · **Time:** `0:20–0:45` · **Length:** 63 words

> In university classes, schedules, assignments, and notices usually scatter across chat threads, especially when a batch splits into Section A and Section B. ClassSync brings them into classroom-scoped workspaces. We adapted the rubric's Admin, Seller, and Buyer roles into Admin, Class Representative, Teacher, and Student—so CRs and teachers act as content producers while students consume coursework, vote in polls, and ask private questions.

### Slide 3: System Architecture  
**Speaker:** Dev 1 (Niyamul) · **Time:** `0:45–1:10` · **Length:** 66 words

> Here is the system architecture. The frontend is a static Progressive Web App served by Nginx that routes every API call through a single module, api.js, plus SockJS and STOMP for live chat. On the backend, Spring Boot 3.3.5 organizes 23 controllers and services into domain modules backed by PostgreSQL 16, local or Google Drive storage, and an optional Gemini LLM adapter with an offline fallback.

### Slide 4: Database Schema & Relationships  
**Speaker:** Dev 1 (Niyamul) · **Time:** `1:10–1:35` · **Length:** 58 words

> Instead of the minimum six tables, our schema spans 26 core JPA entities and 12 join tables—38 PostgreSQL tables in total—covering every required relationship type. Highlights include many-to-many section and subject tags, self-referencing threaded comments, SQL migrations V009 through V016, and physically separating poll voter records from anonymous ballots so one-vote rules never expose who picked which option.

### Slide 5: Security & RBAC  
**Speaker:** Dev 1 (Niyamul) · **Time:** `1:35–2:00` · **Length:** 61 words

> Security runs statelessly with jjwt and BCrypt. Self-registration only permits Student or CR accounts; only an Admin can promote users to Teacher or disable accounts via AdminUserController. Every endpoint uses Spring Security URL rules and @PreAuthorize, backed by ClassroomAuthorshipGuard so CRs cannot alter a teacher's assignments. Note that our logout blacklist stays in memory as an explicit single-instance trade-off on Render.

### Slide 6: Setup Flow & Docker Compose  
**Speaker:** Dev 1 (Niyamul) · **Time:** `2:00–2:25` · **Length:** 65 words

> Setting up locally takes one environment copy and one command. Developers copy dot-env-example to dot-env, configure database credentials and a 32-character JWT secret, and run docker compose up --build. Compose starts PostgreSQL 16 first, waits on its pg_isready healthcheck, launches the non-root Spring Boot container on port 8080, and serves the PWA via Nginx on port 3000. We also support a one-command H2 demo mode.

### Slide 7: Git Workflow & CI Handoff  
**Speaker:** Dev 1 (Niyamul) · **Time:** `2:25–2:45` · **Length:** 64 words

> Our Git history enforces strict protection: direct pushes to main are blocked, feature branches squash-merge into develop after CODEOWNERS approval, and releases merge into main via pull request. Every PR triggers GitHub Actions to run Maven verification on JDK 17 and build the backend Docker image across more than 25 merged PRs. Next, Ahmed Kaif will walk through our design patterns and core features.

### Slide 8: Six Design Patterns Overview  
**Speaker:** Dev 2 (Kaif) · **Time:** `2:45–3:05` · **Length:** 47 words

> Thank you, Niyamul. Instead of adding boilerplate wrappers everywhere, we applied six specific patterns—Singleton, Bridge, Factory, Proxy, Flyweight, and Adapter—strictly where they solve concrete runtime, caching, or third-party integration problems. Let us look at where each pattern lives, why it fits, and how data flows through it.

### Slide 9: Singleton and Factory Flow  
**Speaker:** Dev 2 (Kaif) · **Time:** `3:05–3:35` · **Length:** 58 words

> First, Singleton. Spring manages one instance of TokenBlacklistService and ClassChatRoom across the JVM. When AuthController logs a user out, it writes the token ID into that single map, and JwtAuthFilter rejects any reuse with 401. Second, Factory. PostFactory creates Notice, Assignment, or Form entities from a PostType enum, while StorageFactory abstracts local versus cloud FileStorage and UrlResolver pairs.

### Slide 10: Bridge and Proxy Flow  
**Speaker:** Dev 2 (Kaif) · **Time:** `3:35–4:05` · **Length:** 51 words

> Third, Bridge. AttachmentUploadHandler manages validation and PostgreSQL attachment rows, bridging across FileStorage to either LocalFileStorage or GoogleDriveFileStorage without duplicating upload logic. Fourth, Proxy. CachingRoutineServiceProxy sits marked @Primary over the database routine service; reads hit a ConcurrentHashMap keyed by room, section, and week, while any CR edit immediately invalidates that section cache.

### Slide 11: Flyweight and Adapter Flow  
**Speaker:** Dev 2 (Kaif) · **Time:** `4:05–4:35` · **Length:** 50 words

> Fifth, Flyweight. AssignmentStateFactory keeps just four static stateless objects—Draft, Published, Closed, and Archived—and receives the target Assignment at call time, avoiding per-entity rule allocation. Sixth, Adapter. GeminiLlmAdapter and HttpGoogleDriveClient translate external Google REST payloads into simple LlmClient and GoogleDriveClient methods, letting FallbackLlmClient run offline whenever no API key is set.

### Slide 12: Multi-Classroom Onboarding & Section Routines  
**Speaker:** Dev 2 (Kaif) · **Time:** `4:35–4:55` · **Length:** 54 words

> In the UI, CRs create classrooms, approve student join keys, and rotate 24-hour teacher invites, with atomic successor appointment if a sole CR leaves. Inside each room, section timetables handle KUET SEC-A and SEC-B schedules, detect cross-section teacher clashes, apply dated single-day exceptions, and support selective week or day copy with undo and redo.

### Slide 13: Shared Feed, Polls & Discussions  
**Speaker:** Dev 2 (Kaif) · **Time:** `4:55–5:12` · **Length:** 54 words

> The shared feed unifies notices, forms, assignments, and polls tagged by section and subject, while My Teaching isolates each teacher's coursework. On assignments, threaded discussions enforce visibility narrowing on the server: replies can move from public to private or narrow private recipients, never leak hidden counts, and never expose private threads to unaddressed teachers.

### Slide 14: REST API & Testing Handoff  
**Speaker:** Dev 2 (Kaif) · **Time:** `5:12–5:30` · **Length:** 65 words

> Our API spans 23 controllers documented interactively in Swagger UI, returning clean ApiError payloads on validation or access errors. Every module is backed by automated JUnit 5, Mockito, and MockMvc tests on an H2 test profile—totaling 115 unit tests and 81 integration tests across 53 classes, far above the 20 and 10 minimums. Now Md. Manjar Hossan will cover real-time chat, AI, Drive, and deployment.

### Slide 15: Real-Time STOMP Chat & Notifications  
**Speaker:** Dev 3 (Manjar) · **Time:** `5:30–5:55` · **Length:** 59 words

> Thank you, Kaif. For real-time communication, we built classroom-scoped STOMP WebSocket messaging at /ws. Our channel interceptor validates the JWT and approved room membership before allowing subscriptions, while ClassChatRoom coordinates online presence across multiple browser tabs. When coursework posts or private replies commit to PostgreSQL, an AFTER_COMMIT listener pushes live toast notifications—routing private discussion alerts exclusively to targeted recipients.

### Slide 16: Classroom-Scoped AI Assistant  
**Speaker:** Dev 3 (Manjar) · **Time:** `5:55–6:25` · **Length:** 62 words

> Next is the classroom-scoped AI assistant. DocumentCollector retrieves only that room's notices, published assignments, and routine slots—never indexing comments or private drafts—and formats grounded answers with source chips. Beyond Q&A, CRs and teachers can instruct routine reschedules or deadline updates. Every mutation builds a preview bound to a SHA-256 previewHash, so nothing changes until explicitly confirmed, and every confirmed action supports undo.

### Slide 17: Per-Classroom Google Drive Storage  
**Speaker:** Dev 3 (Manjar) · **Time:** `6:25–6:50` · **Length:** 59 words

> For file storage, each classroom can optionally connect a Google Drive folder using the narrow drive.file OAuth scope. Refresh tokens are encrypted with AES-256-GCM before entering PostgreSQL, upload retries are deduplicated by Idempotency-Key, and downloads still enforce active ClassSync membership. If Drive is disconnected or an owning CR leaves, files fall back cleanly to local storage without breaking uploads.

### Slide 18: Live Render Deployment  
**Speaker:** Dev 3 (Manjar) · **Time:** `6:50–7:15` · **Length:** 53 words

> Our Spring Boot backend and PostgreSQL database are live on Render at classsync-api-86ns.onrender.com. As shown in these live captures, the public health endpoint returns UP and Swagger UI serves the full OpenAPI specification over HTTPS. All database URLs, JWT secrets, and CORS origins are injected through Render environment variables with zero hardcoded credentials.

### Slide 19: Railway Guide & Honest Observability Status  
**Speaker:** Dev 3 (Manjar) · **Time:** `7:15–7:40` · **Length:** 52 words

> For bonus deliverables, we prepared a full secondary deployment path for Railway in docs/RAILWAY_DEPLOYMENT.md, including a custom frontend Dockerfile that injects API_ORIGIN into config.js at startup. Regarding Epic E7 monitoring—Actuator, Prometheus, and Grafana—we keep our status transparent: the epic specification is written, and enabling those containers in docker-compose.yml remains our next milestone.

### Slide 20: Outcomes & Closing  
**Speaker:** Dev 3 (Manjar) · **Time:** `7:40–8:00` · **Length:** 47 words

> To summarize, ClassSync delivers 23 controllers, 38 PostgreSQL tables, 196 automated unit and integration tests, six focused design patterns, containerized local setup, protected GitHub CI/CD, and a live Render deployment. Thank you for listening—the three of us are now ready for your questions and the live walkthrough.
