# Architecture

## System shape

The backend is one Spring Boot deployable with clearly separated business modules. A React SPA consumes the same REST API and native WebSocket endpoint.

```
React SPA ──HTTPS──> Spring Boot modular monolith ──> PostgreSQL + PostGIS
          └─WSS────> /ws/tracking?token=...         └─> Redis (cache, locks)
```

## Maven and package structure

- `common` — dependency-free shared kernel: `Role`, `GeoPoint`, `ApiResponse`, `PagedResponse`, `BusinessException`, `ErrorCode`.
- `server` — the deployable. Each business module owns `api`, `application`, `domain` and `infrastructure` packages: `identity`, `fleet`, `trips`, `tracking`, `eta`, `passenger`, `planner`, `booking`, `payments`, `notifications`, `feedback`, `analytics`, `audit`, plus `platform` and `shared`.

Dependencies point inward: `api` → `application` → `domain`, while `infrastructure` implements repository ports. Cross-module flow uses application services for synchronous calls and `outbox_event` rows for reliable asynchronous side effects such as notifications.

## Request pipeline

1. REST controller validates DTOs with Bean Validation.
2. Spring Security authenticates and authorizes (JWT and RBAC are added in Phase 2).
3. Application service runs a transaction, enforces ownership (`operator_id` from the principal, never from request parameters) and business rules.
4. JPA repositories read/write PostgreSQL; spatial queries use native SQL against PostGIS geography columns.
5. `ApiExceptionHandler` maps domain errors to consistent HTTP status and JSON envelopes.

## Real-time and background work

Phase 4 adds a native WebSocket endpoint at `/ws/tracking?token=<accessToken>`. `JwtHandshakeInterceptor` validates the query token before the upgrade completes, so the security chain can permit the path while still rejecting anonymous sockets. GPS updates are validated server-side, inserted into `gps_location`, copied to the trip's latest position, then broadcast to connected clients. The handler filters every message by role: operators receive only their own operator's trips, drivers only their own trips, and admins or passengers receive all live trips.

`@Scheduled` workers run stale detection (default 30-second threshold, 10-second sweep) and the opt-in demo simulator. Stale trips keep their last known position but are flagged `STALE`; a fresh fix restores `LIVE`. Demo simulation is explicit, admin-triggered and labelled in data (`source = 'DEMO'`). The frontend reconnects with backoff and also polls `/api/v1/tracking/live` as a fallback.

Phase 5 adds a read-only passenger discovery path. Stop search and ordered stop-pair search run against the existing fleet and trip tables, while route detail combines the ordered `route_stop` sequence, active schedules and live vehicles. ETA is computed by the `eta` module: `RouteGeometry` projects the latest GPS fix onto the route polyline to derive travelled distance, and `DistanceSpeedEtaStrategy` converts the remaining distance to a stop into an arrival time using observed speed or the schedule's average speed. Scheduled stop times are interpolated separately from planned departure/arrival, so the API always exposes both the timetable and the live estimate with a confidence level.

Phase 6 adds transactional booking. `BookingService` locks selected seat rows in sorted order with `PESSIMISTIC_WRITE`, creates a `PENDING_PAYMENT` booking with an expiry, and relies on the `(trip_id, seat_number)` unique constraints as the final double-booking guard. Confirmation flips the seats to `BOOKED` and issues fare-only tickets; a scheduled sweeper expires stale bookings and releases orphaned locks. `TicketSigningService` signs a canonical payload with Ed25519 and `TicketQrCodec` wraps it as `base64url(payload).signature`. Driver verification decodes the QR, verifies the signature, locks the ticket by nonce, checks trip ownership, status and expiry, records a `ticket_validation` row and marks the ticket `USED`. Offline sync replays queued scans with the device timestamp, so a later replay is rejected as already used.

Phase 7 adds payments and notifications. The `payments` module exposes a `PaymentProvider` interface with a default `SandboxPaymentProvider` and an optional `StripePaymentProvider`; the active bean is selected by `PAYMENT_PROVIDER`. Checkout creates or reuses a pending intent for a `PENDING_PAYMENT` booking. `PaymentService` settles success by calling `BookingService.confirm`, records a `refund` when a lock expired before settlement, and treats repeated webhooks as idempotent. The public webhook path is permitted in `SecurityConfig` but still requires a valid HMAC-SHA256 signature over `<timestamp>.<payload>` within a tolerance window; signatures are compared in constant time. The `notifications` module owns the in-app inbox, the scheduled reminder poll that reuses the passenger ETA strategy, and disruption fan-out. `DisruptionService` resolves the operator from the authenticated user, validates trip or route ownership, persists the disruption and notifies confirmed passengers and the assigned driver.

Phase 8 adds planning, analytics and feedback. `JourneyPlannerService` loads active routes, ordered stops and the day's trips, interpolates stop call times from planned departure/arrival by cumulative distance, and builds a `JourneyGraph` that ranks direct and transfer journeys by arrival time within configurable transfer windows. `OccupancyService` blends a fresh driver report, confirmed bookings and same-route historical snapshots into a capped prediction with an explicit basis and level. `FleetAnomalyService` scans in-progress trips on a schedule, projects recent fixes with `TripAnomalyDetector`, upserts `DEVIATION` and `STOPPAGE` alerts, notifies the operator and driver, and auto-resolves cleared alerts. `AnalyticsService` aggregates trips, bookings, payments, refunds, feedback and occupancy for operator summaries and per-route breakdowns. The `feedback` module gates trip ratings on a confirmed booking, prevents duplicates and exposes operator rating summaries, while `LostItemService` scopes reports and status transitions to the owning passenger or operator.

Phase 9 adds hardening and deployment. `RateLimitFilter` applies a fixed-window per-client bucket to `/api/**` after JWT authentication, with a stricter auth bucket, `Retry-After` responses and exemptions for webhooks and preflight. `SecurityConfig` sets frame, content-type, referrer and HSTS headers and disables HTTP Basic and form login. The `prod` profile hides Swagger, suppresses error details and fails startup on placeholder JWT secrets or short bootstrap admin passwords. The backend ships as a multi-stage non-root image with a health check; nginx serves the built SPA and proxies REST, actuator, docs and WebSocket traffic to the API.

## Consistency decisions

- Booking writes run in one transaction with pessimistic locks on seat rows and a database unique constraint `uq_booking_seat_trip_seat` as the final double-booking guard.
- Money is `NUMERIC(10,2)` in the database and `BigDecimal` in Java; floating point is never used for fares.
- Timestamps are `TIMESTAMPTZ` and mapped to `Instant`; the JVM and database both use UTC.
- Soft deletion is used for operational entities that appear in historical trips and tickets.
- Flyway owns the schema; Hibernate validation (`ddl-auto: validate`) fails startup on drift.

## Testing strategy

- Unit tests: `mvn test` (no external services).
- Integration tests: `mvn -Pintegration verify`, Testcontainers with `postgis/postgis:16-3.4`.
- `DatabaseSchemaIT`, `AuthFlowIT`, `FleetFlowIT`, `TrackingFlowIT`, `PassengerFlowIT`, `BookingConcurrencyIT` and `PaymentFlowIT` cover schema, auth/RBAC, fleet isolation, driver/GPS flows, passenger search/ETA, seat booking concurrency and payment/webhook flows.
- `DistanceSpeedEtaStrategyTest` and `TicketSigningServiceTest` cover the ETA strategy and Ed25519 ticket signing without external services.
- `WebhookSignatureTest` covers HMAC signature verification, tampering and timestamp tolerance; `DisruptionServiceTest` covers notification fan-out with mocked repositories.
- `JourneyGraphTest`, `OccupancyServiceTest` and `TripAnomalyDetectorTest` cover transfer planning, occupancy blending and fleet anomaly detection.
- `FeedbackServiceTest`, `LostItemServiceTest` and `RateLimitFilterTest` cover feedback gating, lost-item ownership and rate-limit responses.
- Frontend checks: `npm test` (Vitest and Testing Library), `npm run lint`, `npm run typecheck` and `npm run build`.
- CI runs backend unit tests, PostGIS integration tests, and the frontend lint, typecheck, test and build steps.
