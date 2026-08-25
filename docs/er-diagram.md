# Entity-Relationship Diagram
```mermaid
erDiagram
    ORGANIZATIONS ||--o{ USERS : has
    ORGANIZATIONS ||--o{ PROJECTS : has
    USERS ||--o{ PROJECTS : creates
    PROJECTS ||--o{ QUEUES : contains
    PROJECTS ||--o{ RETRY_POLICIES : defines
    PROJECTS ||--o{ WORKERS : registers
    QUEUES ||--o{ JOBS : holds
    QUEUES ||--o{ SCHEDULED_JOBS : defines
    QUEUES ||--o{ DEAD_LETTER_JOBS : receives
    RETRY_POLICIES ||--o{ QUEUES : "default for"
    RETRY_POLICIES ||--o{ JOBS : "applies to"
    RETRY_POLICIES ||--o{ SCHEDULED_JOBS : "applies to"
    JOBS ||--o{ JOB_EXECUTIONS : "attempt history"
    JOBS ||--o{ JOB_LOGS : logs
    JOBS ||--o{ JOBS : "parent (batch)"
    JOBS ||--o| DEAD_LETTER_JOBS : "moved to"
    WORKERS ||--o{ JOB_EXECUTIONS : executes
    WORKERS ||--o{ WORKER_HEARTBEATS : reports
    WORKERS ||--o{ JOBS : "currently claims"
    JOB_EXECUTIONS ||--o{ JOB_LOGS : "scoped logs"

    ORGANIZATIONS {
        bigint id PK
        varchar name
        varchar slug UK
    }
    USERS {
        bigint id PK
        bigint organization_id FK
        varchar email UK
        varchar password_hash
        enum role
    }
    PROJECTS {
        bigint id PK
        bigint organization_id FK
        varchar name
        varchar api_key UK
        bigint created_by FK
    }
    RETRY_POLICIES {
        bigint id PK
        bigint project_id FK
        enum strategy
        int max_attempts
        bigint base_delay_ms
        bigint max_delay_ms
        boolean jitter
    }
    QUEUES {
        bigint id PK
        bigint project_id FK
        varchar name
        enum status
        int priority
        int concurrency_limit
        bigint default_retry_policy_id FK
        int rate_limit_per_sec
    }
    WORKERS {
        bigint id PK
        bigint project_id FK
        varchar worker_key UK
        enum status
        int concurrency
        int current_load
        datetime last_seen_at
    }
    WORKER_HEARTBEATS {
        bigint id PK
        bigint worker_id FK
        datetime reported_at
        int current_load
    }
    JOBS {
        bigint id PK
        bigint queue_id FK
        bigint parent_job_id FK
        enum job_type
        enum status
        int priority
        varchar handler
        json payload
        varchar idempotency_key
        bigint retry_policy_id FK
        int max_attempts
        int attempt_count
        datetime run_at
        bigint claimed_by FK
        datetime lock_expires_at
        text last_error
    }
    JOB_EXECUTIONS {
        bigint id PK
        bigint job_id FK
        int attempt_number
        bigint worker_id FK
        enum status
        datetime started_at
        datetime finished_at
        bigint duration_ms
        text error_message
    }
    JOB_LOGS {
        bigint id PK
        bigint job_id FK
        bigint execution_id FK
        enum level
        text message
        datetime logged_at
    }
    SCHEDULED_JOBS {
        bigint id PK
        bigint queue_id FK
        varchar cron_expression
        varchar timezone
        varchar handler
        boolean is_active
        datetime next_run_at
    }
    DEAD_LETTER_JOBS {
        bigint id PK
        bigint original_job_id FK
        bigint queue_id FK
        int attempt_count
        text final_error
        boolean reprocessed
    }
```

## Key design points

- **Normalization.** The schema is in 3NF: every non-key column depends on the whole
  primary key and nothing but the key (e.g. `job_executions` is split out from `jobs`
  precisely so per-attempt history isn't crammed into repeating columns on the job row).
  The one deliberate denormalization is `workers.last_seen_at` / `current_load`, which
  duplicate data derivable from `worker_heartbeats` — done so the dispatcher's hot-path
  liveness check never has to aggregate the heartbeat table.
- **Cascading.** `ON DELETE CASCADE` runs from Organization → User/Project → Queue → Job →
  JobExecution/JobLog, so deleting a project cleanly removes everything under it.
  `ON DELETE SET NULL` is used where the parent is optional context rather than an owner
  (e.g. a job's `retry_policy_id`, a project's `created_by` user) — deleting the policy or
  user shouldn't silently delete jobs.
- **Indexing.** `idx_job_dispatch (queue_id, status, priority, run_at)` is the index the
  atomic-claim query hits directly — it's a composite, leftmost-prefix match for
  `WHERE queue_id = ? AND status = 'QUEUED' ... ORDER BY priority, run_at`. Separate
  single-column indexes exist for the dashboard/explorer's broader filters
  (`idx_job_status`, `idx_job_run_at`) and for the lease-reclaim sweep
  (`idx_job_lock_expiry`).
- **Keys.** Natural-language uniqueness is enforced where it matters for correctness, not
  just convenience: `(queue_id, idempotency_key)` prevents duplicate job submission,
  `(project_id, name)` prevents two queues in a project sharing a name, and
  `(job_id, attempt_number)` guarantees exactly one execution row per attempt.
