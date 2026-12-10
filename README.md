# QueueGate

[![CI](https://github.com/ManojMT19/Queue-Gate/actions/workflows/ci.yml/badge.svg)](https://github.com/ManojMT19/Queue-Gate/actions/workflows/ci.yml)

> **Status: ✅ Core complete.** The full flow works end to end: join, wait, safe admit, receive a pass, enter, event history in PostgreSQL, retries and dead-letter topics, CI, and a load test. Extra ideas are listed under the [Roadmap](#roadmap).

QueueGate is a **virtual waiting room**, like the line you see when a ticket-sale website is overloaded. Users join a line, can check their position, and are let in a few at a time using a short-lived pass.

I built it to practise event-driven backend design with **Redis**, **Kafka** and **PostgreSQL**, and to think carefully about what happens when things fail. There is no frontend. I test it with Postman, PowerShell and k6.

---

## How it works

1. A user **joins** the line. The first time they get `201`. If they join again while still waiting, they get `200` and nothing new happens.
2. The user **polls their position**. While waiting, the answer is `WAITING` with their place in the line.
3. Every **10 seconds** the scheduler admits up to **5 users** from the front of the line. Each one gets a **pass valid for 5 minutes**, and is removed from the line.
4. On the next poll, an admitted user sees `ADMITTED` together with their **pass**.
5. The user sends the pass to **`POST /api/enter`**. A correct pass works **once**.
6. If the pass has expired or was already used, the position check answers `404`. To try again, the user joins again, which counts as a new join.

Every join and every admission is also published to **Kafka** as an event (`user-joined` and `user-admitted`). A second application, **logger-service**, reads both topics and stores the events in **PostgreSQL** as a permanent history.

## API (queue-room, port 8080)

**Join the line:** `POST /api/queue/join`

```json
{ "userId": "ravi" }
```

Answers `201` for a new join and `200` if the user is already waiting.

**Check position:** `GET /api/queue/position/{userId}`

While waiting (`200`):

```json
{ "status": "WAITING", "position": 1, "totalInQueue": 10 }
```

After admission (`200`):

```json
{ "status": "ADMITTED", "pass": "08c63968-c717-4ace-a5e5-c16ed26a5bb3" }
```

`404` means an unknown user, an expired pass, or a pass that was already used.

**Enter with the pass:** `POST /api/enter`

```json
{ "userId": "ravi", "pass": "08c63968-c717-4ace-a5e5-c16ed26a5bb3" }
```

| Answer | Meaning |
|---|---|
| `200` | The pass was valid and has now been used up. |
| `400` | `userId` or `pass` is missing or blank. |
| `401` | The pass is wrong, expired, or already used. A wrong guess does not use up the real pass. |

## Architecture

![QueueGate architecture](docs/architecture.svg)

| Part | Job |
|---|---|
| **queue-room** | Receives all HTTP requests and makes every decision: join rules, the scheduler, pass checks, and publishing events. |
| **Redis** | Stores the live line (a sorted set) and the passes (5-minute expiry). It makes no decisions. |
| **Kafka** | Carries events from queue-room to logger-service, so the two apps stay independent. |
| **PostgreSQL** | Permanent history of events. Used **only** by logger-service. |

Because the apps are independent, queue-room keeps working if logger-service is stopped. Kafka holds the events until logger-service reads them again, within Kafka's retention settings.

## Tech stack

- Java 21, Spring Boot 4.1, Maven
- Redis 7.2 (Spring Data Redis)
- Kafka (apache/kafka 3.7.0, single node, KRaft mode) with Spring for Apache Kafka
- PostgreSQL 16 with Spring Data JPA (logger-service only)
- Docker Compose
- JUnit 5, Mockito, Testcontainers, embedded Kafka for tests, JaCoCo for coverage reports
- GitHub Actions for CI
- k6 for load testing

## Reliability decisions

These are the design choices I made on purpose:

- **A repeat join creates no second event.** The line uses "add only if absent", so a user who is already waiting is not added or published again.
- **Deterministic event IDs.** A join event ID is built from the user and the join time (for example `JOINED:ravi:1794551076235`), so the same join always has the same ID.
- **Same event twice gives one row.** The event ID is the primary key of the `queue_events` table, and logger-service skips an event it has already saved. A duplicate delivery can neither create a second row nor start a retry loop.
- **Safe admit order.** When admitting users, queue-room does not remove anyone from the line first. It reads the next users, creates their passes, publishes `user-admitted` and waits for Kafka to acknowledge it, and only then removes the users from the line. If the app crashes before the last step, the users are still in the line and the next run tries again. The worst case is a retry, not a lost user.
- **Failed publish leaves the user in the line.** If the admitted event cannot be published, the pass created in that run is deleted and the user stays in the line.
- **A pass works once, and is checked in one atomic step.** The check and the delete happen together in Redis (a small Lua script), so two requests cannot both use the same pass. A wrong guess leaves the real pass alone.
- **The pass is sent in the request body, not in the URL**, so it does not end up in access logs or browser history.
- **Bad messages cannot block the consumer.** Temporary failures are retried, and messages that can never succeed are moved to a dead-letter topic. Details below.

## What testing found

While preparing the load test, I found that an admitted user had **no way to receive their pass**. After admission the position check answered `404`, and the pass only existed inside Redis. I fixed it so the position check returns `ADMITTED` with the pass. In the same pass I also:

- stopped printing pass tokens to the console,
- made the pass single-use, with the atomic check described above,
- moved the pass from a query parameter to a `POST` body.

## Retries and dead-letter topics

logger-service reads `user-joined` and `user-admitted`. When saving an event fails:

| Kind of failure | What happens |
|---|---|
| **Temporary** (for example the database is briefly unavailable) | Retried 2 more times, 1 second apart (3 attempts in total). If it still fails, the message goes to the dead-letter topic. |
| **Can never succeed** (for example malformed JSON, raised as `InvalidEventException`) | No retries. The message goes straight to the dead-letter topic. |

The dead-letter topics use Spring Kafka's default naming:

- `user-joined-dlt`
- `user-admitted-dlt`

After a message is moved there, the consumer carries on with the next message, so one bad message cannot stop the rest.

**Look at dead-lettered messages** (replace the topic name as needed):

```powershell
docker exec queuegate-kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic user-joined-dlt --from-beginning
```

## Data

**Redis**
- A sorted set (`waiting_room_zset`) holds the waiting users, scored by join time.
- Each pass is stored as `pass:{userId}` with a 5-minute expiry, and is removed when it is used.

**PostgreSQL, table `queue_events`**

| Column | Meaning |
|---|---|
| `event_id` | Primary key. Same event twice gives one row. |
| `user_id` | The user the event is about. |
| `type` | Event type: `JOINED` or `ADMITTED`. |
| `occurred_at` | When it happened (server time). |

**Event message (JSON, sent through Kafka):** `eventId`, `type`, `userId`, `occurredAt`.

## Tests and CI

**Tests**

- **queue-room:** unit tests (JUnit 5, Mockito) for the admitter (the order of its steps, and that a failed publish keeps the user in the line and deletes the pass), pass handling, the FIFO strategy, the queue service and the Kafka producer.
- **logger-service, `LoggerServiceApplicationTests`:** checks that a duplicate `eventId` is skipped and that `JOINED` and `ADMITTED` events are saved.
- **logger-service, `KafkaDltIntegrationTest`:** runs with embedded Kafka and a PostgreSQL Testcontainer, and checks that malformed JSON ends up in `user-joined-dlt`.

**Checked by hand, not yet automated:** the single-use pass against a real Redis. On 2026-12-09 I confirmed that a wrong pass gives `401` and leaves the pass in place, the right pass gives `200`, a second use gives `401`, and the position check then gives `404`. The unit tests for the pass use a mocked script call, so they do not prove this part.

**Coverage:** JaCoCo is set up for queue-room. I am not quoting a percentage, because the last measurement was taken before the pass and position changes. I will add a number only after measuring again.

Docker must be running for the tests that use Testcontainers.

```powershell
cd queue-room
.\mvnw test

cd ..\logger-service
.\mvnw test
```

**CI (GitHub Actions)**

The workflow `.github/workflows/ci.yml` runs on every push. It has two jobs, `queue-room-tests` and `logger-service-tests`, which run in parallel on `ubuntu-latest` with JDK 21.

## Load test (k6)

The script is `load-test/stress.js`, and the raw output of the run below is in `load-test/results-2026-12-09.txt`.

**Setup.** Everything ran on **one laptop with 8 GB of RAM**: k6, queue-room, logger-service, Redis, Kafka and PostgreSQL. These numbers describe this laptop, not a production system.

**Scenario.** A 90-second ramp: 50, then 100, then 200 virtual users, then back to 0. Each iteration joins with a unique user id (`POST /api/queue/join`) and then checks its position (`GET /api/queue/position/{userId}`).

**Results (run on 2026-12-09):**

| Measure | Result |
|---|---|
| Peak virtual users | 200 |
| Total requests | 36,388 (18,194 joins + 18,194 position checks) |
| Throughput | 402.64 requests per second |
| Response time, average | 18.23 ms |
| Response time, median | 14.54 ms |
| Response time, 95th percentile (p95) | 33.16 ms |
| Response time, slowest | 445.57 ms |
| Failed requests | 0 of 36,388 (0.00%) |
| Thresholds | p95 under 200 ms: passed. Failed requests under 1%: passed. |

**Data check after the run.** I counted the saved events for the test users:

```powershell
docker exec queuegate-postgres psql -U postgres -d waiting_room_db -c "SELECT type, COUNT(*) FROM queue_events WHERE user_id LIKE 'load-stress-%' GROUP BY type;"
```

- `JOINED`: **18,194**, equal to the 18,194 successful join responses. No lost events were observed in this run.
- `ADMITTED`: 510 by the time I counted. The scheduler keeps admitting 5 users every 10 seconds after the test ends, so most of these rows were written after the run.

**What this does not show:**

- It measures joins and position checks only. Admission is deliberately slow (5 users per 10 seconds), so about 18,000 users were still waiting when the run ended. `/api/enter` was not load tested.
- I did not test above 200 virtual users, with more than one queue-room instance, or on production-like hardware.
- It is a single run. Numbers will differ on other machines.

**To repeat it.** Install k6 (see the k6 documentation), then run `k6 run load-test/stress.js` with both apps and the three containers running. After a load test, clear Redis before trying the flow by hand, otherwise your test user waits behind thousands of load-test users (this deletes everything in that Redis, so use it only for local development):

```powershell
docker exec queuegate-redis redis-cli FLUSHALL
```

## Project layout

```
QueueGate/
├── .github/workflows/ci.yml   # CI: tests for both apps
├── docker-compose.yml         # Redis, Kafka, PostgreSQL
├── docs/architecture.svg      # architecture diagram
├── load-test/                 # k6 script and raw results
├── queue-room/                # the waiting room app (port 8080)
└── logger-service/            # reads Kafka events, saves to PostgreSQL (port 8081)
```

## Getting started

**You need:** JDK 21, Docker Desktop, Git. The commands below are for Windows PowerShell. On Mac or Linux use `./mvnw` instead of `.\mvnw`.

Docker Compose starts only the infrastructure (`queuegate-redis`, `queuegate-kafka` and `queuegate-postgres`). The two apps are started with Maven.

```powershell
git clone https://github.com/ManojMT19/Queue-Gate.git
cd Queue-Gate

# 1. Start Redis, Kafka and PostgreSQL
docker compose up -d

# 2. Start queue-room (port 8080)
cd queue-room
.\mvnw spring-boot:run
```

Open a second terminal:

```powershell
# 3. Start logger-service (port 8081)
cd logger-service
.\mvnw spring-boot:run
```

**Try the full flow** in a third terminal. Join, wait for the scheduler (up to 10 seconds), read the pass, and enter:

```powershell
function Get-Pos($u) { try { Invoke-RestMethod "http://localhost:8080/api/queue/position/$u" } catch { [int]$_.Exception.Response.StatusCode } }
function Post-Enter($u,$p) { try { (Invoke-WebRequest -UseBasicParsing -Method Post -Uri "http://localhost:8080/api/enter" -ContentType "application/json" -Body (@{userId=$u;pass=$p} | ConvertTo-Json)).StatusCode } catch { [int]$_.Exception.Response.StatusCode } }

Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/queue/join" -ContentType "application/json" -Body '{"userId":"flow-1"}'
Start-Sleep 12
$r = Get-Pos "flow-1"; $r        # status ADMITTED and a pass
Post-Enter "flow-1" $r.pass      # 200
Post-Enter "flow-1" $r.pass      # 401, a pass works once
```

Then look at the saved history:

```powershell
docker exec queuegate-postgres psql -U postgres -d waiting_room_db -c "SELECT * FROM queue_events;"
```

**Troubleshooting (Windows):** if logger-service fails to connect to PostgreSQL with `invalid value for parameter "TimeZone": "Asia/Calcutta"`, set this in the same terminal before starting it:

```powershell
$env:JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Kolkata"
```

> The database user and password (`postgres`) are for a local, throwaway container only. They are set in `docker-compose.yml` and `logger-service/src/main/resources/application.properties`. Do not reuse them anywhere real.

## Roadmap

| Milestone | Status |
|---|---|
| Waiting line in Redis: join, position, size, input validation | ✅ Done |
| Passes with 5-minute expiry and scheduled admission (5 users every 10 seconds) | ✅ Done |
| Kafka events, and logger-service saving the history to PostgreSQL | ✅ Done |
| Safe admit order: read first, create pass, publish and wait for Kafka's acknowledgement, then remove from the line | ✅ Done |
| Idempotent consumer, retries and dead-letter topics | ✅ Done |
| More tests, JaCoCo coverage reports, Docker Compose cleanup | ✅ Done |
| GitHub Actions CI | ✅ Done |
| k6 load test (up to 200 virtual users on a laptop, see [Load test](#load-test-k6)) and the pass delivery fix | ✅ Done |

**Ideas for later (not started):** a statistics endpoint backed by a Redis cache, an admin API key check, resilience features such as circuit breakers, a lock on the admit step so several instances can run, and push updates instead of polling. Several of these answer the [known limitations](#known-limitations) below.

## Known limitations

I would rather list these than hide them:

- **No authentication.** The user id is the identity. Anyone who knows a user id can read that user's pass from the position check and use it first.
- **Single instance only.** There is no lock on the admit step, so running two copies of queue-room could admit the same user twice.
- **A join event can be lost if Kafka is down.** The user is added to Redis first, and publishing to Kafka happens after. If publishing fails, the error is only logged. This is a known dual-write problem and is documented, not solved.
- **Crash gap.** If queue-room crashes at the wrong moment while admitting, a pass can exist for up to 5 minutes without a matching `user-admitted` event in the history.
- **Polling, not push.** Users have to ask for their position. There is no WebSocket or server-sent events yet.
- **Pass use is not tracked.** There is no "user entered" event, so the system cannot count who actually used their pass, and a user who never uses it still holds an admission slot until it expires. After a successful enter, the position check answers `404`, the same as for a user who never joined.
- **Development-grade infrastructure.** Kafka runs as a single node, and Redis has no persistence set up, so a Redis restart loses the line.
- **At-least-once, not exactly-once.** The design aims for "at least once delivery plus safe duplicates", not exactly-once processing.
- **Load tested only lightly.** One run, up to 200 virtual users, on one laptop, covering joins and position checks only.

## Author

Built by **Manoj M T** as a learning project in event-driven backend engineering.