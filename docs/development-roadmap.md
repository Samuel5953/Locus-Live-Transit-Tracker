# Development Roadmap

| Phase | Scope | Depends on | Exit criteria |
|---|---|---|---|
| 1 | Architecture, PostGIS schema, Maven modules, security skeleton, OpenAPI, Compose, CI | none | Build succeeds, Flyway migrates a real PostGIS database, tests pass |
| 2 | JWT access/refresh rotation, BCrypt registration/login, RBAC, operator approval, audit | 1 | Cross-role access returns 403; refresh rotation and revocation tested |
| 3 | Bus, operator, driver, stop, route sequence, schedule, fare, seat inventory, trip assignment | 2 | CRUD tests pass; operator isolation verified |
| 4 | Driver dashboard, browser geolocation, GPS ingest, WebSocket broadcast, stale detection, demo profile | 3 | Multiple tracked buses render; stale GPS flagged |
| 5 | Passenger search, Leaflet map, route detail, distance/speed ETA strategy | 4 | Estimates distinct from scheduled times; ETA unit tests pass |
| 6 | Booking transactions, seat locks, fare-only tickets, Ed25519 QR, driver verification and offline sync | 3, 5 | Concurrency test permits exactly one winner for one seat |
| 7 | Sandbox/Stripe test payments, webhooks, notifications, reminders, disruptions | 6 | Webhook signature and notification fan-out tested |
| 8 | Multi-bus journey graph, deviation and stoppage detection, occupancy prediction, feedback, lost and found, analytics | 4–7 | Transfer planner and deviation detector tested |
| 9 | Rate limiting, security hardening, full test suite, deployment profile, final docs | all | `mvn verify`, frontend tests, lint and typecheck pass |

## Phase 1 deliverables

- Maven parent with `common` and `server` modules, Java 21, Spring Boot 3.5.16.
- Complete Flyway `V1` schema with PostGIS geography columns and indexes.
- JPA entities and Spring Data repositories for identity, fleet, trips, booking and notifications.
- Global exception handling, security chain, BCrypt bean, OpenAPI configuration and platform info endpoint.
- Docker Compose for PostgreSQL/PostGIS and Redis, `.env.example`, GitHub Actions CI.
- Architecture, schema, environment and roadmap documentation.
- React/TypeScript operations console backed by live health and platform-info responses.

## Phase 1 verification evidence

- `./mvnw verify` runs unit tests without external services.
- `./mvnw -Pintegration verify` runs `DatabaseSchemaIT` against `postgis/postgis:16-3.4`, verifying migration, unique-email constraint and generated geography points.
- Verified locally: `GET /actuator/health` returns `UP`, `/api/v1/platform/info` returns metadata, Swagger UI and OpenAPI JSON return 200, and protected routes return 403 without a token.
- Verified locally: PostGIS generated point columns return `POINT(77.209 28.6139)` with zero distance to the source coordinate.

## Phase 2 deliverables

- BCrypt registration and login, JWT access tokens and opaque rotating refresh tokens stored as SHA-256 hashes.
- Method-level RBAC for passenger, operator and admin routes, plus operator approval workflow.
- Audit events for registration, login, token refresh, token reuse, logout and operator decisions.
- Optional administrator bootstrap from `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD`.
- Frontend sign-in, registration, role panels and operator approval queue.

## Phase 2 verification evidence

- `AuthFlowIT` runs against a real PostGIS Testcontainer and verifies cross-role 403 responses.
- Refresh rotation issues a new token, and replaying the spent token revokes every token in the family.
- Logout revokes the refresh-token family.
- Operator login is rejected until an administrator approves the operator record.

## Phase 3 deliverables

- Operator-scoped CRUD for buses, stops, routes with ordered route stops, schedules and trips.
- Driver accounts are created under the operator with hashed passwords and driver records.
- Schedule fares, currencies, operating days and active flags are validated and persisted.
- Trip creation derives planned departure/arrival, validates schedule day and bus availability, and generates seat inventory from the assigned bus capacity.
- Trip seat listing and cancellation are available to the owning operator.
- Operator isolation is enforced in every query and foreign-key lookup, not only in the UI.
- Frontend fleet tabs for buses, stops, routes, drivers, schedules, trips and seat inventory.

## Phase 3 verification evidence

- `FleetFlowIT` runs against a real PostGIS Testcontainer.
- The happy path creates a bus, two stops, a route, a driver, a schedule and a trip, then verifies seat count and seat numbers.
- Cross-operator reads, updates and foreign-stop references return 404.
- Verified live: an approved operator created a bus, stops, route, driver, schedule and trip; the generated trip exposed six seats starting at seat `1`.

## Phase 4 deliverables

- Driver profile and trip list APIs, plus start and complete transitions that are scoped to the authenticated driver.
- GPS ingest endpoint for in-progress trips; every fix is appended to `gps_location`, copied to the trip's latest position and marked `LIVE`.
- Raw WebSocket endpoint at `/ws/tracking?token=...` with JWT handshake validation and role-scoped fan-out: operators see their own fleet, drivers see their own trips, admins and passengers see all live trips.
- Live tracking query and 30-second stale detection scheduled worker; stale trips remain visible but are flagged.
- Admin-only demo fixture that creates a verified operator, driver, three trips, two live streams and one stale trip, with `source = 'DEMO'` on generated fixes.
- Frontend driver dashboard with browser geolocation sharing and a live fleet panel with schematic map, WebSocket reconnect and polling fallback.

## Phase 4 verification evidence

- `TrackingFlowIT` runs against a real PostGIS Testcontainer.
- The happy path starts a driver trip, ingests a GPS fix, reads the latest position, completes the trip and verifies that further ingest is rejected.
- Stale detection flags an old fix without deleting the trip.
- Cross-driver and cross-operator live queries return only the caller's permitted trips.
- Demo seeding produces two live trips and one stale trip with labelled demo sources.
- Verified live: driver trip started, browser GPS accepted, live list updated, and WebSocket updates reached the tracking panel.


## Phase 5 deliverables

- Passenger stop search across operators by stop name or code.
- Ordered stop-pair trip search for a service date, including route, operator, bus, fare, seat availability and scheduled times.
- Route detail with ordered stops, active schedules and current live vehicles.
- `EtaStrategy` abstraction with a `DistanceSpeedEtaStrategy` that projects the latest GPS fix onto the route, prefers observed speed, falls back to the schedule's average speed and reports a confidence level.
- Scheduled stop times are interpolated from planned departure/arrival by cumulative route distance, keeping estimates distinct from the timetable.
- Passenger panel with Leaflet map, scheduled-versus-estimated comparison and route detail.

## Phase 5 verification evidence

- `DistanceSpeedEtaStrategyTest` covers route projection, observed-speed estimates, fallback speed, off-route confidence, capped speed and targets behind the vehicle.
- `PassengerFlowIT` is defined against a real PostGIS Testcontainer and verifies ordered stop search, route detail, seat availability and ETA values that differ from scheduled times for a live trip.
- Verified locally: `./mvnw verify`, `npm run typecheck`, `npm run lint` and `npm run build` pass.

## Phase 6 deliverables

- Booking creation with sorted pessimistic seat locks, `PENDING_PAYMENT` expiry and automatic lock release.
- Confirmation marks seats `BOOKED` and issues one fare-only ticket per passenger; cancellation releases seats and invalidates unused tickets.
- Reserved buses require one unique seat per passenger; unreserved buses issue general-seating tickets with no seat number.
- Ed25519 ticket signing over a canonical payload (`ticketId`, `bookingId`, `tripId`, seat, stops, nonce, issued/expiry seconds) and a base64url QR codec.
- Driver online verification checks the signature, ticket record, trip assignment, status and expiry, records a `ticket_validation` row and marks the ticket `USED`.
- Driver offline sync replays queued scans, records the device timestamp and keeps the queue in browser storage until it succeeds.
- Scheduled sweeper expires stale `PENDING_PAYMENT` bookings and releases orphaned `BLOCKED` seats.
- Passenger panel seat picker, booking lifecycle and QR ticket display; driver panel verification form and offline queue.
- Configurable `booking.seat-lock-seconds`, `booking.lock-sweep-ms`, `booking.ticket.validity-hours` and optional base64 Ed25519 keypair.

## Phase 6 verification evidence

- `TicketSigningServiceTest` covers sign/verify, QR encode/decode round-trips and malformed payload rejection.
- `BookingConcurrencyIT` races two bookings for the same seat and asserts exactly one `201` and one `SEAT_UNAVAILABLE` response, then confirms a booking, verifies the signed QR once and rejects the replay.
- Verified locally: `./mvnw verify` (including the new signing tests), `npm run typecheck`, `npm run lint` and `npm run build` pass. The Testcontainers suites remain compile-verified because Docker is unavailable in this environment.

## Phase 7 deliverables

- Pluggable `PaymentProvider` abstraction with a `SANDBOX` provider (default) and a `STRIPE` test-mode provider selected by `PAYMENT_PROVIDER`.
- Passenger checkout creates or reuses a pending payment intent for a `PENDING_PAYMENT` booking; sandbox confirmation settles it without a real gateway.
- HMAC-SHA256 webhook signatures with timestamp tolerance, constant-time comparison and multiple `v1` signatures; the public webhook endpoint verifies the signature before parsing.
- Payment success confirms the booking and issues QR tickets; a lock that expired before settlement is auto-refunded and the passenger is notified. Webhook replays are idempotent.
- Passenger refunds create a `refund` row, mark the payment `REFUNDED`, cancel the booking and release seats.
- In-app notification inbox with unread counts, per-item read and mark-all-read.
- Arrival reminders poll live ETA on a schedule, notify the passenger once the configured lead time is reached and stop polling triggered or cancelled reminders.
- Operator service disruptions for a trip or a whole route, with severity and type; active disruptions fan out to confirmed passengers and the assigned driver, and can be resolved.
- Frontend sandbox payment button, notification inbox, arrival reminder form and disruption banner for passengers; disruption reporting and resolution tab for operators.

## Phase 7 verification evidence

- `WebhookSignatureTest` covers valid signatures, tampered payloads, wrong secrets, stale timestamps, multiple signature versions and malformed headers.
- `DisruptionServiceTest` verifies that creating a trip disruption notifies both a confirmed passenger and the assigned driver and records an audit event.
- `PaymentFlowIT` is defined against a real PostGIS Testcontainer: sandbox checkout confirms a booking, repeated confirmation is idempotent, refunds cancel the booking, and signed webhooks settle payments while bad signatures return `400`.
- Verified locally: `./mvnw verify` (including the new payment and disruption tests), `npm run typecheck`, `npm run lint` and `npm run build` pass. The Testcontainers suites remain compile-verified because Docker is unavailable in this environment.

## Phase 8 deliverables

- Multi-bus journey graph that plans direct and single-transfer journeys across operators, honouring minimum and maximum transfer windows and ranking options by arrival time.
- Passenger journey planner exposing origin, destination, date and transfer limit with per-leg route, operator, bus, fare, seats and estimated departure/arrival times.
- Occupancy prediction that blends fresh driver passenger reports, confirmed bookings and historical same-route occupancies, caps at seat capacity and reports basis, sample size and confidence level.
- Driver occupancy reporting and passenger-facing occupancy lookup for a trip.
- Scheduled fleet anomaly detection over live GPS: consecutive off-route fixes raise a `DEVIATION` alert and sustained low-speed fixes within a radius raise a `STOPPAGE` alert; alerts fan out to the operator and driver and auto-resolve when cleared.
- Operator alert inbox with status filtering, resolve action and passenger trip-alert lookup.
- Trip feedback: passengers with a confirmed booking rate a trip once; operators list feedback and see average rating and rating distribution.
- Lost and found: passengers report items linked to a trip or stop, close their own reports; operators list trip-linked reports and mark them `FOUND`, `CLAIMED` or `CLOSED`.
- Operator analytics summary and per-route breakdown covering trips, bookings, passengers, gross/refunded/net revenue, average rating, average occupancy and on-time rate.
- Flyway `V3` migration for `trip_alert` with open-alert uniqueness, plus the occupancy record repository and cross-trip bulk lookups used by analytics.
- Frontend journey planner with load and alert inspection, passenger feedback and lost-and-found panel, operator insights tabs, and driver occupancy reporting.

## Phase 8 verification evidence

- `OccupancyServiceTest` covers fresh observed counts, historical blending and capacity capping; `TripAnomalyDetectorTest` covers deviation and stoppage detection; `JourneyGraphTest` covers direct journeys, transfers, invalid connection windows and ordering.
- `FeedbackServiceTest` verifies confirmed-booking gating, duplicate prevention, bus derivation and operator rating summaries; `LostItemServiceTest` verifies reporting, passenger closure and operator-scoped status transitions.
- Verified locally: `./mvnw verify`, `npm run typecheck`, `npm run lint` and `npm run build` pass. The Testcontainers suites remain compile-verified because Docker is unavailable in this environment.

## Phase 9 deliverables

- In-memory request rate limiter for `/api/**` with separate, stricter buckets for login, registration and refresh, `Retry-After` responses and exemptions for webhook callbacks and preflight requests.
- Security hardening: explicit frame, content-type, referrer and HSTS headers; stripped error details and stack traces; reduced actuator exposure; a `prod` profile that hides Swagger and refuses placeholder JWT secrets or short bootstrap admin passwords.
- Multi-stage, non-root backend Docker image with a health check, and an nginx frontend image that proxies API, actuator, docs and WebSocket traffic.
- `docker-compose.prod.yml` production stack with PostGIS/Redis health checks and database-gated startup.
- Backend rate-limit unit tests and a Vitest/Testing Library frontend test suite, plus separate backend and frontend CI workflows.
- Final documentation for configuration, production deployment and the completed roadmap.

## Phase 9 verification evidence

- `RateLimitFilterTest` verifies per-client windows, separate auth limits, the `429`/`Retry-After` response and disabled/exempt paths.
- Frontend Vitest tests verify token storage behaviour and render the journey planner against a mocked API.
- Verified locally: `./mvnw verify` (unit tests), `npm test`, `npm run typecheck`, `npm run lint` and `npm run build` pass. The Testcontainers suites remain compile-verified because Docker is unavailable in this environment.
