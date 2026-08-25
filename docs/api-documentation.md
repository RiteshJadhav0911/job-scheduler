# API Documentation
Base URL: `http://localhost:8080/api`
Auth: `Authorization: Bearer <JWT>` on every endpoint except `/auth/*`.

## Auth
| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/auth/register` | `{organizationName, fullName, email, password}` | Creates an Organization + ADMIN User. Returns `{token, userId, email, fullName, role}`. |
| POST | `/auth/login` | `{email, password}` | Returns the same token shape. |

## Projects
| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/projects` | `{name, description}` | Generates a project `api_key` for worker registration. |
| GET | `/projects` | — | Lists projects in the caller's organization. |
| GET | `/projects/{id}` | — | Single project. |

## Retry Policies
| Method | Path | Body |
|---|---|---|
| POST | `/projects/{projectId}/retry-policies` | `{name, strategy: FIXED\|LINEAR\|EXPONENTIAL, maxAttempts, baseDelayMs, maxDelayMs, jitter}` |
| GET | `/projects/{projectId}/retry-policies` | — |

## Queues
| Method | Path | Body / Params | Notes |
|---|---|---|---|
| POST | `/projects/{projectId}/queues` | `{name, priority, concurrencyLimit, defaultRetryPolicyId, rateLimitPerSec}` | |
| GET | `/projects/{projectId}/queues` | — | |
| GET | `/projects/{projectId}/queues/{queueId}` | — | |
| GET | `/projects/{projectId}/queues/{queueId}/stats` | — | Counts per status. |
| POST | `/projects/{projectId}/queues/{queueId}/pause` | — | Stops new claims; in-flight jobs finish. |
| POST | `/projects/{projectId}/queues/{queueId}/resume` | — | |

## Jobs
| Method | Path | Body / Params | Notes |
|---|---|---|---|
| POST | `/jobs` | see below | Returns a list (usually 1 job; N for BATCH). |
| GET | `/jobs/{id}` | — | |
| GET | `/jobs?queueId=&status=&page=&size=` | — | Paginated job explorer feed. |
| POST | `/jobs/dead-letter/{dlqId}/reprocess` | — | Re-enqueues a fresh job from a DLQ entry. |

**CreateJobRequest**
```json
{
  "queueId": 1,
  "jobType": "IMMEDIATE",
  "handler": "send_email",
  "payload": "{\"to\":\"user@example.com\"}",
  "priority": 5,
  "retryPolicyId": null,
  "maxAttempts": 3,
  "idempotencyKey": "welcome-email-user-42",
  "delayMs": null,
  "runAt": null,
  "cronExpression": null,
  "batchPayloads": null
}
```
- `jobType=IMMEDIATE` — enqueued now.
- `jobType=DELAYED` — set `delayMs`; job becomes claimable after `now + delayMs`.
- `jobType=SCHEDULED` — set `runAt` (ISO-8601); job becomes claimable at that instant.
- `jobType=RECURRING` — creates a job now; production cron *definitions* (recurring
  future firings) are created via the `ScheduledJob` entity/table (see schema) — a
  dedicated CRUD controller for this is a natural next endpoint to add.
- `jobType=BATCH` — set `batchPayloads: [...]`; creates one child `IMMEDIATE` job per
  payload plus a completed "parent" grouping row.

## Workers (used by remote worker processes)

| Method | Path | Body / Params | Notes |
|---|---|---|---|
| POST | `/workers/register?projectId=` | `{workerKey, hostname, concurrency, queuesSubscribed}` | Upsert by `workerKey`. |
| POST | `/workers/{workerId}/heartbeat?currentLoad=&cpuPercent=&memoryMb=` | — | Call every few seconds. |
| POST | `/workers/{workerId}/claim?queueId=` | — | Atomically claims and returns the next job, or `null`/204 if the queue is empty. |
| POST | `/workers/jobs/{jobId}/result` | `{success, errorMessage, stackTrace, durationMs}` | Reports the outcome; triggers retry/complete/DLQ logic. |
| GET | `/workers?projectId=` | — | Lists workers (including the embedded one). |

**Minimal remote worker loop (pseudocode):**
```
worker = POST /workers/register
loop:
  job = POST /workers/{worker.id}/claim?queueId=X
  if job:
    result = run(job.handler, job.payload)
    POST /workers/jobs/{job.jobId}/result  { success: true/false, ... }
  POST /workers/{worker.id}/heartbeat
  sleep(poll_interval)
```

## Dashboard

| Method | Path | Notes |
|---|---|---|
| GET | `/projects/{projectId}/dashboard/metrics` | Aggregate totals + per-queue stats. Also pushed over WebSocket at `/topic/projects/{projectId}/metrics` every 3s (connect via SockJS/STOMP to `/ws`). |

## Error format

All errors return:
```json
{ "timestamp": "...", "status": 404, "error": "Job not found" }
```
