# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Researching unfamiliar or complex features

For unfamiliar or complex features, research existing open-source projects on GitHub before implementing. Compare their approaches, architecture, licenses, and trade-offs. Choose the most suitable solution for the current project instead of reinventing the wheel.

## Commands

Java 25, Spring Boot 4.2.1, Maven Wrapper. Commands are PowerShell, run from the repo root (tests read `contracts/` and `infra/.env` by relative path). No linter is configured.

```powershell
# Unit tests (*Test, Surefire), no Docker needed
.\mvnw.cmd clean test
.\mvnw.cmd test "-Dtest=TicketStateMachineTest"
.\mvnw.cmd test "-Dtest=TicketStateMachineTest#methodName"

# Unit + integration tests (*IT, Failsafe, only in Maven profile `it`), needs the infra stack
.\mvnw.cmd -Pit clean verify

# One integration test class
.\mvnw.cmd -Pit test-compile failsafe:integration-test failsafe:verify "-Dit.test=TicketWorkflowIT"

# Infra: Oracle Free 23, Redis, MinIO (copy infra/.env.example to infra/.env and fill it in first)
docker compose --env-file infra/.env -f infra/compose.yaml up -d
```

- Only use `infra/compose.yaml`. Never run `down -v`: it deletes the data volumes.
- Running the app (`.\mvnw.cmd spring-boot:run`, profile `demo`) requires loading `infra/.env` into the shell and mapping several variables; use the script in `README.md` step 5. Swagger is only enabled in profiles `demo` and `it`.
- Postman collection: see `README.md` for the full procedure. Always pass `--no-report-events`, use an environment file copied outside the repo, and expect about 6 minutes because folder 05 waits for a real schedule slot.

### Integration test rules

- ITs extend `support/BaseIntegrationIT`, which reads `infra/.env` itself and targets the isolated `WO_IT` schema, Redis DB 1 and bucket `wo-it`. `SchemaGuard` refuses to start on another schema. Demo data lives in `WO_DEMO`, Redis DB 0 and `wo-demo`; tests must not touch it.
- `WO_IT` data accumulates across runs: use UUID-based identifiers and never assume empty tables.
- Do not run two IT runs at once, or ITs while a server with scheduling enabled is running.
- Race tests use barriers and separate connections (`support/RaceGate`), not just `sleep`. Do not substitute H2 or fake stores for the real infra.

## Specification and contract

The code implements a written spec (in Vietnamese) at `WO-BE-v1.1.1-Nam-JDK25/docs/wo-be/`. Some documents refer to it as `docs/wo-be/`, but there is no root `docs/` folder. Consult it before changing behaviour:

- `01` business scope, `03` database, `04` HTTP contract, `05` state machine, `07` transactions and races, `08` evidence, `09` alarms/schedules/history, `12` test plan (Q01–Q36).
- If documents conflict, `WO-BE-v1.1.1-Nam-JDK25/03-F01/QUYET-DINH-NAM.md` (decisions D1–D8) wins, then `01`, `05`, `04`, `03`.

Code comments, tests and docs use the spec's IDs: `A01–A09`, `T01–T11`, `N01`, `D01`, `L01–L04` are the 26 API operations (listed in `README.md`); `S01–S10` are state transitions; `C01–C09` are integration points still awaiting confirmation from Ning (the web/mobile side), so do not describe them as approved.

`contracts/openapi.yaml` is the hand-maintained contract. Tests compare it with the runtime `/v3/api-docs` and with the fixtures, so an API change must update the controller/DTO annotations (shared ones in `common/ApiDocs`), `openapi.yaml`, `contracts/fixtures/`, the Postman collection and `contracts/CHANGELOG.md` together.

## Architecture

Single Spring Boot application under `com.paul.work_order_backend`, packaged by layer: `controller`, `service/<feature>` (use cases, transactions, jobs), `dto/<feature>` (request/response records), `entity` (JPA entities and enums), `repository`, `integration/push` and `integration/storage` (FCM, MinIO, Redis upload grants), plus `config`, `common` and `security`. Tests stay grouped by feature. Controllers never open transactions or call repositories/SDKs directly.

**Oracle is the source of truth.** Redis only holds upload grants and a best-effort alarm lock; alarm ingestion must keep working when Redis is down.

### Work order lifecycle

Roles are ADMIN, CD (dispatcher) and FT (field technician). Work orders come from three sources: manual (T01), alarms (N01) and schedules (tick or L04 run-now). All of them go through `TicketStateMachine`, the only place that sets a status. It does no I/O and returns the `WoEvent` to persist plus the push to send.

Write commands (mostly in `TicketCommandService`) follow one pattern: lock the row with `PESSIMISTIC_WRITE` (5 s timeout, surfaced as 503 `WRITE_BUSY`), check, transition, then save the work order and its event in the same transaction and publish a `PushIntent`.

- `WO_EVENTS` is append-only. FT history (A09) is derived from it; there is no history table.
- `version` drives optimistic concurrency via `expectedVersion`. It can increase without an event (an alarm added to an existing work order), so version is not the event count.
- `assignmentNo` identifies the assignment turn: assign (S02) and rework (S09) increment it, and there is at most one evidence row per turn.
- T11 `not_ok` is itself the reassignment (S09); no T04 follows it.

### Error precedence

The order is part of the contract and is covered by `ErrorOrderIT`: 401/403 → 400 malformed input → 422 missing/invalid `expectedVersion` or unknown JSON enum → 404 → 409 `VERSION_CONFLICT` → 409 `INVALID_STATE` → 422 business validation. A work order not owned by the calling FT returns 404, never 403, and must not reveal its version.

Input is deliberately strict: unknown JSON fields, unknown query parameters and scalar coercion are rejected (`WebInputConfig`, `UnknownQueryParamInterceptor`). `PresenceAwareString` distinguishes an absent key from an explicit null.

### Idempotency and races

Unique constraints decide races. The losing transaction is rolled back first, and recovery runs in a **new** transaction outside it (`UK_WO_CREATE` replay, `UK_WO_SOURCE`/`UK_ALARM_EXT` retry, `UX_WO_DUE_SLOT` skip). Methods that need this use `TransactionTemplate` with `REQUIRES_NEW` instead of `@Transactional`. T01/L04 use `Idempotency-Key`: same key and payload replays the original work order, a different payload returns 409 `KEY_REUSED`.

### Evidence images (T09/T10)

Clients PUT to presigned `tmp/` keys. T10 validates and prepares final images outside the database transaction, then rechecks ownership, version and state under the lock. On failure, final images are deleted only if they are known not to be referenced; when the commit result is unknown they are kept. Text-only completion must not touch Redis or MinIO.

### Push and scheduling

`PushListener` runs after commit and hands off to a bounded executor; `PushDispatcher` re-resolves the current target devices before sending. A failed push never rolls back a transition. `PUSH_PROVIDER=MOCK` (default) uses `RecordingPushGateway`; `FCM` needs Firebase credentials.

`ScheduleScanner` finds due schedules and `ScheduleTickService` processes each in its own transaction. Cron is evaluated in `Asia/Ho_Chi_Minh`; persisted times are UTC. Get the time from the injected `Clock`, not `now()` without one.

## Gotchas

- Spring Boot 4 uses Jackson 3: import `tools.jackson.*`, not `com.fasterxml.jackson.databind.*` (annotations stay in `com.fasterxml.jackson.annotation`).
- Flyway owns the schema (Hibernate only validates). Do not edit the existing `V1`–`V3` migrations.
