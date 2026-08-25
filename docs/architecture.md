# System Architecture
## Overview
The platform is a single Spring Boot application that plays three roles at once, all
talking to the same MySQL database as the source of truth:

1. **API server** — REST endpoints for auth, projects, queues, retry policies, and jobs.
2. **Scheduler clock** (`SchedulerTickService`) — promotes due delayed/scheduled jobs,
   fires cron definitions, reclaims jobs from crashed workers, and sweeps dead workers.
3. **Embedded worker** (`WorkerPoolManager`) — an in-process worker so the system executes
   jobs without a separately-deployed worker binary, using the exact same claim/lease/retry
   pipeline a remote worker uses over `WorkerController`.

Because the API server, scheduler, and (embedded) worker share one codebase and one
database, horizontal scaling is just "run more instances of this Spring Boot app" plus
optionally "run more standalone worker processes in any language that speak the
`/api/workers/*` REST contract." No component is a singleton or holds in-memory state
that would break under multiple replicas — every coordination point (claiming a job,
firing a cron entry, reclaiming a lease) goes through a locked database row.

## Component Diagram

```mermaid
flowchart TB
    subgraph Client
        UI[React Dashboard]
    end

    subgraph "Spring Boot App (N replicas)"
        API[REST Controllers]
        AUTH[JWT Auth Filter]
        JS[JobService]
        QS[QueueService]
        WS[WorkerService]
        TICK[SchedulerTickService]
        WPM[WorkerPoolManager<br/>embedded worker]
        WS_BROKER[WebSocket Broker]
    end

    subgraph Workers
        REMOTE1[Remote Worker Process A]
        REMOTE2[Remote Worker Process B]
    end

    DB[(MySQL 8<br/>InnoDB)]

    UI -->|REST + JWT| API
    UI <-->|STOMP/WS| WS_BROKER
    API --> AUTH --> JS
    API --> QS
    API --> WS
    JS --> DB
    QS --> DB
    WS --> DB
    TICK -->|promote / fire cron / reclaim| DB
    WPM -->|poll & claim via JobService| JS
    REMOTE1 -->|POST /api/workers/*/claim| API
    REMOTE2 -->|POST /api/workers/*/claim| API
    WS_BROKER -->|metrics every 3s| DB
```

## Job Lifecycle
```mermaid
stateDiagram-v2
    [*] --> Queued: IMMEDIATE
    [*] --> Scheduled: DELAYED / SCHEDULED / RECURRING
    Scheduled --> Queued: run_at reached (tick promotes)
    Queued --> Claimed: worker wins SELECT...FOR UPDATE SKIP LOCKED
    Claimed --> Running: markRunning (attempt_count++)
    Running --> Completed: handler succeeds
    Running --> Scheduled: handler fails, attempts remain (backoff delay)
    Running --> DeadLettered: handler fails, attempts exhausted
    Claimed --> Queued: lease expired, worker presumed crashed
    Running --> Queued: lease expired, worker presumed crashed
    DeadLettered --> Queued: manual reprocess from DLQ
    Completed --> [*]
    DeadLettered --> [*]
```

## Why this shape (short version)
- **Polling + row locking instead of a message broker.** The assignment's core ask is a
  scheduler with rich lifecycle/retry/DLQ semantics, not a generic pub/sub bus. MySQL's
  `SELECT ... FOR UPDATE SKIP LOCKED` gives exactly-once claiming with zero extra
  infrastructure, and every piece of job state (status, attempts, errors, lease) lives in
  one place that's trivial to query for the dashboard. Trade-offs are discussed in
  `design-decisions.md`.
- **Leases, not just worker-reported completion.** A worker can crash mid-job. The
  `lock_expires_at` column means the system notices and reclaims the job on its own,
  rather than a job silently stuck in `RUNNING` forever.
- **Separate thread pools for ticking vs. executing.** A slow job handler can never starve
  the promotion/cron/reclaim ticks, because they run on different `ExecutorService`s.

See `er-diagram.md` for the schema, `api-documentation.md` for endpoints, and
`design-decisions.md` for the full set of trade-offs and alternatives considered.
