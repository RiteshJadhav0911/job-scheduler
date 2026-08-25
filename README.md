# Distributed Job Scheduler

A production-style job scheduling platform: auth → projects → queues → jobs, with a
Spring Boot backend (atomic job claiming, configurable retry/backoff, dead-letter queue,
worker heartbeats, cron scheduling) and a React dashboard.

Stack: **Java 17 + Spring Boot 3 + MySQL 8** on the backend, **React + Vite + Tailwind**
on the frontend — see `docs/design-decisions.md` for why.

## Docs

- [`docs/architecture.md`](docs/architecture.md) — component diagram, job lifecycle state machine
- [`docs/er-diagram.md`](docs/er-diagram.md) — full schema + normalization/indexing rationale
- [`docs/api-documentation.md`](docs/api-documentation.md) — every endpoint, with a remote-worker pseudocode loop
- [`docs/design-decisions.md`](docs/design-decisions.md) — trade-offs (why row-locking not a broker, leases, DLQ shape, etc.)

## Quick start (Docker)

**Windows:** just double-click **`start.bat`** in the project root. It checks Docker is
installed, runs `docker compose up --build -d`, waits for the backend health check, and
opens the dashboard in your default browser automatically. Run **`stop.bat`** when you're
done to shut the containers down.

**Mac/Linux/manual:**
```bash
docker compose up --build
```
- Backend: http://localhost:8080
- Frontend: http://localhost:5173
- MySQL: localhost:3306 (`scheduler_user` / `scheduler_pass`)

## Quick start (no Docker)

If Docker Desktop isn't cooperating, **`start-manual.bat`** runs the backend (via Maven)
and frontend (via npm) directly as regular processes — no Docker involved. It checks for
`mvn`/`npm` on PATH, starts each in its own console window, waits for the backend health
check, then opens the browser automatically. Requires MySQL running locally already (the
script reminds you of the `CREATE DATABASE`/`CREATE USER` statements if you haven't set
that up yet — see the manual steps below for the exact commands).

Then in the UI: **Register** a workspace → create a **Project** → create a **Queue** →
**Enqueue Job** with handler `noop` (always succeeds) or `flaky_demo` (fails ~50% of the
time, to watch the retry/backoff/DLQ pipeline in action). The embedded worker starts
polling automatically — no separate worker process needed for the demo.

## Quick start (manual)

**Backend**
```bash
cd backend
# create the DB once: CREATE DATABASE job_scheduler;
export DB_HOST=localhost DB_USER=scheduler_user DB_PASSWORD=scheduler_pass
mvn spring-boot:run
```
schema.sql runs automatically on boot (`spring.sql.init.mode=always`) — no separate
migration step needed.

> **If you already ran an earlier version of this project against your database:**
> `schema.sql` only uses `CREATE TABLE IF NOT EXISTS`, so it won't alter tables that
> already exist. If you hit a schema-related error (e.g. a NOT NULL constraint that a
> newer version of this project relaxed), drop and recreate the database so it picks up
> the current schema fresh:
> ```sql
> DROP DATABASE job_scheduler;
> CREATE DATABASE job_scheduler;
> ```
> Then run `mvn spring-boot:run` again.

**Frontend**
```bash
cd frontend
npm install
npm run dev
```
Vite proxies `/api` and `/ws` to `localhost:8080` (see `vite.config.js`), so no CORS setup
is needed in dev.

## Running a remote worker

Any process in any language can act as a worker — it just needs to speak three endpoints.
See the pseudocode loop in `docs/api-documentation.md#workers`. This is what makes the
system horizontally scalable: run more worker processes, anywhere, without touching the
API server.

## Tests

```bash
cd backend
mvn test
```
- `RetryPolicyTest` / `CronServiceTest` — pure unit tests, no infra needed.
- `JobClaimConcurrencyTest` — spins 20 concurrent "workers" against a real MySQL
  (via Testcontainers) racing to claim the same job, and asserts exactly one wins. This is
  the test that actually exercises the reliability guarantee the whole design rests on.
  Requires Docker to be running.

## Project layout

```
backend/    Spring Boot API + scheduler tick + embedded worker
frontend/   React dashboard (queues, job explorer, workers, live metrics)
docs/       architecture, ER diagram, API reference, design decisions
docker-compose.yml
```
