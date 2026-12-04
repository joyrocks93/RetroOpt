# RetroOpt — Distributed Ticket Booking & Flash-Sale Engine

A local-first, zero-cost microservices architecture for high-concurrency event & transit reservations (BookMyShow / IRCTC style), built with **Java 21+ (Virtual Threads)**, **Spring Boot 3.5**, **Apache Kafka (KRaft)**, **Redis**, and **Supabase (Local Docker)**.

> **Local-First Supabase Guarantee:** `supabase/config.toml` is configured with an isolated `project_id = "retroopt-ticketing"` and **no remote project link**. Everything runs inside local Docker containers until you manually create a Supabase Cloud project and push `supabase/migrations/`.

---

## Architecture Modules (Maven Multi-Module)

| Module | Port | Phase Status | Responsibility |
| :--- | :---: | :---: | :--- |
| `common-events` | — | Phase 1 (Active) | Shared `ApiError`, status enums, Kafka Saga event contracts |
| `catalog-service` | `8081` | Phase 1 (Active) | Events, Venues, Shows, Seat Map read APIs (`ddl-auto=validate`) |
| `booking-service` | `8082` | Phase 1 (Active) | Seat holds & bookings with JPA `@Version` + DB unique index safety net |
| `api-gateway` | `8080` | Phase 3 (Skeleton) | Spring Cloud Gateway, Redis Token Bucket rate limiter, Supabase JWT auth |
| `payment-notification-worker` | `8083` | Phase 3 (Skeleton) | Async payment simulation, QR ticket generation, Supabase Storage upload |

---

## Quick Start (Local Docker — Zero Cost)

### 1. Start Local Supabase (Docker Postgres, Supavisor, Auth, Storage, Studio)
```powershell
supabase start
```
- **Local Postgres:** `localhost:54322` (`postgres` / `postgres`)
- **Supavisor Pooler:** `localhost:54329` (use with `maximum-pool-size=5`)
- **Supabase Studio:** `http://127.0.0.1:54323`

To verify or reset local migrations + seed data:
```powershell
supabase db reset
```

### 2. Start Redis & Apache Kafka (KRaft Mode, No Zookeeper)
```powershell
docker compose up -d
```
*(Observability services — Prometheus, Grafana, Zipkin — are behind `--profile observability` and stay off until Phase 4.)*

### 3. Build & Verify All Modules + Integration Tests
```powershell
.\mvnw.cmd clean verify
```

### 4. Run Services Locally (`-Xmx512m` RAM Cap)
First install the parent POM and shared `common-events` library to your local Maven repo (`~/.m2`):
```powershell
.\mvnw.cmd -N install
.\mvnw.cmd -pl common-events install -DskipTests
```

Then start each service in its own terminal:
```powershell
.\mvnw.cmd -pl catalog-service spring-boot:run "-Dspring-boot.run.jvmArguments=-Xmx512m"
.\mvnw.cmd -pl booking-service spring-boot:run "-Dspring-boot.run.jvmArguments=-Xmx512m"
```

### 5. Open the Interactive Web Frontend
Once both services are running, open **`http://localhost:8081/`** in your browser to browse events/shows, click seats on the 50-seat flash-sale grid, reserve seats, and test concurrency conflicts across multiple tabs.

### 6. Smoke Test Phase 1 Endpoints (CLI)
```powershell
# List active events
curl.exe http://localhost:8081/api/v1/events

# Inspect seeded 50-seat Flash-Sale show seat map
curl.exe http://localhost:8081/api/v1/shows/33333333-3333-3333-3333-333333333301/seats

# Create a PENDING booking (replace <SEAT_UUID> from the seat map output)
curl.exe -X POST http://localhost:8082/api/v1/bookings `
  -H "Content-Type: application/json" `
  -d '{"userId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa","showId":"33333333-3333-3333-3333-333333333301","seatIds":["<SEAT_UUID>"]}'
```

---

## Future Manual Cloud Migration (Optional)
When you are ready to deploy the schema to your own Supabase Cloud project:
1. Create a new project in the Supabase Dashboard.
2. Link and push only the versioned migrations:
   ```powershell
   supabase link --project-ref <your-project-ref>
   supabase db push --remote
   ```
3. Point `DB_URL` to your Supabase Supavisor transaction pooler (`port 6543`) — HikariCP is already capped at `maximum-pool-size=5`.
