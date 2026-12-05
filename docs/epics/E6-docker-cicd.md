# E6 — Docker, CI/CD & Render Deployment

| Field | Value |
|---|---|
| Status | **In progress** (S1, S2 committed; S2 local test pending) |
| Owner | Dev1 |
| Reviewer | Dev2 |
| Branch | `feature/E6-docker-cicd` |
| Depends on | E1 (env-var config, PostgreSQL profile). S1–S3 can start right after E1 |
| Blocks | E7 (compose services), final release |
| Rubric targets | Dockerization (10), GitHub Actions + auto-deploy (10), Deployment (5); avoids the automatic fails "No Dockerization" and "App not deployed" |

## Goal
`docker compose up --build` runs the whole stack locally with no hardcoded credentials. GitHub Actions builds and tests every PR, and every push to `main` deploys automatically to Render. The app is publicly reachable.

## Progress
| Story | State | Commit |
|---|---|---|
| S1 Backend Dockerfile | Done | `66ad617` |
| S2 docker-compose + root `.env.example` | Committed, local test pending | `cabc46f` |
| S3 CI: docker-build + test report | To do | |
| S4 Render setup | To do (manual) | |
| S5 CD deploy job | To do | |
| S6 Verify + document | To do | |

## Environment variables (single source: root `.env`)
There is **one** env file: `.env` at the repo root, next to `docker-compose.yml`. It is git-ignored. `.env.example` (committed) lists every variable with dummy values.

| Variable | Required | Notes |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | yes | `prod` in Docker/Render, `dev` for local `mvn spring-boot:run` |
| `DB_NAME` | compose only | Used by the `db` service |
| `DB_URL` | yes | Compose: `jdbc:postgresql://db:5432/classsync`. Local IDE: use `localhost` instead of `db` |
| `DB_USERNAME`, `DB_PASSWORD` | yes | |
| `JWT_SECRET` | yes | At least 32 characters |
| `JWT_EXPIRATION_MINUTES` | no | Default 120 |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | yes | Admin is created on first start |
| `CORS_ALLOWED_ORIGIN` | yes | Comma-separated. Local: `http://localhost:3000`. Render: the static site URL |
| `LLM_API_KEY` | no | Gemini key. Blank means fallback (no-AI) mode. **Never commit it** |
| `LLM_MODEL` | no | `gemini-flash-latest` |
| `LLM_BASE_URL` | no | `https://generativelanguage.googleapis.com` (the code adds `/v1beta/models/{model}:generateContent`) |

> Note: the code reads `LLM_*`, not `GEMINI_*`. Older docs that say `GEMINI_API_KEY` are out of date.

---

## Stories

### E6-S1 Backend Dockerfile (multi-stage) — Done
Files: `backend/Dockerfile`, `backend/.dockerignore` (`target/`, `.idea/`, `*.iml`, `.env`, `uploads/`).

```dockerfile
# ---- build stage ----
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---- runtime stage ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app && mkdir -p /app/uploads && chown -R app:app /app
COPY --from=build /app/target/*.jar app.jar
USER app
ENV SPRING_PROFILES_ACTIVE=prod JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --retries=5 CMD wget -qO- http://localhost:8080/api/v1/health || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar app.jar"]
```
- Tests are skipped inside the image because CI runs them. Mention this in the README (E8-S4).

**Check it yourself:**
```powershell
docker build -t classsync-api ./backend
```
It must finish without errors.

---

### E6-S2 docker-compose — Committed, test pending
`docker-compose.yml` (repo root, already committed):
```yaml
services:
  db:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: ${DB_NAME}
      POSTGRES_USER: ${DB_USERNAME}
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${DB_USERNAME} -d ${DB_NAME}"]
      interval: 5s
      retries: 10

  app:
    build: ./backend
    env_file: .env          # passes every variable, including LLM_*
    depends_on:
      db:
        condition: service_healthy
    ports:
      - "8080:8080"
    volumes:
      - uploads:/app/uploads

  frontend:
    image: nginx:1.27-alpine
    volumes:
      - ./frontend:/usr/share/nginx/html:ro
    ports:
      - "3000:80"

volumes:
  pgdata:
  uploads:
```
`frontend/js/config.js` already uses `http://localhost:8080/api/v1` on localhost.

**Test steps (do this before ticking S2):**
1. Make sure nothing else uses port 8080 (stop the backend in your IDE). Check with:
   ```powershell
   Get-NetTCPConnection -LocalPort 8080 -State Listen
   ```
   No output means the port is free.
2. Start clean:
   ```powershell
   docker compose down
   docker compose up --build
   ```
3. Wait for the log line `Started ClassSyncApplication`.
4. Open http://localhost:8080/api/v1/health → `{"status":"UP"}`.
5. Open http://localhost:3000 → log in with `ADMIN_EMAIL` / `ADMIN_PASSWORD` from `.env`.
6. `docker compose ps` → all three services `Up` (db `healthy`).

**Troubleshooting:**
| Symptom | Fix |
|---|---|
| `app` stays `Created` | Port 8080 busy. Stop the other process |
| `app` exits, log says `password authentication failed` | The `pgdata` volume was created with an old password. Run `docker compose down -v` (deletes DB data) and start again |
| Login 401 | Wrong admin password, or the admin was created earlier with a different one. `docker compose down -v` resets it |
| Browser CORS error | `CORS_ALLOWED_ORIGIN` must be exactly `http://localhost:3000` |

**Acceptance:** on a clean machine, `cp .env.example .env` then `docker compose up --build` gives an API on :8080 and the UI on :3000, and login works.

---

### E6-S3 CI pipeline (extend `.github/workflows/ci.yml`)
Rules: keep the job name `build-and-test` (branch protection uses it). Add a test report and a `docker-build` job.

**Step 1.** Change the `permissions` block at the top (the test reporter needs to write a check run):
```yaml
permissions:
  contents: read
  checks: write
```

**Step 2.** At the end of the `build-and-test` job's `steps`, after "Upload test reports", add:
```yaml
      - name: Publish test report
        if: always()
        uses: dorny/test-reporter@v1
        with:
          name: JUnit test results
          path: backend/target/surefire-reports/*.xml,backend/target/failsafe-reports/*.xml
          reporter: java-junit
          fail-on-empty: false
```
> `path` is relative to the repo root (the `working-directory: backend` default applies only to `run:` steps).

**Step 3.** Add a new job under `jobs:` (same indentation as `build-and-test:`):
```yaml
  docker-build:
    name: docker-build
    needs: build-and-test
    runs-on: ubuntu-latest
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Build backend image
        run: docker build -t classsync-api:ci ./backend
```

**Step 4.** Commit and push, then open a PR into `develop` (CI runs on PRs only):
```powershell
git add .github/workflows/ci.yml
git commit -m "ci(E6-S3): add docker-build job and JUnit test report"
git push -u origin feature/E6-docker-cicd
```

**Check:** on the PR's Checks tab you see `build-and-test` ✅, `docker-build` ✅ and a "JUnit test results" check showing the test count (about 115).

Optional: GitHub → Settings → Branches → rule for `develop`/`main` → add `docker-build` as a required check.

Optional extra: a `postgres:16` service and running ITs with `SPRING_PROFILES_ACTIVE=test-pg`. Not required.

---

### E6-S4 Render setup (manual, in the Render dashboard)
Sign in at https://dashboard.render.com with GitHub and give Render access to the repo.

**Step 1: PostgreSQL**
1. New → **PostgreSQL**.
2. Name `classsync-db`, Database `classsync`, User `classsync`, Region: Singapore (closest), Plan **Free**.
3. Create. On its page, open **Connections** and note: *Hostname* (internal, like `dpg-xxxx-a`), *Port* `5432`, *Database*, *Username*, *Password*.
4. Build the JDBC URL yourself (Render shows `postgresql://...`, Spring needs `jdbc:postgresql://`):
   ```
   jdbc:postgresql://<internal-hostname>:5432/classsync
   ```
> The free database expires after a limited time (check the dashboard). Recreate it before the demo if needed.

**Step 2: Backend Web Service**
1. New → **Web Service** → pick the repo.
2. Settings:
   | Field | Value |
   |---|---|
   | Name | `classsync-api` (gives `https://classsync-api.onrender.com`, which `config.js` already uses. If the name is taken, update `config.js`) |
   | Region | Same as the database |
   | Branch | `main` |
   | Root Directory | `backend` |
   | Runtime / Language | **Docker** |
   | Dockerfile Path | `./Dockerfile` |
   | Plan | Free |
3. **Environment** → add:
   | Key | Value |
   |---|---|
   | `SPRING_PROFILES_ACTIVE` | `prod` |
   | `DB_URL` | `jdbc:postgresql://<internal-hostname>:5432/classsync` |
   | `DB_USERNAME` | from Step 1 |
   | `DB_PASSWORD` | from Step 1 |
   | `JWT_SECRET` | click **Generate** (or a random 32+ char string) |
   | `ADMIN_EMAIL` | your admin email |
   | `ADMIN_PASSWORD` | a strong password (not the example one) |
   | `CORS_ALLOWED_ORIGIN` | `https://classsync-frontend.onrender.com` (the static site URL from Step 3) |
   | `LLM_API_KEY` | your Gemini key (optional) |
   | `LLM_MODEL` | `gemini-flash-latest` |
   | `LLM_BASE_URL` | `https://generativelanguage.googleapis.com` |
   Do **not** set `PORT`. Render sets it and `server.port=${PORT:8080}` reads it.
4. **Advanced** → Health Check Path `/api/v1/health`. **Auto-Deploy: No** (GitHub Actions deploys after tests pass).
5. Create. The first deploy takes several minutes. When done, open `https://classsync-api.onrender.com/api/v1/health` → `{"status":"UP"}`.
> Free services sleep after ~15 minutes idle. The first request after that takes up to a minute. Open the URL before the demo.

**Step 3: Frontend Static Site**
1. New → **Static Site** → same repo.
2. Name `classsync-frontend`, Branch `main`, Root Directory: empty, Build Command: empty, Publish Directory `frontend`.
3. Settings → **Auto-Deploy: No**.
4. Create. Open `https://classsync-frontend.onrender.com`.
5. If the real backend URL differs from `https://classsync-api.onrender.com`, edit `frontend/js/config.js` and commit.
6. If the URL differs from `classsync-frontend`, update `CORS_ALLOWED_ORIGIN` on the backend.

**Step 4: Deploy hooks → GitHub secrets**
1. Backend service → Settings → **Deploy Hook** → copy the URL.
2. GitHub repo → Settings → Secrets and variables → Actions → **New repository secret**:
   - `RENDER_DEPLOY_HOOK_URL` = backend hook
   - `RENDER_FRONTEND_DEPLOY_HOOK_URL` = static site hook (same place on the static site)
   - Optional variable (Variables tab, not secret): `BACKEND_URL` = `https://classsync-api.onrender.com`
> Treat hook URLs like passwords. Anyone with them can trigger deploys.

**Step 5: `render.yaml` (documentation / infrastructure-as-code)**
Create `render.yaml` at the repo root. Secrets use `sync: false` (you type them in the dashboard; nothing secret is committed):
```yaml
databases:
  - name: classsync-db
    plan: free
    databaseName: classsync
    user: classsync

services:
  - type: web
    name: classsync-api
    runtime: docker
    plan: free
    branch: main
    dockerContext: ./backend
    dockerfilePath: ./backend/Dockerfile
    healthCheckPath: /api/v1/health
    autoDeploy: false
    envVars:
      - key: SPRING_PROFILES_ACTIVE
        value: prod
      - key: DB_URL
        sync: false            # jdbc:postgresql://<internal-host>:5432/classsync
      - key: DB_USERNAME
        fromDatabase:
          name: classsync-db
          property: user
      - key: DB_PASSWORD
        fromDatabase:
          name: classsync-db
          property: password
      - key: JWT_SECRET
        generateValue: true
      - key: ADMIN_EMAIL
        sync: false
      - key: ADMIN_PASSWORD
        sync: false
      - key: CORS_ALLOWED_ORIGIN
        value: https://classsync-frontend.onrender.com
      - key: LLM_API_KEY
        sync: false
      - key: LLM_MODEL
        value: gemini-flash-latest
      - key: LLM_BASE_URL
        value: https://generativelanguage.googleapis.com

  - type: web
    name: classsync-frontend
    runtime: static
    branch: main
    staticPublishPath: ./frontend
    autoDeploy: false
```
Commit: `git commit -m "chore(E6-S4): add render.yaml blueprint"`.

---

### E6-S5 CD job
Add to `ci.yml` under `jobs:` (after `docker-build`):
```yaml
  deploy:
    name: deploy
    needs: [build-and-test, docker-build]
    if: github.event_name == 'push' && github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    environment: production
    steps:
      - name: Trigger Render backend deploy
        run: curl -fsS -X POST "${{ secrets.RENDER_DEPLOY_HOOK_URL }}"

      - name: Trigger Render frontend deploy
        run: curl -fsS -X POST "${{ secrets.RENDER_FRONTEND_DEPLOY_HOOK_URL }}"

      - name: Wait for backend health
        run: |
          sleep 60
          for i in $(seq 1 30); do
            if curl -fsS https://classsync-api.onrender.com/api/v1/health; then exit 0; fi
            echo "Not up yet ($i/30)"; sleep 20
          done
          exit 1
```
- `environment: production` is created automatically by GitHub on first run (you can add protection rules later in Settings → Environments).
- The `sleep 60` stops the check from hitting the *old* instance before the new one is live.
- This job is skipped on PRs and on `develop`; it shows as "skipped", which is expected.

Commit: `git commit -m "ci(E6-S5): deploy to Render on push to main"`.

---

### E6-S6 Verify and document
1. Merge the E6 PR into `develop` (after review by Dev2).
2. Open a release PR `develop` → `main`, wait for CI, merge.
3. Actions tab → the `main` run: `build-and-test` ✅ → `docker-build` ✅ → `deploy` ✅.
4. On the live site: register a user, log in as admin, view the routine, try the assistant.
5. Record the live URLs in `README.md` (Run / Live section) and in `docs/agent.md` (notes).
6. Tick E6 in `docs/TEAM_PLAN.md` and set the status in `docs/agent.md` to Done (same PR as the README change).
7. Screenshots for the demo: a green Actions run, the Render dashboard, the live app.

---

## Definition of Done
- [ ] `docker compose up --build` works from a clean clone with `.env`
- [ ] No credentials in the Dockerfile, compose, `render.yaml` or the repo (`git grep -n "AQ\.\|password=" ` finds nothing real)
- [ ] CI: build-and-test + docker-build on PRs; deploy on push to `main`
- [ ] The live Render URL is public, and `/api/v1/health` returns UP
- [ ] `docs/agent.md` and `docs/TEAM_PLAN.md` updated

## Team rules reminder
- No AI co-author trailers or "Generated with" lines in commits or PRs.
- Never push to `main` directly. Feature branch → PR into `develop` → release PR into `main`.
- Never commit `.env` or the Gemini key. Share the key privately.
