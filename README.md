# Smart Bus Tracking and Transportation Management System

A modular monolithic platform connecting passengers, drivers, bus operators and administrators. Phases 1–9 deliver the buildable backend foundation, the full normalized PostGIS schema, JWT authentication with rotating refresh tokens, RBAC, operator approval, audit logging, operator-scoped fleet and route management, schedule and trip assignment, seat inventory, driver GPS workflows, WebSocket live tracking, stale detection, passenger stop search, route detail with a Leaflet map, distance/speed ETA estimates, pessimistic seat locks, fare-only bookings, Ed25519-signed QR tickets, driver online verification and offline sync, sandbox payments, signed webhooks, notifications, reminders, disruptions, multi-bus journey planning, occupancy prediction, fleet deviation and stoppage alerts, feedback, lost and found, operator analytics, request rate limiting, security hardening, production container images, a live React dashboard, Docker Compose infrastructure, API documentation and CI.

## Phase status

| Phase | Scope | Status |
|---|---|---|
| 1 | Architecture, database, backend setup | Complete |
| 2 | Authentication, users, RBAC | Complete |
| 3 | Buses, routes, stops, schedules | Complete |
| 4 | Driver dashboard, GPS tracking | Complete |
| 5 | Passenger search, maps, ETA | Complete |
| 6 | Booking, seats, QR tickets | Complete |
| 7 | Payments, notifications | Complete |
| 8 | Journey planning, analytics, advanced features | Complete |
| 9 | Testing, hardening, deployment | Complete |

Full roadmap: [docs/development-roadmap.md](docs/development-roadmap.md).

## Prerequisites

- JDK 21 (the Maven wrapper builds with `release=21`)
- Docker and Docker Compose (for PostgreSQL/PostGIS and Redis)
- Node.js 22+ (React/TypeScript dashboard)

No global Maven installation is required; use `./mvnw`.

## Quick start

```bash
cp .env.example .env
# set JWT_SECRET and BOOTSTRAP_ADMIN_PASSWORD in .env
docker compose up -d
./mvnw verify
java -jar server/target/smartbus-server-0.1.0-SNAPSHOT.jar
```

The service listens on `http://localhost:8080`:

- Health: `GET /actuator/health`
- Platform metadata: `GET /api/v1/platform/info`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Register: `POST /api/v1/auth/register`
- Login: `POST /api/v1/auth/login`
- Refresh: `POST /api/v1/auth/refresh`
- Current user: `GET /api/v1/auth/me`
- Operator approval: `GET/POST /api/v1/admin/operators/**` (admin only)
- Fleet CRUD: `GET/POST/PUT/DELETE /api/v1/operator/buses`, `/stops`, `/routes`, `/schedules`
- Drivers: `GET/POST /api/v1/operator/drivers`
- Trips: `GET/POST /api/v1/operator/trips`, `POST /api/v1/operator/trips/{id}/cancel`
- Trip seats: `GET /api/v1/operator/trips/{id}/seats`
- Driver profile: `GET /api/v1/driver/profile`
- Driver trips: `GET /api/v1/driver/trips`
- Driver trip lifecycle: `POST /api/v1/driver/trips/{id}/start`, `/complete`
- Driver GPS: `POST /api/v1/driver/trips/{id}/location`, `GET /api/v1/driver/trips/{id}/locations`
- Live tracking: `GET /api/v1/tracking/live`
- Live WebSocket: `ws://localhost:8080/ws/tracking?token=<accessToken>`
- Demo tracking fixture: `POST /api/v1/admin/demo/tracking` (admin only)
- Passenger stops: `GET /api/v1/passenger/stops?query=`
- Passenger search: `GET /api/v1/passenger/search?originStopId=&destinationStopId=&date=`
- Passenger route detail: `GET /api/v1/passenger/routes/{id}`
- Passenger trip ETA: `GET /api/v1/passenger/trips/{id}/eta?destinationStopId=`
- Passenger trip seats: `GET /api/v1/passenger/trips/{id}/seats`
- Passenger bookings: `GET/POST /api/v1/passenger/bookings`, `GET /api/v1/passenger/bookings/{id}`
- Booking lifecycle: `POST /api/v1/passenger/bookings/{id}/confirm`, `POST /api/v1/passenger/bookings/{id}/cancel?reason=`
- Driver ticket verification: `POST /api/v1/driver/tickets/verify`, `POST /api/v1/driver/tickets/verify/offline-sync`
- Ticket public key: `GET /api/v1/driver/tickets/public-key`
- Passenger checkout: `POST /api/v1/passenger/bookings/{id}/checkout`, `GET /api/v1/passenger/bookings/{id}/payment`
- Sandbox settlement: `POST /api/v1/passenger/payments/{id}/sandbox-confirm?outcome=SUCCEEDED`
- Passenger refund: `POST /api/v1/passenger/bookings/{id}/refund?reason=`
- Payment webhook: `POST /api/v1/payments/webhook/{provider}` with `X-Payment-Signature`
- Notifications: `GET /api/v1/notifications`, `GET /unread-count`, `PATCH /{id}/read`, `PATCH /read-all`
- Reminders: `GET/POST /api/v1/passenger/reminders`, `POST /api/v1/passenger/reminders/{id}/cancel`
- Disruptions: `GET /api/v1/passenger/disruptions`; operator `GET/POST /api/v1/operator/disruptions`, `POST /{id}/resolve`
- Journey planner: `GET /api/v1/passenger/journeys?originStopId=&destinationStopId=&date=&maxTransfers=`
- Occupancy: `GET /api/v1/passenger/trips/{id}/occupancy`; driver `POST /api/v1/driver/trips/{id}/occupancy`
- Trip alerts: `GET /api/v1/passenger/trips/{id}/alerts`; operator `GET /api/v1/operator/alerts`, `POST /{id}/resolve`
- Analytics: `GET /api/v1/operator/analytics/summary`, `GET /api/v1/operator/analytics/routes`
- Feedback: `GET/POST /api/v1/passenger/feedback`; operator `GET /api/v1/operator/feedback`, `GET /feedback/summary`
- Lost and found: `GET/POST /api/v1/passenger/lost-items`, `POST /{id}/close`; operator `GET /api/v1/operator/lost-items`, `POST /{id}/status`

Rate limiting applies to `/api/**` and returns `429` with `Retry-After` when a client exceeds `RATE_LIMIT_REQUESTS` within `RATE_LIMIT_WINDOW_SECONDS`; auth endpoints use the stricter `RATE_LIMIT_AUTH_REQUESTS` bucket.

Stop infrastructure with `docker compose down` (add `-v` to delete volumes).

### Ticket signing keys

Set `BOOKING_TICKET_PRIVATE_KEY` (base64 PKCS#8) and `BOOKING_TICKET_PUBLIC_KEY` (base64 X.509) in production. When both are absent the server generates an ephemeral Ed25519 keypair at startup and logs a warning, so tickets stop verifying after a restart. `BOOKING_SEAT_LOCK_SECONDS`, `BOOKING_LOCK_SWEEP_MS` and `BOOKING_TICKET_VALIDITY_HOURS` tune lock expiry, sweeper cadence and ticket lifetime.

### Payments and webhooks

`PAYMENT_PROVIDER` defaults to `SANDBOX`, which needs no external account: checkout creates an `sbx_...` intent and the passenger panel settles it through the sandbox-confirm endpoint. Set `PAYMENT_PROVIDER=STRIPE` with `STRIPE_API_KEY` and `STRIPE_WEBHOOK_SECRET` for Stripe test mode. Sandbox webhooks use HMAC-SHA256 over `<timestamp>.<body>` in `X-Payment-Signature` (`t=...,v1=...`), validated within `PAYMENTS_WEBHOOK_TOLERANCE_SECONDS`; the shared secret is `PAYMENTS_SANDBOX_WEBHOOK_SECRET`. `NOTIFICATIONS_REMINDER_POLL_MS` controls how often active reminders re-check live ETA.

## Frontend dashboard

A React/TypeScript console reads the live backend through a Vite proxy, so it shows real health and platform data without mock data. Phase 2 adds sign-in, registration, role-restricted panels and operator approval. Phase 3 adds operator fleet tabs for buses, stops, routes, drivers, schedules, trips and generated seat inventory. Phase 4 adds a driver dashboard with browser geolocation, a WebSocket-backed live fleet panel, stale GPS flags and an admin demo-tracking fixture. Phase 5 adds a passenger search panel with ordered stop-pair search, scheduled-versus-estimated times, route detail and a Leaflet map showing stops and live vehicles. Phase 6 adds seat selection, booking confirmation and cancellable fare-only tickets with QR rendering for passengers, plus online ticket verification and a persistent offline sync queue for drivers. Phase 7 adds sandbox/Stripe-test checkout, signed and idempotent webhooks, passenger refunds, an in-app notification inbox, arrival reminders and operator-reported service disruptions with passenger and driver fan-out. Phase 8 adds a multi-bus journey planner with load and alert inspection, passenger feedback and lost-and-found reporting, operator analytics, fleet alert resolution and driver occupancy reporting.

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5273`. Set `VITE_BACKEND_URL` if the backend is not on `http://localhost:18080`. Use `npm run test`, `npm run build`, `npm run typecheck` and `npm run lint` before committing frontend changes.

## Build and test

```bash
./mvnw verify                       # compile + unit tests
./mvnw -Pintegration verify         # adds Testcontainers PostGIS tests (requires Docker)
cd frontend && npm test             # Vitest component and API-client tests
```

Unit tests cover the shared kernel, controllers, the distance/speed ETA strategy, Ed25519 ticket signing/QR round-trips, webhook signatures, disruption fan-out, occupancy prediction, anomaly detection, journey-graph planning, feedback and lost-and-found services and rate limiting. `DatabaseSchemaIT` verifies migrations, unique email and generated geography columns. `AuthFlowIT` verifies registration, login, JWT access, RBAC, operator approval, refresh rotation and family-wide revocation on token reuse. `FleetFlowIT` verifies operator-scoped fleet, stop, route, driver, schedule and trip flows, generated seat inventory and cross-operator isolation. `TrackingFlowIT` verifies driver trip lifecycle, GPS ingest, stale detection, role-scoped live queries and demo fixture seeding. `PassengerFlowIT` verifies ordered stop search, route detail, seat availability and ETA estimates that differ from scheduled times once a vehicle is live. `BookingConcurrencyIT` verifies that exactly one concurrent booking wins a seat, that confirmation issues signed tickets and that a driver can verify a ticket once.

## Production deployment

```bash
cp .env.example .env
# set strong DB_PASSWORD and JWT_SECRET in .env
docker compose -f docker-compose.prod.yml up --build -d
```

This builds a non-root backend image and an nginx frontend image, runs PostgreSQL/PostGIS and Redis with health checks, and publishes the app on `FRONTEND_PORT` (default `8088`). The `prod` Spring profile hides Swagger, suppresses stack traces, limits actuator exposure and refuses to start with placeholder secrets. See [docs/environment.md](docs/environment.md#production-deployment).

## Repository layout

```
pom.xml                 Maven parent (Java 21, Spring Boot 3.5)
common/                 Shared kernel: roles, GeoPoint, API envelope, errors
server/                 Single Spring Boot deployable, business modules as packages
frontend/               React/TypeScript dashboard with live backend proxy
Dockerfile              Multi-stage backend image
docker-compose.yml      PostgreSQL + PostGIS and Redis for local development
docker-compose.prod.yml Production stack: backend, nginx frontend, PostGIS, Redis
docs/                   Architecture, schema, environment and roadmap documentation
```

Backend module boundaries and package layout are described in [docs/architecture.md](docs/architecture.md). The relational model is described in [docs/database-schema.md](docs/database-schema.md). Configuration is documented in [docs/environment.md](docs/environment.md).

## Design principles

- PostgreSQL is the source of truth; Redis is only a cache and short-lived lock store.
- Cross-module calls go through application services or a transactional outbox; no microservices.
- Foreign-key associations are stored as UUID columns in JPA entities and enforced in the database, keeping entities simple and queries explicit.
- PostGIS geography columns are database-generated from `latitude`/`longitude`, so the Java layer needs no geometry library for basic persistence.
- No secrets or card data are stored in source control; production secrets come from environment variables.
