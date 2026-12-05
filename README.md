# ClassSync — Progressive Web App for CR / Teacher / Student workflow

Monorepo, frontend and backend fully separated.

```
backend/    Java Spring Boot REST API (modular, package-by-module)
frontend/   Installable PWA (HTML/CSS/JS, service worker, offline cache)
docs/       Plans, architecture, per-person task prompts
```

## Documentation
- [docs/PROJECT_GUIDELINE.md](docs/PROJECT_GUIDELINE.md): CSE 3220 requirements & rubric
- [docs/TEAM_PLAN.md](docs/TEAM_PLAN.md): epics, stories, owners
- [docs/epics/](docs/epics/): detailed spec per epic + shared conventions
- [docs/agent.md](docs/agent.md): instructions for AI agents & epic status board
- [docs/GIT_WORKFLOW.md](docs/GIT_WORKFLOW.md): branching, commits, PR & review
- [docs/API.md](docs/API.md): REST API reference

## Run
- Frontend: `cd frontend && npx serve .` (or any static server) → http://localhost:3000
- Backend: needs PostgreSQL and the env vars from [backend/.env.example](backend/.env.example) (at least `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`), then `cd backend && mvn spring-boot:run` → http://localhost:8080 (Swagger: `/swagger-ui.html`)
- Tests: `cd backend && mvn clean verify` (H2, no database needed)

## Monitoring

The local observability stack runs with Docker Compose. Copy `.env.example` to `.env` and set unique values for `DB_PASSWORD`, `JWT_SECRET`, `PROMETHEUS_PASSWORD`, and `GRAFANA_ADMIN_PASSWORD`. Create `.secrets/prometheus_password` containing the exact value of `PROMETHEUS_PASSWORD`; keep both files out of version control.

```powershell
New-Item -ItemType Directory -Force .secrets
Copy-Item .env.example .env
# Set secrets in .env, then write the same Prometheus password to:
# .secrets/prometheus_password
docker compose up --build
```

- Prometheus: http://localhost:9090 → **Status → Targets**; the `classsync` target should be UP.
- Grafana: http://localhost:3001 (username `GRAFANA_ADMIN_USER`, password `GRAFANA_ADMIN_PASSWORD`); the provisioned **ClassSync** dashboard includes HTTP rate/latency/errors, JVM heap, business counters, and uptime.
- The Actuator health and info endpoints are public; Prometheus scraping requires HTTP Basic credentials. The password file is mounted read-only into Prometheus.
- Stop the stack with `docker compose down`. Persistent database and metrics data are kept in named volumes.

> The chat message counter is prepared in the shared metrics component; it starts receiving increments when the E4 chat service is integrated and calls `BusinessMetrics.chatMessageSent()`.

## Second deployment

Fly.io configuration is provided at [`deploy/fly/fly.toml`](deploy/fly/fly.toml) and uses the root [`Dockerfile`](Dockerfile). This is deployment-ready configuration, not a live deployment; the app name and public URL must be set after provisioning a Fly app and managed PostgreSQL database.

1. Install and authenticate the Fly CLI, then replace the placeholder `app` name and select an available `primary_region` in `deploy/fly/fly.toml`.
2. From the repository root, run `fly launch --config deploy/fly/fly.toml --no-deploy`.
3. Provision or attach a managed PostgreSQL database. Set `DB_URL` (JDBC URL), `DB_USERNAME`, `DB_PASSWORD`, and a unique `JWT_SECRET` as Fly secrets. Set `CORS_ALLOWED_ORIGIN` to the deployed frontend origin and optionally configure `ADMIN_EMAIL`, `ADMIN_PASSWORD`, and `LLM_API_KEY`.
4. Deploy using `fly deploy --config deploy/fly/fly.toml`.
5. Verify `https://<your-fly-app>.fly.dev/api/v1/health` returns `{"status":"UP"}` and record the URL here.

Live second-deployment URL: **pending Fly.io provisioning by the project owner**.
