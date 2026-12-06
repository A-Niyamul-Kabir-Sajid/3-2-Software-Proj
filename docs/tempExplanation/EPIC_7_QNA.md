# Epic 7 explanation

## Question

How should Epic 7 be shown in the project presentation?

## Answer

Epic 7 is currently **In progress** — Spring Boot Actuator, custom Micrometer business counters, Prometheus, provisioned Grafana dashboards, Railway deployment config (`deploy/railway/railway.json`), tests (`ActuatorIT`), and README/API documentation are implemented and verified by Maven tests. Only the live `docker compose up --build` run/screenshot and final Railway live URL remain to mark it **Done**.

Demonstrate it in this order:

1. Open `/actuator/health` and show that the application returns `UP` (and `/actuator/info` returns `ClassSync` + version).
2. Open `/actuator/prometheus` (with HTTP Basic credentials `PROMETHEUS_USER` / `PROMETHEUS_PASSWORD`) and show that JVM, HTTP histogram, and ClassSync business metrics (`classsync_notices_total`, `classsync_assignments_completed_total`, `classsync_chat_messages_total`) are exposed.
3. Open Prometheus at `http://localhost:9090`, then show **Status > Targets** with the `classsync` target marked **UP**.
4. Open Grafana at `http://localhost:3001` and show the preloaded **ClassSync** dashboard.
5. Point out the 6 dashboard panels: HTTP request rate, p95 response latency, 5xx error rate, JVM heap usage, notices/assignments/chat business counters, and application uptime.
6. Open the second cloud deployment URL (Railway) and show `/api/v1/health` returning `UP`.

Suggested presentation wording:

> Epic 7 adds observability to ClassSync. Actuator exposes health and metrics, Prometheus collects them, and Grafana visualizes system performance and business activity. The same Docker application is also deployed to a second cloud platform.

The full requirements are in [`docs/epics/E7-observability.md`](../epics/E7-observability.md).
