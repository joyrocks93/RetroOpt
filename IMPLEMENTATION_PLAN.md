# Distributed Ticket Booking & Flash-Sale Engine — Phased Implementation Plan

This document outlines the 4-phase build plan, architecture constraints, verification gates, and Phase 1 repository structure for the local-first distributed ticketing system (`d:\RetroOpt`).

---

## Global Technical Constraints

- **Runtime & Framework:** Java 21 bytecode target (running on local JDK 25 LTS), Virtual Threads enabled (`spring.threads.virtual.enabled=true`), Spring Boot 3.5.x / 4.x, Maven multi-module with Maven Wrapper (`mvnw` / `mvnw.cmd`).
- **Database & Auth (Supabase CLI):**
  - Local Docker Supabase (`supabase start`) owns PostgreSQL, Auth (JWT), and Storage (QR tickets).
  - **Schema Ownership:** All tables, indexes, and constraints live in `supabase/migrations/`. Every Spring Boot service runs `spring.jpa.hibernate.ddl-auto=validate` so Hibernate never drifts from `supabase db diff` or `supabase db push --remote`.
  - **Supavisor Readiness:** HikariCP `maximum-pool-size=5` per service.
- **Infrastructure (`docker-compose.yml`):**
  - Redis 7 (`redis:7-alpine`)
  - Apache Kafka in **KRaft mode** (`apache/kafka`, no Zookeeper)
  - Optional `observability` profile (Prometheus, Grafana, Zipkin) kept disabled until Phase 4.
- **Memory Cap:** All run scripts/configs enforce `-Xmx512m` per Spring Boot microservice.

---

## Phase 1 — Foundation, Schema & Core Domain

### Deliverables
1. **Maven Multi-Module Skeleton + Wrapper:**
   - Root `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`.
   - Modules: `common-events`, `catalog-service`, `booking-service`, plus skeletons for `api-gateway` and `payment-notification-worker`.
2. **Infrastructure (`docker-compose.yml`):**
   - Redis 7 + Apache Kafka (KRaft) + commented/profiled `observability` services (`profiles: ["observability"]`).
3. **Supabase Migrations & Seed (`supabase/`):**
   - `supabase/config.toml`
   - `supabase/migrations/20261203000001_initial_schema.sql`:
     - `venues`, `events`, `shows`, `seats`, `bookings`, `booking_seats`
     - `version` (`BIGINT`) columns for JPA `@Version` optimistic locking
     - Unique & partial constraints preventing active double-allocation of a seat
     - Covering indexes for catalog/seat-map queries
     - `tickets` Supabase Storage bucket creation
   - `supabase/seed.sql`: realistic sample venues, events, shows, and a 50-seat flash-sale show for load testing.
4. **Core Services:**
   - `catalog-service`: Read REST endpoints (`GET /api/v1/events`, `GET /api/v1/shows/{showId}`, `GET /api/v1/shows/{showId}/seats`).
   - `booking-service`: `POST /api/v1/bookings` and `GET /api/v1/bookings/{bookingId}` implementing JPA `@Version` optimistic locking on seat holds.
5. **Run Scripts & `README.md`:** Initial startup instructions and `-Xmx512m` run helpers.

### Phase 1 Verification Gate
- `./mvnw clean verify` compiles all modules cleanly.
- Integration test (`BookingOptimisticLockingIT`) against PostgreSQL proves concurrent updates to the same seat trigger `OptimisticLockingFailureException` and only 1 succeeds.

---

## Phase 2 — Caching, Distributed Locks & Idempotency

### Deliverables
1. **`catalog-service` Cache-Aside & Stampede Protection:**
   - Redis caching for show metadata and seat availability maps.
   - **Randomized TTL jitter** to avoid synchronized cache expiration.
   - **Single-flight / mutex lock** on cache misses to prevent thundering-herd DB spikes.
   - Cache invalidation/eviction hooks when seat state mutates.
2. **`booking-service` Layer-1 Distributed Locks (Redisson):**
   - Fine-grained lock per seat: `lock:show:{showId}:seat:{seatId}` with a strict **10-minute TTL**.
   - Deterministic sorted lock acquisition order for multi-seat bookings to prevent deadlocks.
   - Fail-fast conflict (`409 Conflict`) when a seat is already locked, avoiding Postgres connection exhaustion.
3. **`booking-service` Idempotency Key Filter:**
   - Servlet filter inspecting `Idempotency-Key` header on `POST /api/v1/bookings` backed by Redis.
   - Stores in-flight marker (`PENDING`) and final serialized HTTP response + request hash; detects payload mismatches (`409`/`422`) and replays identical responses on network retries.

### Phase 2 Verification Gate
- Integration tests using Testcontainers (Postgres + Redis) prove:
  1. Concurrent requests competing for overlapping seats produce **zero double-bookings**.
  2. Retrying `POST /api/v1/bookings` with the same `Idempotency-Key` returns the exact original response without creating duplicate DB rows.

---

## Phase 3 — Event-Driven Choreography Saga & API Gateway

### Deliverables
1. **`common-events` Contracts:**
   - `BookingInitiatedEvent`, `PaymentSucceededEvent`, `PaymentFailedEvent`, `BookingExpiredEvent`.
   - Shared `ApiError` and event envelope metadata (`eventId`, `occurredAt`, `correlationId`).
2. **Kafka KRaft Topics & Dead Letter Topics (DLT):**
   - Topics: `booking.initiated`, `payment.succeeded`, `payment.failed`, `booking.expired` + `.DLT` counterparts.
   - Spring Kafka retry + DLT recovery configuration.
3. **Choreography Saga (`booking-service` <-> `payment-notification-worker`):**
   - `booking-service` locks seats (`LOCKED`), persists `PENDING` booking, publishes `BookingInitiatedEvent`, and listens for payment outcomes:
     - `PaymentSucceededEvent` -> marks booking `CONFIRMED` and seats `BOOKED`.
     - `PaymentFailedEvent` / `BookingExpiredEvent` -> compensating rollback reverting seats to `AVAILABLE`, marking booking `FAILED`/`EXPIRED`, and releasing Redis locks.
   - Expiration sweeper for abandoned 10-minute holds.
   - `payment-notification-worker`: simulates async payment (configurable failure rate & delay flags), generates a PNG **QR code** ticket (ZXing), uploads it to the local **Supabase Storage** `tickets` bucket, and dispatches notification logs.
4. **`api-gateway` (Spring Cloud Gateway):**
   - Routes traffic to `catalog-service` and `booking-service`.
   - **Redis Token Bucket Rate Limiter** (`RequestRateLimiter`) protecting flash-sale booking endpoints.
   - **OAuth2 Resource Server JWT Validation** compatible with local Supabase Auth JWTs.

### Phase 3 Verification Gate
- End-to-end integration tests verify:
  1. Happy path: Gateway (JWT) -> `booking-service` -> Kafka -> `payment-notification-worker` -> `CONFIRMED` + QR uploaded to Supabase Storage.
  2. Compensation path: Simulated payment failure triggers `PaymentFailedEvent` -> seats revert to `AVAILABLE` and Redis locks clear.

---

## Phase 4 — Resilience, Observability & Flash-Sale Load Testing

### Deliverables
1. **Resilience4j Fault Isolation:**
   - Circuit breakers, retries, and time limiters around Redis/Supabase Storage/downstream calls with clean fallback responses.
2. **Observability Stack (`docker compose --profile observability up -d`):**
   - Micrometer + OpenTelemetry tracing exported to **Zipkin**.
   - Actuator `/actuator/prometheus` scraped by **Prometheus** with pre-provisioned **Grafana** dashboards (`docker/observability/`).
3. **k6 Flash-Sale Stress Test (`load-tests/flash-sale.js`):**
   - Simulates 1,000–5,000 virtual users competing for 50 seats through `api-gateway` (including Supabase JWTs, unique `Idempotency-Key`s, and intentional retry bursts).
   - Post-test verification script asserting **zero double-bookings** in Postgres.
4. **Final Documentation (`README.md`):**
   - Complete local setup (`supabase start`, `docker compose up -d`, `-Xmx512m` service launch commands, k6 run commands, and Supabase Cloud push instructions).

### Phase 4 Verification Gate
- Full stack handles k6 spike test with zero double-bookings in PostgreSQL and end-to-end traces visible in Zipkin/Grafana.

---

## Proposed Repository Folder Structure (Phase 1)

```text
d:\RetroOpt\
├── .mvn/
│   └── wrapper/
│       └── maven-wrapper.properties
├── mvnw
├── mvnw.cmd
├── pom.xml                                  # Parent POM (Java 21, Spring Boot, modules)
├── docker-compose.yml                       # Redis 7 + Kafka KRaft + observability profile
├── IMPLEMENTATION_PLAN.md                   # This phased plan
├── README.md                                # Local setup & run instructions
├── ticket_booking_system_design.md          # System architecture blueprint
│
├── supabase/
│   ├── config.toml                          # Local Supabase CLI config
│   ├── migrations/
│   │   └── 20261203000001_initial_schema.sql # venues, events, shows, seats, bookings, booking_seats
│   └── seed.sql                             # Sample catalog + 50-seat flash-sale show
│
├── common-events/
│   ├── pom.xml
│   └── src/main/java/com/retroopt/ticketing/common/
│       ├── api/                             # Shared ApiError & response wrappers
│       └── event/                           # Event DTOs (scaffolded for Phase 3)
│
├── catalog-service/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/retroopt/ticketing/catalog/
│       │   │   ├── CatalogServiceApplication.java
│       │   │   ├── controller/              # Event/Show/Seat read APIs
│       │   │   ├── domain/                  # JPA entities (ddl-auto=validate)
│       │   │   ├── repository/
│       │   │   └── service/
│       │   └── resources/
│       │       └── application.yml          # Virtual threads, Hikari max-pool=5, ddl-auto=validate
│       └── test/java/com/retroopt/ticketing/catalog/
│
├── booking-service/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/retroopt/ticketing/booking/
│       │   │   ├── BookingServiceApplication.java
│       │   │   ├── controller/              # POST /api/v1/bookings, GET /api/v1/bookings/{id}
│       │   │   ├── domain/                  # Seat (@Version), Booking, BookingSeat
│       │   │   ├── repository/
│       │   │   └── service/                 # Transactional optimistic-lock booking service
│       │   └── resources/
│       │       └── application.yml          # Virtual threads, Hikari max-pool=5, ddl-auto=validate
│       └── test/java/com/retroopt/ticketing/booking/
│           └── BookingOptimisticLockingIT.java
│
├── api-gateway/                             # Module skeleton in Phase 1 (wired in Phase 3)
│   └── pom.xml
│
└── payment-notification-worker/             # Module skeleton in Phase 1 (wired in Phase 3)
    └── pom.xml
```
