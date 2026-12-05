# ClassSync — 15-Minute Demo Script

## 1. Enabling Demo Seed Data

Start the backend with `DEMO_DATA=true` (`app.demo-data=true`) so [`DemoDataSeeder`](../backend/src/main/java/edu/kuet/classsync/common/config/DemoDataSeeder.java) idempotently seeds users, 3 subjects (`CSE 3220`, `CSE 3201`, `CSE 3207`), 6 routine slots (`SUNDAY`–`THURSDAY`), 3 notices, 3 assignments (2 `PUBLISHED` + 1 `DRAFT`), 1 student completion, 2 comments (`PUBLIC` + `TEACHER_ONLY`), and 1 form.

- **Local H2 (no PostgreSQL needed):**
  ```powershell
  cd backend
  mvn spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.arguments=--app.demo-data=true"
  ```
- **Local Docker Compose / PostgreSQL:** set `DEMO_DATA=true` in `.env` before `docker compose up --build` (or `$env:DEMO_DATA="true"` before `mvn spring-boot:run`).
- **Keep `DEMO_DATA=false` in normal production runs** once real data exists.

### Demo Accounts *(Demo Only)*

All seeded accounts share the demo password **`DemoPass123!`**:

| Role | Email | Display Name | Purpose in Demo |
|---|---|---|---|
| `ADMIN` | `admin@classsync.demo` | Demo Admin | Manage user roles & enable/disable accounts |
| `CR` | `cr@classsync.demo` | Rafsun Riasat | KUET CSE 3-2 routine (`SEC - A` & `SEC - B`), notices, forms, AI actions, CR leave handover |
| `TEACHER` | `teacher@classsync.demo` | Waliul Sir | AI & AI Lab (`CSE 3209`, `CSE 3210`) coursework, discussions, Drive attachments |
| `TEACHER` | `nabil.teacher@classsync.demo` | Nabil Faiyaz Sadi Sir | Software Engineering & PM (`CSE 3219`) coursework & private threads |
| `TEACHER` | `shawon.teacher@classsync.demo` | Md. Nazirul Hasan Shawon Sir | Software Engineering Lab (`CSE 3220`) coursework & discussions |
| `STUDENT` | `student1@classsync.demo` | Nadia Student | Approved in `SEC - A`, completed 1 assignment, posts private & public questions |
| `STUDENT` | `student2@classsync.demo` | Tariq Student | Pending join request in `KUET CSE 3-2` for CR approval demo |

---

## 2. 15-Minute Agenda

| Min | Presenter | Focus Area |
|---|---|---|
| **0–2** | **Dev1** | Problem overview, Architecture diagram, and ER diagram |
| **2–5** | **Dev1** | Security & Platform Core: register/login, `403` role enforcement, BCrypt hash in DB, branch protection, GitHub Actions CI run |
| **5–9** | **Dev2** | CR routine edit + undo, pinned notice, Teacher file upload + assignment publish, Student completion + `TEACHER_ONLY` comment visibility, Forms |
| **9–12** | **Dev3** | Live WebSocket chat in 2 browsers, real-time notification toast *(E4)*, AI RAG Assistant Q&A + Confirm/Undo routine change *(E5)* |
| **12–14** | **Dev1 / Dev3** | Docker Compose stack, Render live URL, Grafana dashboard & second deployment *(E6 / E7)* |
| **14–15** | **All** | Design-patterns summary, test counts (`mvn clean verify`), and Q&A |

---

## 3. Step-by-Step Walkthrough

### Min 0–2 · Dev1 — Architecture & ER Walkthrough
1. Open the GitHub README and walk through the **Architecture Diagram** (PWA static site → Spring Boot REST/STOMP API → PostgreSQL + Upload storage + Gemini LLM Adapter).
2. Show the **Entity-Relationship Diagram** (`users`, `roles`, `user_roles`, `subjects`, `teacher_subjects`, `routine_slots`, `notices`, `attachments`, `assignments`, `submissions`, `comments`, `forms`, `form_responses`, `assistant_actions`, `chat_messages`).

### Min 2–5 · Dev1 — Security, CI & Git Workflow
1. Register a fresh student in the UI (or Swagger `/swagger-ui.html`) and log in as `student2@classsync.demo`.
2. Demonstrate RBAC: attempt a CR/Teacher endpoint (`POST /api/v1/subjects` or `POST /api/v1/assignments`) as `STUDENT` and highlight the structured `403 Forbidden` `ApiError` JSON.
3. Briefly inspect the `users` table (or log output) to show BCrypt-hashed passwords and explain stateless JWT + logout blacklist.
4. Show GitHub **Branch Protection** rules on `main`/`develop` and a green **GitHub Actions CI** run.

### Min 5–9 · Dev2 — CR, Teacher & Student Academic Workflow
1. **CR (`cr@classsync.demo`):**
   - Open **Routine**, edit a slot room/time (demonstrating conflict/overlap protection if needed), then click **Undo** (`POST /api/v1/routine/undo` via Memento) to restore the previous schedule.
   - Open **Notices** and post a new pinned notice; show search & pagination.
2. **Teacher (`teacher@classsync.demo`):**
   - Open **Assignments**, attach a PDF/image (Chain of Responsibility + Template Method + Abstract Factory `/api/v1/files`), and **Publish** the seeded `DRAFT` assignment (`Subnetting & CIDR Practice Worksheet`).
   - Open `CSE 3220 Architecture & API Review` and show that `teacher` can view `student1`'s `TEACHER_ONLY` private question.
3. **Student (`student2@classsync.demo`):**
   - Filter assignments by subject (`CSE 3201`, `CSE 3220`) and sort order (`due`, `newest`, `subject`).
   - Point out `student1`'s `TEACHER_ONLY` comment is **hidden** from `student2`, while the `PUBLIC` comment is visible.
   - Click **Mark complete** on a pending assignment and verify it moves to the **Completed** tab (`POST /api/v1/assignments/{id}/complete`), plus open **Forms** and click **Mark submitted**.

### Min 9–12 · Dev3 — Live Chat & AI (RAG) Assistant
1. Open 2 browser windows logged in as `cr@classsync.demo` and `student2@classsync.demo`.
2. Send live messages in **Chat** over `/ws` STOMP (`ChatRoom` Mediator) and trigger a notice/assignment event toast *(once E4 merges)*.
3. Open **AI Assistant**, ask `"When is CT-2?"`, and point out source citations referencing the seeded notice.
4. Logged in as `cr@classsync.demo`, send an action prompt (e.g., update a routine room/slot), review the before/after preview card, click **Confirm**, verify the routine updated, and demonstrate **Undo**.

### Min 12–14 · Dev1 & Dev3 — Deployment & Monitoring
1. Show the live **Render** frontend + backend `/api/v1/health` (`UP`).
2. Show `docker compose up --build` locally (or running services), **Prometheus** scraping `/actuator/prometheus`, **Grafana** dashboard panels, and the second deployment URL *(once E6/E7 complete)*.

### Min 14–15 · All — Design Patterns & Testing Wrap-up
1. Summarize the implemented GoF/enterprise patterns (Builder, Strategy, Proxy, Composite, Memento, Factory Method, State, Chain of Responsibility, Template Method, Abstract Factory, Facade, Adapter, Command, Mediator/Observer).
2. Share the total automated test count (`mvn clean verify`: **73 unit + 44 integration = 117 tests**) and open for examiner Q&A.

---

## 4. Pre-Demo Checklist & Backup Plan
- Verify live Render backend `/api/v1/health` is awake 10 minutes before presenting (free-tier spin-up takes ~30–50 seconds).
- Keep a local backup stack ready via Docker Compose (`DEMO_DATA=true docker compose up --build`) or quick H2 (`mvn spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.arguments=--app.demo-data=true"`) + `npx serve -l 3000 frontend` in case conference Wi-Fi drops.
