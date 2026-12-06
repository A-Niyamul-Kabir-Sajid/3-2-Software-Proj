# ClassSync — Complete Terminal Run & Operations Guide

Complete, copy-pasteable commands to clone, configure, migrate, test, verify, and run the entire **ClassSync** stack (Backend API + Database + PWA Frontend) purely from the terminal. Both **Windows PowerShell** and **Linux/macOS (`bash`/`zsh`)** commands are included wherever shell syntax differs.

---

## Table of Contents
1. [Check Prerequisites](#1-check-prerequisites)
2. [Clone & Sync the Repository](#2-clone--sync-the-repository)
3. [Option A — Quick Demo Mode (H2 In-Memory DB, No Docker or PostgreSQL Needed)](#3-option-a--quick-demo-mode-h2-in-memory-db-no-docker-or-postgresql-needed)
4. [Option B — Full Production-Like Stack via Docker Compose (PostgreSQL 16 + API + Nginx)](#4-option-b--full-stack-via-docker-compose-postgresql-16--api--nginx)
5. [Option C — Manual Local Run Against PostgreSQL 16 (No Docker)](#5-option-c--manual-local-run-against-postgresql-16-no-docker)
6. [Run Versioned PostgreSQL Migrations (`V009`–`V016`)](#6-run-versioned-postgresql-migrations-v009v016)
7. [Run All Automated Tests & Frontend Syntax Checks](#7-run-all-automated-tests--frontend-syntax-checks)
8. [Terminal API Smoke Tests (`curl` / PowerShell)](#8-terminal-api-smoke-tests-curl--powershell)
9. [Git & Pull Request Workflow Commands](#9-git--pull-request-workflow-commands)
10. [Troubleshooting Terminal Commands](#10-troubleshooting-terminal-commands)

---

## 1. Check Prerequisites

Verify installed tools before starting:

```powershell
git --version
java -version          # Required: JDK 17+
mvn -version           # Required for manual backend build/run: Maven 3.9+
node -v                # Optional (for npx serve / JS syntax checks)
python --version       # Optional (alternative static server for frontend)
docker --version       # Required only for Option B (Docker Compose)
docker compose version
psql --version         # Required only for Option C & SQL migrations
```

**Local service URLs once running:**
- **Frontend PWA:** `http://localhost:3000`
- **Backend REST API:** `http://localhost:8080/api/v1`
- **Backend Health Check:** `http://localhost:8080/api/v1/health`
- **Swagger UI (OpenAPI):** `http://localhost:8080/swagger-ui.html`
- **WebSocket Endpoint:** `ws://localhost:8080/ws`

---

## 2. Clone & Sync the Repository

```powershell
git clone https://github.com/A-Niyamul-Kabir-Sajid/3-2-Software-Proj.git
cd 3-2-Software-Proj
git switch develop
git pull origin develop
```

*(If you are already inside the repo root `3-2-Software-Proj`, just run `git fetch origin` and `git pull` on your active branch.)*

---

## 3. Option A — Quick Demo Mode (H2 In-Memory DB, No Docker or PostgreSQL Needed)

This is the fastest way to launch and preview the full app locally. It uses the `test` Spring profile (in-memory H2 in PostgreSQL compatibility mode) and enables `DemoDataSeeder` (`--app.demo-data=true`).

### Terminal 1 — Start the Spring Boot Backend (`:8080`)

**Windows PowerShell:**
```powershell
cd backend
mvn spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.arguments=--app.demo-data=true"
```
*(In PowerShell, quotes around `"-D..."` prevent PowerShell from splitting property names at dots.)*

**Linux / macOS (`bash` / `zsh`):**
```bash
cd backend
mvn spring-boot:test-run -Dspring-boot.run.profiles=test -Dspring-boot.run.arguments="--app.demo-data=true"
```

Wait until you see `Started ClassSyncApplication` and `Demo data check complete`.

### Terminal 2 — Serve the Static PWA Frontend (`:3000`)

Open a second terminal at the repo root (`3-2-Software-Proj`) and run **either** Node.js or Python:

```powershell
# Using Node.js (matches project CORS default http://localhost:3000)
npx serve -l 3000 frontend
```
*Or using Python:*
```powershell
python -m http.server 3000 --directory frontend
```

Then open **`http://localhost:3000`** in your browser.

### Seeded Demo Accounts *(Demo Mode Only — Password: `DemoPass123!`)*

| Role | Email | Password | Display Name |
|---|---|---|---|
| `ADMIN` | `admin@classsync.demo` | `DemoPass123!` | Demo Admin |
| `CR` | `cr@classsync.demo` | `DemoPass123!` | Rafsun Riasat (`KUET CSE 3-2`) |
| `TEACHER` | `teacher@classsync.demo` | `DemoPass123!` | Waliul Sir |
| `TEACHER` | `nabil.teacher@classsync.demo` | `DemoPass123!` | Nabil Faiyaz Sadi Sir |
| `TEACHER` | `shawon.teacher@classsync.demo` | `DemoPass123!` | Md. Nazirul Hasan Shawon Sir |
| `STUDENT` | `student1@classsync.demo` | `DemoPass123!` | Nadia Student |
| `STUDENT` | `student2@classsync.demo` | `DemoPass123!` | Tariq Student |

> **Warning:** Keep `DEMO_DATA=false` (never pass `--app.demo-data=true`) in production once real users/data exist.

---

## 4. Option B — Full Stack via Docker Compose (PostgreSQL 16 + API + Nginx)

`docker-compose.yml` builds the backend multi-stage container (`backend/Dockerfile`) and launches `db` (`postgres:16-alpine`), `app` (`classsync` Spring Boot API on `:8080`), and `frontend` (`nginx:1.27-alpine` on `:3000`).

### Step 1 — Create `.env` from `.env.example`

**Windows PowerShell:**
```powershell
Copy-Item .env.example .env
notepad .env
```

**Linux / macOS:**
```bash
cp .env.example .env
nano .env
```

Set at least these real local values inside `.env` (never commit `.env` to Git):
```env
SPRING_PROFILES_ACTIVE=prod
DB_NAME=classsync
DB_URL=jdbc:postgresql://db:5432/classsync
DB_USERNAME=classsync
DB_PASSWORD=my-strong-local-db-pass

JWT_SECRET=replace-with-at-least-32-characters-random-secret-key
JWT_EXPIRATION_MINUTES=120
ADMIN_EMAIL=admin@classsync.local
ADMIN_PASSWORD=AdminPass123!
CORS_ALLOWED_ORIGIN=http://localhost:3000

# Optional: set DEMO_DATA=true on first boot if you want seeded sample data
DEMO_DATA=false

# Optional: Gemini API key (leave blank for deterministic offline fallback)
LLM_API_KEY=
LLM_MODEL=gemini-flash-latest
LLM_BASE_URL=https://generativelanguage.googleapis.com
```

### Step 2 — Build & Start All Containers

```powershell
# Foreground (shows live Spring Boot, PostgreSQL & Nginx logs)
docker compose up --build

# Or detached in background
docker compose up --build -d
```

### Step 3 — Inspect Logs, Status & Stop Containers

```powershell
# Check all container states (db should show healthy, app & frontend Up)
docker compose ps

# Follow live backend API logs
docker compose logs -f app

# Stop containers (preserves pgdata and uploads volumes)
docker compose down

# Stop and WIPE all database & upload volumes (clean slate reset)
docker compose down -v
```

### Step 4 — Build Backend Docker Image Alone *(Optional CI Check)*

```powershell
docker build -t classsync-api ./backend
```

---

## 5. Option C — Manual Local Run Against PostgreSQL 16 (No Docker)

### Step 1 — Create PostgreSQL Database & User

Run via `psql` (replace password with your choice):

```powershell
psql -U postgres -c "CREATE USER classsync WITH PASSWORD 'change-me';"
psql -U postgres -c "CREATE DATABASE classsync OWNER classsync;"
```

### Step 2 — Export Environment Variables & Start Backend (`:8080`)

Notice `DB_URL` uses `localhost` (not `db`) when running outside Docker, and the default profile is `dev`.

**Windows PowerShell:**
```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/classsync"
$env:DB_USERNAME = "classsync"
$env:DB_PASSWORD = "change-me"
$env:JWT_SECRET = "replace-with-at-least-32-characters-random-secret-key"
$env:ADMIN_EMAIL = "admin@classsync.local"
$env:ADMIN_PASSWORD = "AdminPass123!"
$env:CORS_ALLOWED_ORIGIN = "http://localhost:3000"
# Optional: $env:DEMO_DATA = "true"
# Optional: $env:LLM_API_KEY = "your-gemini-api-key"

cd backend
mvn spring-boot:run
```

**Linux / macOS (`bash` / `zsh`):**
```bash
export DB_URL="jdbc:postgresql://localhost:5432/classsync"
export DB_USERNAME="classsync"
export DB_PASSWORD="change-me"
export JWT_SECRET="replace-with-at-least-32-characters-random-secret-key"
export ADMIN_EMAIL="admin@classsync.local"
export ADMIN_PASSWORD="AdminPass123!"
export CORS_ALLOWED_ORIGIN="http://localhost:3000"
# Optional: export DEMO_DATA="true"
# Optional: export LLM_API_KEY="your-gemini-api-key"

cd backend
mvn spring-boot:run
```

### Alternative — Package & Run the Executable JAR Directly

```powershell
cd backend
mvn -B clean package -DskipTests
java -jar target/classsync-0.1.0.jar
```

### Step 3 — Serve the Frontend (`:3000`) in Terminal 2

```powershell
npx serve -l 3000 frontend
# Or: python -m http.server 3000 --directory frontend
```

---

## 6. Run Versioned PostgreSQL Migrations (`V009`–`V016`)

Hibernate (`spring.jpa.hibernate.ddl-auto=update`) creates/updates tables automatically in `dev`/`prod`, while **`backend/migrations/`** holds explicit production data/constraint backfill scripts. Always take a backup before running migrations against real data:

```powershell
# 1. Take a PostgreSQL backup first
pg_dump -h localhost -U classsync -d classsync -Fc -f classsync_backup.dump
```

### Run `V009__legacy_classroom.sql` (Requires Roster Table & `creator_email` Variable)

Start `psql` against `classsync` and supply the approved roster in one session:

```sql
CREATE TEMP TABLE e9_roster (email text PRIMARY KEY, role text NOT NULL);
INSERT INTO e9_roster (email, role) VALUES
  ('cr@classsync.demo', 'CR'),
  ('teacher@classsync.demo', 'TEACHER'),
  ('student1@classsync.demo', 'STUDENT');
\set creator_email 'cr@classsync.demo'
\i backend/migrations/V009__legacy_classroom.sql
```

### Run Subsequent Classroom Migrations (`V013`–`V016`)

```powershell
psql -h localhost -U classsync -d classsync -f backend/migrations/V013__threaded_comment_recipients.sql
psql -h localhost -U classsync -d classsync -f backend/migrations/V014__classroom_assistant_and_notifications.sql
psql -h localhost -U classsync -d classsync -f backend/migrations/V015__google_drive_classroom_storage.sql
psql -h localhost -U classsync -d classsync -f backend/migrations/V016__classroom_chat_and_private_notifications.sql
```

*(If running against the Docker Compose `db` container instead of local `psql`, pipe via `Get-Content <file> | docker compose exec -T db psql -U classsync -d classsync` in PowerShell or `docker compose exec -T db psql -U classsync -d classsync < <file>` in bash.)*

---

## 7. Run All Automated Tests & Frontend Syntax Checks

Backend tests use H2 in-memory (`test` profile) and require **no** running PostgreSQL server or internet access (once dependencies are cached).

```powershell
# Run full unit + integration test suite + package verification (recommended)
cd backend
mvn -B clean verify

# Fast offline run (uses local ~/.m2 cache)
mvn -B -o clean verify

# Run a single test class
mvn -B test -Dtest=ClassroomDiscussionControllerIT
```

Check JavaScript syntax across all frontend modules (from repo root):

```powershell
node --check frontend/js/config.js
node --check frontend/js/api.js
node --check frontend/js/data.js
node --check frontend/js/chat.js
node --check frontend/js/app.js
```

---

## 8. Terminal API Smoke Tests (`curl` / PowerShell)

Once the backend is running on `:8080` (with demo data or registered users), verify end-to-end API behavior directly from the terminal.

### Windows PowerShell (`Invoke-RestMethod`)

```powershell
# 1. Health check (public)
Invoke-RestMethod http://localhost:8080/api/v1/health

# 2. Log in as demo CR and store JWT
$login = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/auth/login `
  -ContentType "application/json" `
  -Body '{"email":"cr@classsync.demo","password":"DemoPass123!"}'
$headers = @{ Authorization = "Bearer $($login.token)" }

# 3. Verify authenticated identity
Invoke-RestMethod http://localhost:8080/api/v1/auth/me -Headers $headers

# 4. List joined classrooms
$rooms = Invoke-RestMethod http://localhost:8080/api/v1/classrooms -Headers $headers
$roomId = $rooms[0].id

# 5. Fetch shared classroom feed
Invoke-RestMethod "http://localhost:8080/api/v1/classrooms/$roomId/feed" -Headers $headers

# 6. Ask classroom AI assistant
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/classrooms/$roomId/assistant/ask" `
  -Headers $headers -ContentType "application/json" `
  -Body '{"prompt":"When is CT-2?"}'
```

### Linux / macOS (`curl`)

```bash
# 1. Health check (public)
curl -s http://localhost:8080/api/v1/health

# 2. Log in and store JWT (requires jq or extract manually)
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"cr@classsync.demo","password":"DemoPass123!"}' | node -e "const d=JSON.parse(require('fs').readFileSync(0,'utf8'));console.log(d.token)")

# 3. Verify identity
curl -s http://localhost:8080/api/v1/auth/me -H "Authorization: Bearer $TOKEN"

# 4. List classrooms
curl -s http://localhost:8080/api/v1/classrooms -H "Authorization: Bearer $TOKEN"
```

---

## 9. Git & Pull Request Workflow Commands

`main` and `develop` are protected on GitHub — always commit on a `feature/*` or `docs/*` branch and push for PR review:

```powershell
# 1. Start new branch from updated origin/develop
git fetch --all --prune
git switch -c feature/E13-my-task origin/develop

# 2. Check changes, stage, commit cleanly (Conventional Commits, no Co-Authored-By trailers)
git status -s
git add -A
git commit -m "feat(scope): short summary of change"

# 3. Push branch and open PR -> develop on GitHub
git push -u origin feature/E13-my-task

# 4. If another PR was squash-merged into develop before yours:
git fetch --all --prune
git rebase --onto origin/develop <old-base-commit-sha>
git push --force-with-lease
```

---

## 10. Troubleshooting Terminal Commands

### Port `8080` or `3000` Already in Use

**Windows PowerShell:**
```powershell
# Find process holding port 8080 or 3000
Get-NetTCPConnection -LocalPort 8080,3000 -State Listen | Select-Object LocalPort, OwningProcess

# Stop a conflicting PID (replace <PID>)
Stop-Process -Id <PID> -Force
```

**Linux / macOS:**
```bash
lsof -i :8080 -i :3000
kill -9 <PID>
```

### Other Common Fixes
- **Docker `password authentication failed` or stale admin user:** Old `pgdata` volume retains the previous `.env` password:
  ```powershell
  docker compose down -v
  docker compose up --build
  ```
- **Missing JWT secret error on `mvn spring-boot:run`:** Verify `$env:JWT_SECRET` (or `.env`) is at least 32 characters long, or use Option A (`-Dspring-boot.run.profiles=test`) for quick local testing.
- **Browser CORS error when opening UI:** Verify `CORS_ALLOWED_ORIGIN` matches the exact frontend origin (`http://localhost:3000`, no trailing slash).
- **Windows transient compile error during `mvn clean verify`:** Re-run `cd backend; mvn -B clean verify` once.
