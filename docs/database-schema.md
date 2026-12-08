# Database Schema

Migration `V1__initial_schema.sql` creates the complete Phase 1 model. Flyway is authoritative; Hibernate only validates it.

## Core entities

| Table | Purpose |
|---|---|
| `app_user` | Accounts for all four roles with BCrypt hash, status and lockout fields |
| `refresh_token` | Hashed rotating refresh tokens with revocation chain |
| `passenger_profile`, `driver`, `bus_operator` | Role-specific profiles; operator starts `PENDING` |
| `audit_log`, `outbox_event` | Audit trail and reliable event delivery |
| `bus_stop` | Stop with coordinates and generated `geography(Point,4326)` column |
| `route`, `route_stop` | Ordered stop sequence with cumulative distance and dwell time |
| `bus`, `schedule` | Fleet, service templates, departure time, days, fare and layout |
| `trip` | Concrete service instance: bus, driver, date, planned/actual times, GPS status |
| `gps_location` | Append-only GPS history with device timestamp and server receive time |
| `seat_inventory`, `booking`, `booking_seat` | Seat state, reservations and the unique trip/seat guard |
| `payment`, `refund`, `ticket`, `ticket_validation` | Provider references, signed QR tickets, online/offline verification |
| `notification`, `passenger_feedback`, `service_disruption`, `lost_item`, `occupancy_record` | Passenger-facing and operational events |
| `trip_alert` | Open/resolved fleet deviation and stoppage alerts per trip (added in `V3__phase8_trip_alerts.sql`) |
| `favourite_route`, `favourite_bus`, `reminder` | Passenger preferences and stop reminders |

## Relationships

- One `app_user` has at most one role profile; `bus_operator` owns buses, routes, stops and schedules.
- A `route` has many ordered `route_stop` rows; each references one `bus_stop`.
- A `schedule` generates many `trip` rows; a trip references one bus, one route and optionally one driver.
- A `trip` emits many `gps_location` and `occupancy_record` rows and accepts many `booking` rows.
- A `booking` owns seats, one payment, tickets and optionally one refund.
- Users receive notifications and create feedback, reports, favourites and reminders.

## Constraints and indexes

- Unique: lowercased email, refresh token hash, stop code per operator, route code per operator, route stop sequence and stop per route, registration number, seat per trip in both inventory and bookings, booking reference, provider intent/refund IDs, ticket nonce, one trip per schedule and service date.
- PostGIS GIST indexes on `bus_stop.location` and `gps_location.location`.
- B-tree indexes for operator scoping, trip status/departure, user booking history, notifications, GPS history and pending outbox events.
- Check constraints restrict role, status, rating, coordinate ranges, capacity and non-negative money.

## Spatial design

`latitude`/`longitude` are ordinary `NUMERIC(10,7)` columns mapped directly by JPA. PostgreSQL generates the geography column:

```sql
ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography
```

This keeps Java persistence simple while allowing native PostGIS queries for nearby stops, route deviation, remaining distance and ETA. The generated expression is immutable, so migrations and inserts need no triggers. Phase 5 computes ETA in Java from the cumulative `route_stop.distance_from_origin_km` values and the latest `gps_location` fix; the geography columns remain available for future native spatial queries.

## Booking and ticket flow

A booking starts as `PENDING_PAYMENT` with an `expires_at` lock window. Selected `seat_inventory` rows move to `BLOCKED` with `locked_until` set; confirmation moves them to `BOOKED` and clears the lock, while cancellation or expiry returns them to `AVAILABLE`. The `booking_seat` rows and their `(trip_id, seat_number)` unique constraint are the durable double-booking guard alongside the row locks taken in the transaction.

Each confirmed ticket stores a unique `qr_nonce`, a canonical payload and an Ed25519 `signature` over `ticketId|bookingId|tripId|seatNumber|boardingStopId|alightingStopId|qrNonce|issuedAtEpochSecond|expiresAtEpochSecond`. `ticket_validation` records every online or offline scan with the verification mode, device, verification timestamp, sync timestamp and result, so a ticket marked `USED` can never be accepted again.

## Evolution rules

- New behaviour adds a new `Vn__*.sql` migration; existing migrations are never edited after release.
- GPS history may be range-partitioned by `recorded_at` when volume requires it; this will be a later additive migration.
- Account deletion is a status change, not a row delete, unless required for privacy erasure.
