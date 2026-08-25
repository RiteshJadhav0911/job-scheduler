-- =====================================================================
-- Distributed Job Scheduler — Relational Schema (MySQL 8)
-- Design notes are in docs/design-decisions.md and docs/er-diagram.md
-- =====================================================================

CREATE TABLE IF NOT EXISTS organizations (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    name            VARCHAR(150) NOT NULL,
    slug            VARCHAR(150) NOT NULL UNIQUE,
    created_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS users (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    role            ENUM('ADMIN','MEMBER','VIEWER') NOT NULL DEFAULT 'MEMBER',
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_users_org FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE CASCADE,
    INDEX idx_users_org (organization_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS projects (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    name            VARCHAR(150) NOT NULL,
    api_key         VARCHAR(64) NOT NULL UNIQUE,          -- used by workers/services to auth against this project
    description     VARCHAR(500),
    created_by      BIGINT,
    created_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_projects_org FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE CASCADE,
    CONSTRAINT fk_projects_creator FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL,
    UNIQUE KEY uq_project_name_per_org (organization_id, name),
    INDEX idx_projects_org (organization_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS retry_policies (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id          BIGINT NOT NULL,
    name                VARCHAR(100) NOT NULL,
    strategy            ENUM('FIXED','LINEAR','EXPONENTIAL') NOT NULL DEFAULT 'EXPONENTIAL',
    max_attempts        INT NOT NULL DEFAULT 3,
    base_delay_ms       BIGINT NOT NULL DEFAULT 2000,
    max_delay_ms        BIGINT NOT NULL DEFAULT 300000,
    jitter              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_retry_policy_project FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    UNIQUE KEY uq_retry_policy_name_per_project (project_id, name)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS queues (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id          BIGINT NOT NULL,
    name                VARCHAR(100) NOT NULL,
    status              ENUM('ACTIVE','PAUSED') NOT NULL DEFAULT 'ACTIVE',
    priority            INT NOT NULL DEFAULT 5,             -- 1 (highest) - 10 (lowest); used as tiebreaker across queues
    concurrency_limit   INT NOT NULL DEFAULT 5,             -- max jobs from this queue running at once, cluster-wide
    default_retry_policy_id BIGINT,
    rate_limit_per_sec  INT,                                 -- bonus: NULL = unlimited
    created_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_queue_project FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_queue_retry_policy FOREIGN KEY (default_retry_policy_id) REFERENCES retry_policies(id) ON DELETE SET NULL,
    UNIQUE KEY uq_queue_name_per_project (project_id, name),
    INDEX idx_queue_project_status (project_id, status)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS workers (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id          BIGINT,                              -- NULL = a global worker (e.g. the embedded in-process
                                                               -- worker), which polls every project's active queues
                                                               -- rather than belonging to one project
    worker_key          VARCHAR(100) NOT NULL UNIQUE,       -- stable identity across restarts (hostname+pid or configured)
    hostname            VARCHAR(150),
    status              ENUM('ONLINE','OFFLINE','DRAINING') NOT NULL DEFAULT 'OFFLINE',
    concurrency         INT NOT NULL DEFAULT 4,
    current_load        INT NOT NULL DEFAULT 0,
    queues_subscribed   VARCHAR(500),                       -- comma-separated queue names/patterns this worker polls
    started_at          DATETIME(6),
    last_seen_at        DATETIME(6),
    created_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_worker_project FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE SET NULL,
    INDEX idx_worker_project_status (project_id, status),
    INDEX idx_worker_last_seen (last_seen_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS worker_heartbeats (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    worker_id       BIGINT NOT NULL,
    reported_at     DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    current_load    INT NOT NULL DEFAULT 0,
    cpu_percent     DECIMAL(5,2),
    memory_mb       INT,
    CONSTRAINT fk_heartbeat_worker FOREIGN KEY (worker_id) REFERENCES workers(id) ON DELETE CASCADE,
    INDEX idx_heartbeat_worker_time (worker_id, reported_at)
) ENGINE=InnoDB;
-- Heartbeats are high-write/append-only; workers.last_seen_at is denormalized for fast liveness checks
-- so we don't have to aggregate this table on every dispatch tick. Old rows are pruned by a retention job.

CREATE TABLE IF NOT EXISTS jobs (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    queue_id            BIGINT NOT NULL,
    parent_job_id       BIGINT,                              -- for batch jobs: child rows point to the batch parent
    job_type            ENUM('IMMEDIATE','DELAYED','SCHEDULED','RECURRING','BATCH') NOT NULL DEFAULT 'IMMEDIATE',
    status              ENUM('QUEUED','SCHEDULED','CLAIMED','RUNNING','COMPLETED','FAILED','DEAD_LETTERED','CANCELLED')
                            NOT NULL DEFAULT 'QUEUED',
    priority            INT NOT NULL DEFAULT 5,
    handler             VARCHAR(150) NOT NULL,                -- logical task name the worker dispatches on, e.g. "send_email"
    payload             JSON,
    idempotency_key     VARCHAR(150),                         -- optional; enforced unique per queue when present
    retry_policy_id     BIGINT,
    max_attempts        INT NOT NULL DEFAULT 3,
    attempt_count       INT NOT NULL DEFAULT 0,
    run_at              DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),  -- earliest eligible execution time
    claimed_by          BIGINT,                                -- worker_id currently holding the job
    claimed_at          DATETIME(6),
    lock_expires_at      DATETIME(6),                          -- claim lease; reclaimed if worker dies mid-run
    started_at          DATETIME(6),
    completed_at        DATETIME(6),
    last_error          TEXT,
    created_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_job_queue FOREIGN KEY (queue_id) REFERENCES queues(id) ON DELETE CASCADE,
    CONSTRAINT fk_job_parent FOREIGN KEY (parent_job_id) REFERENCES jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_job_retry_policy FOREIGN KEY (retry_policy_id) REFERENCES retry_policies(id) ON DELETE SET NULL,
    CONSTRAINT fk_job_claimed_worker FOREIGN KEY (claimed_by) REFERENCES workers(id) ON DELETE SET NULL,
    UNIQUE KEY uq_job_idempotency (queue_id, idempotency_key),
    -- The composite index below is the one the atomic-claim query hits: workers scan for
    -- QUEUED jobs, ordered by priority then run_at, filtered to a specific queue.
    INDEX idx_job_dispatch (queue_id, status, priority, run_at),
    INDEX idx_job_status (status),
    INDEX idx_job_run_at (run_at),
    INDEX idx_job_parent (parent_job_id),
    INDEX idx_job_lock_expiry (status, lock_expires_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS job_executions (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    job_id          BIGINT NOT NULL,
    attempt_number  INT NOT NULL,
    worker_id       BIGINT,
    status          ENUM('RUNNING','SUCCEEDED','FAILED','TIMED_OUT') NOT NULL,
    started_at      DATETIME(6) NOT NULL,
    finished_at     DATETIME(6),
    duration_ms     BIGINT,
    error_message   TEXT,
    stack_trace     TEXT,
    CONSTRAINT fk_execution_job FOREIGN KEY (job_id) REFERENCES jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_execution_worker FOREIGN KEY (worker_id) REFERENCES workers(id) ON DELETE SET NULL,
    UNIQUE KEY uq_execution_attempt (job_id, attempt_number),
    INDEX idx_execution_job (job_id),
    INDEX idx_execution_worker (worker_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS job_logs (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    job_id          BIGINT NOT NULL,
    execution_id    BIGINT,
    level           ENUM('DEBUG','INFO','WARN','ERROR') NOT NULL DEFAULT 'INFO',
    message         TEXT NOT NULL,
    logged_at       DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_log_job FOREIGN KEY (job_id) REFERENCES jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_log_execution FOREIGN KEY (execution_id) REFERENCES job_executions(id) ON DELETE CASCADE,
    INDEX idx_log_job (job_id),
    INDEX idx_log_time (logged_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS scheduled_jobs (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    queue_id            BIGINT NOT NULL,
    name                VARCHAR(150) NOT NULL,
    cron_expression     VARCHAR(100) NOT NULL,                -- standard 5-field cron
    timezone            VARCHAR(50) NOT NULL DEFAULT 'UTC',
    handler             VARCHAR(150) NOT NULL,
    payload_template    JSON,
    retry_policy_id     BIGINT,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    next_run_at         DATETIME(6),
    last_run_at         DATETIME(6),
    last_enqueued_job_id BIGINT,
    created_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_scheduled_queue FOREIGN KEY (queue_id) REFERENCES queues(id) ON DELETE CASCADE,
    CONSTRAINT fk_scheduled_retry_policy FOREIGN KEY (retry_policy_id) REFERENCES retry_policies(id) ON DELETE SET NULL,
    INDEX idx_scheduled_next_run (is_active, next_run_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS dead_letter_jobs (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    original_job_id     BIGINT NOT NULL,
    queue_id            BIGINT NOT NULL,
    handler             VARCHAR(150) NOT NULL,
    payload             JSON,
    attempt_count       INT NOT NULL,
    final_error         TEXT,
    moved_at            DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    reprocessed         BOOLEAN NOT NULL DEFAULT FALSE,
    reprocessed_job_id  BIGINT,
    CONSTRAINT fk_dlq_original_job FOREIGN KEY (original_job_id) REFERENCES jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_dlq_queue FOREIGN KEY (queue_id) REFERENCES queues(id) ON DELETE CASCADE,
    INDEX idx_dlq_queue (queue_id),
    INDEX idx_dlq_moved_at (moved_at)
) ENGINE=InnoDB;

