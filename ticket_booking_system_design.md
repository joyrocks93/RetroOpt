# Distributed Ticket Booking & Flash-Sale Engine

**System Engineering & Architecture Blueprint**  
*A zero-cost local-first microservices architecture built with Spring Boot, Kafka, Redis, and Supabase*

---

## 1. Project Vision & Engineering Scope

This project is a high-concurrency event and transit reservation platform (modeled after BookMyShow and IRCTC) engineered specifically to master distributed systems principles. Unlike standard CRUD applications, flash-sale ticketing exposes systems to extreme traffic spikes where thousands of concurrent users compete for limited seat inventory within milliseconds.

The entire system is designed to be built, executed, and stress-tested **100% locally at zero financial cost** using containerized infrastructure, while supporting seamless one-command schema migration to Supabase Cloud.

> **Core Engineering Objective:** Guarantee zero double-bookings and strict transactional consistency under simulated spikes of 5,000+ concurrent requests while maintaining sub-100ms p95 API latency on read-heavy event catalogs.

---

## 2. High-Level Microservices Architecture

The system is decomposed into four decoupled Spring Boot microservices communicating synchronously via REST at the edge and asynchronously via Apache Kafka across internal domain boundaries:

| Service / Layer | Core Responsibilities | Primary Stack |
| :--- | :--- | :--- |
| **API Gateway** | Single entry point, request routing, Redis-backed Token Bucket rate limiting against scalper bots, and Supabase JWT validation. | Spring Cloud Gateway, Spring Security OAuth2, Redis |
| **Catalog & Search Service** | Serves venues, events, showtimes, and real-time seat availability maps using Cache-Aside with stampede protection. | Spring Web (Virtual Threads), Spring Data JPA, Redis, PostgreSQL |
| **Booking & Inventory Service** | Executes distributed seat locking, manages booking state machines (`INITIATED`, `CONFIRMED`, `EXPIRED`), and enforces idempotency. | Spring Web, Redisson (Redis Locks), PostgreSQL (`@Version`) |
| **Payment & Notification Worker** | Consumes booking events asynchronously, simulates payment settlement, generates QR-code tickets, and dispatches alerts. | Spring Kafka, Apache Kafka (KRaft), Supabase Storage |

---

## 3. Core System Design Concepts & Patterns

### 3.1 Multi-Tier Concurrency Control

Relying solely on database row locks (`SELECT FOR UPDATE`) during flash sales causes connection pool exhaustion and lock contention. This architecture implements a two-layer defense:

* **Layer 1 — Distributed Redis Locks (Redisson):** When a user selects seats, the Booking Service acquires fine-grained distributed locks (keyed by `lock:show:{showId}:seat:{seatId}`) with a strict **10-minute Time-To-Live (TTL)**. Contending requests fail fast without hitting PostgreSQL.
* **Layer 2 — Optimistic Locking Safety Net:** Every seat inventory record in PostgreSQL carries a `@Version` column. Even if a network partition or Redis failover occurs, database-level optimistic concurrency prevents two transactions from committing the same seat.

### 3.2 Event-Driven Choreography Saga

Checkout workflows decouple seat reservation from payment processing to avoid holding HTTP threads open:

1. **Hold & Publish:** Booking Service marks seats as `LOCKED` in PostgreSQL, persists a `PENDING` booking record, and emits a `BookingInitiatedEvent` to Kafka.
2. **Async Settlement:** The Payment Worker consumes the event and processes payment. On success, it emits `PaymentSucceededEvent`, transitioning the booking to `CONFIRMED` and generating a QR ticket in Supabase Storage.
3. **Compensating Transaction:** If payment fails or the 10-minute lock expires, a `PaymentFailedEvent` or expiration listener triggers a compensating action that reverts seat status to `AVAILABLE` and deletes the Redis lock.

### 3.3 Idempotency, Caching & Resilience

* **Idempotency Keys:** Checkout endpoints require a client-generated `Idempotency-Key` header stored in Redis. Retried requests due to mobile network drops return the original cached response rather than creating duplicate bookings or double charges.
* **Cache-Aside & Stampede Protection:** Popular showtime layouts are cached in Redis. Hot keys use randomized TTL jitter and single-flight mutex locks so cache expirations do not trigger thundering-herd database queries.
* **Circuit Breakers & Dead Letter Topics (DLT):** Resilience4j isolates downstream slowdowns, while failed Kafka messages route automatically to `.DLT` topics for inspection and replay.

---

## 4. Database Strategy: Local Docker Supabase to Cloud

PostgreSQL is powered by **Supabase**, bridging local development performance with cloud portability:

* **Local Development (Supabase CLI + Docker):** Running `supabase start` launches a full local Supabase stack (PostgreSQL, Studio UI, Auth, Storage, and Supavisor connection pooler) in Docker. All schema changes are captured as versioned SQL files inside `supabase/migrations/`.
* **Schema Ownership Rule:** Hibernate is configured with `spring.jpa.hibernate.ddl-auto=validate` so Supabase migration files remain the single source of truth for tables, indexes, and constraints.
* **One-Command Cloud Migration:** Once local testing is complete, the entire database schema and storage buckets can be deployed to Supabase Cloud Free Tier using `supabase link` followed by `supabase db push --remote`. When connecting multiple Spring Boot services to Supabase Cloud, services route through Supavisor's pooler port (`6543`) with capped HikariCP pool sizes (`maximum-pool-size=5`).

---

## 5. Complete Technology Stack (Zero-Cost)

| Category | Technology / Tool | Engineering Purpose |
| :--- | :--- | :--- |
| **Language & Runtime** | Java 21+ (Eclipse Temurin OpenJDK) | Enables Project Loom Virtual Threads for high-throughput I/O concurrency |
| **Application Framework** | Spring Boot 3.4+ / 4.x, Spring Cloud Gateway, Spring Security | Microservices foundation, OAuth2 JWT validation, routing, and Resilience4j |
| **Database & BaaS** | Supabase (PostgreSQL 15+, Auth, Storage, CLI) | Relational ACID persistence, JWT identity provider, QR ticket object storage |
| **Distributed Cache & Locks** | Redis 7 + Redisson Client | Distributed seat locks with TTL, token-bucket rate limiting, idempotency store |
| **Event Streaming** | Apache Kafka (KRaft Mode) + Spring Kafka | Zookeeper-free event backbone for Saga choreography and Dead Letter Topics |
| **Observability** | Micrometer, OpenTelemetry, Prometheus, Grafana, Zipkin | End-to-end distributed request tracing, JVM metrics, and latency dashboards |
| **Local Infra & Load Testing** | Docker Desktop, Testcontainers, k6 / Apache JMeter | Containerized local environment, integration tests, and 5,000-user spike tests |

---

## 6. Four-Phase Implementation Roadmap

| Phase | Key Engineering Deliverables | Verification Milestone |
| :--- | :--- | :--- |
| **Phase 1 — Core Domain** | Initialize Supabase local migrations (`venues`, `shows`, `seats`, `bookings`); build core REST APIs with JPA optimistic locking (`@Version`). | Integration tests confirm concurrent database updates throw `OptimisticLockingFailureException`. |
| **Phase 2 — Locking & Cache** | Integrate Redis and Redisson for 10-minute seat holds; implement Cache-Aside for catalog reads and Idempotency-Key request filters. | Repeated checkout calls with the same idempotency key return identical responses without duplicate rows. |
| **Phase 3 — Kafka & Gateway** | Split Payment & Notification worker via Kafka (KRaft); implement Saga rollback on timeout/failure; add Spring Cloud Gateway with Supabase JWT auth. | Simulated payment failure automatically releases locked seats and emits a compensating event. |
| **Phase 4 — Scale & Cloud Push** | Wire Prometheus, Grafana, and Zipkin tracing; run k6 stress tests (5,000 virtual users on 50 seats); push schema via `supabase db push --remote`. | Zero double-bookings recorded in PostgreSQL after stress test; schema live on Supabase Cloud. |

### Local Resource Optimization Note

To run the complete stack smoothly on a standard 16 GB RAM developer workstation, cap each Spring Boot microservice heap at `-Xmx512m`, run Apache Kafka in single-node KRaft mode without Zookeeper, and enable the Prometheus/Grafana observability containers selectively during Phase 4 benchmarking.