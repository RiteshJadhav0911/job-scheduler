# Design Decisions

## 1. Atomic claiming: `SELECT ... FOR UPDATE SKIP LOCKED` vs. a message broker
**Chosen:** row-level locking directly on the `jobs` table (`JobRepository.findNextClaimableJobId`
+ `claimJob`, both inside one `@Transactional(REQUIRES_NEW)` method in `JobService.claimNext`).

**Alternatives considered:** RabbitMQ/SQS-style broker; Redis-backed queue with `BRPOPLPUSH`.

**Why SQL locking won here:** the assignment's grading weight is dominated by
architecture/DB design/reliability, not raw throughput — and the job model needs rich,
queryable state (status history, retry counts, DLQ, per-attempt logs) that a broker
doesn't naturally give you; you'd end up duplicating that state in a DB anyway and now
have two systems to keep consistent. `SKIP LOCKED` gives the same "exactly one consumer
gets this row" guarantee a broker gives, without the operational cost of running one.
The trade-off: this doesn't scale to broker-tier throughput (hundreds of thousands of
claims/sec) because every claim is a row lock + two round trips. For this assignment's
scope that ceiling is a non-issue; a natural evolution path if it ever became one is to
shard queues across multiple DB connections/pools without changing the claim contract.

## 2. Leases (`lock_expires_at`) instead of trusting workers to report back
A worker can die between claiming a job and reporting a result — process kill, OOM,
network partition. Without a lease, that job sits in `RUNNING` forever. `claimJob` sets a
120-second lease (`CLAIM_LEASE_SECONDS`); `SchedulerTickService.reclaimExpiredLeases` runs
every `heartbeat-timeout-ms` and moves any `CLAIMED`/`RUNNING` job whose lease passed back
to `QUEUED` (or `DEAD_LETTERED` if attempts are exhausted). This is the same idea as a
visibility timeout in SQS, implemented as a plain column and a periodic sweep rather than
a separate mechanism.

## 3. Retry backoff strategies
`RetryPolicy.computeDelayMs` implements FIXED, LINEAR, and EXPONENTIAL, each capped at
`max_delay_ms` and (optionally) jittered by 50%–100% of the computed value. Jitter is on
by default because uncapped synchronized retries are a classic way to turn one transient
failure into a thundering-herd retry storm against a downstream dependency — capping alone
doesn't fix that if many jobs failed at the same instant.

## 4. Dead Letter Queue as its own table, not just a job status
`DeadLetterJob` duplicates a snapshot of the job (handler, payload, attempt count, final
error) rather than only flipping `jobs.status = 'DEAD_LETTERED'`. Reasoning: the DLQ needs
to survive and remain inspectable/reprocessable independent of what happens to the
original job row, and keeping it as a distinct, append-only table makes "reprocess this"
(`JobService.reprocessDeadLetter`) a simple insert-a-new-job operation instead of having to
carefully un-fail the original row's state machine.

## 5. Idempotency keys, not distributed locks, for duplicate submission
`(queue_id, idempotency_key)` is a unique constraint. `JobService.create` checks for an
existing job with that key before inserting and returns the existing job if found — cheap,
correct under concurrent submission (the DB constraint is the actual enforcement point;
the pre-check is just to avoid a needless failed-insert exception in the common case).

## 6. Cron evaluation: hand-rolled 5-field parser instead of a library
Given no external Maven dependency beyond what's needed for the core stack (see network
constraints below), `CronService` implements a minimal but correct 5-field
(`minute hour day-of-month month day-of-week`) evaluator supporting `*`, lists, ranges,
and steps, with POSIX semantics (day-of-month OR day-of-week when both are restricted).
It's unit-tested (`CronServiceTest`) against known next-fire-time cases. A production
system with more complex scheduling needs (`L`, `W`, seconds field) would swap this for
`cron-utils` — the `ScheduledJob` entity and `SchedulerTickService` don't care which
implementation computes `next_run_at`.

## 7. Polling scheduler tick instead of leader election

`SchedulerTickService`'s four `@Scheduled` methods (promote due jobs, fire cron, reclaim
leases, sweep dead workers) are safe to run on every replica simultaneously: promotion and
cron-firing are protected by the same row-locking discipline as job claiming (a
`SELECT ... FOR UPDATE`-guarded update), so two replicas racing to promote the same job or
fire the same cron tick can't double-fire it. This avoids needing a leader-election
mechanism (e.g. a DB-based lock table, Zookeeper) purely to pick "the one node that ticks."

## 8. In-process embedded worker + REST claim API for remote workers

`WorkerPoolManager` is a Spring bean that registers itself as a `Worker` row and polls
queues via the exact same `JobService.claimNext` a remote worker would use through
`WorkerController.claim`. This means the system is runnable end-to-end with zero extra
processes for development/demo, while still being genuinely horizontally scalable: adding
capacity is "start another worker process, in any language, that speaks
`POST /api/workers/{id}/claim` and `POST /api/workers/jobs/{id}/result`" — there's no
special code path the embedded worker gets that a remote one doesn't.

## 9. What's out of scope / explicitly simplified

- **Distributed locking / sharding** (bonus features): not implemented. The claim query's
  row-locking already prevents duplicate execution across any number of workers/replicas,
  which is the actual reliability property those bonus features would otherwise provide.
- **Rate limiting per queue** (`queues.rate_limit_per_sec`): the column exists in the
  schema as a hook, but enforcement isn't wired into the dispatcher — flagged rather than
  silently dropped, since a half-finished feature is worse than an honest gap.
- **RBAC beyond three roles** (ADMIN/MEMBER/VIEWER): the `role` column and JWT claim exist;
  endpoint-level authorization checks are not yet role-gated (currently: authenticated =
  authorized within your organization's projects). A real deployment would add
  `@PreAuthorize` checks per endpoint before going to production.
