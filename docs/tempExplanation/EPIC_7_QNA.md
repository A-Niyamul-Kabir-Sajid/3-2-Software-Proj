# Epic 7 explanation

## Question

How should Epic 7 be shown in the project presentation?

## Answer

Epic 7 is currently marked **Not done**, so it should be presented as a planned bonus feature unless its implementation is completed before the presentation.

If implemented, demonstrate it in this order:

1. Open `/actuator/health` and show that the application returns `UP`.
2. Open `/actuator/prometheus` and show that ClassSync metrics are exposed.
3. Open Prometheus at `http://localhost:9090`, then show **Status > Targets** with the `classsync` target marked **UP**.
4. Open Grafana at `http://localhost:3001` and show the provisioned ClassSync dashboard.
5. Point out the dashboard panels for HTTP request rate, p95 latency, 5xx errors, JVM heap usage, business counters, and application uptime.
6. Open the second cloud deployment and show `/api/v1/health` returning `UP`.

Suggested presentation wording:

> Epic 7 adds observability to ClassSync. Actuator exposes health and metrics, Prometheus collects them, and Grafana visualizes system performance and business activity. The same Docker application is also deployed to a second cloud platform.

The full requirements are in [`docs/epics/E7-observability.md`](../epics/E7-observability.md).
