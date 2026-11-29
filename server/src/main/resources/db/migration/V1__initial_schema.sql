CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE app_user (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(320) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone VARCHAR(20),
    role VARCHAR(20) NOT NULL CHECK (role IN ('PASSENGER', 'DRIVER', 'OPERATOR', 'ADMIN')),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE')),
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    failed_login_attempts INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_app_user_email ON app_user (lower(email));
CREATE INDEX ix_app_user_role_status ON app_user (role, status);

CREATE TABLE refresh_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    replaced_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_refresh_token_user ON refresh_token (user_id);

CREATE TABLE passenger_profile (
    user_id UUID PRIMARY KEY REFERENCES app_user(id) ON DELETE CASCADE,
    date_of_birth DATE,
    emergency_contact VARCHAR(20),
    home_latitude NUMERIC(10, 7),
    home_longitude NUMERIC(10, 7),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE bus_operator (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES app_user(id),
    company_name VARCHAR(200) NOT NULL,
    registration_number VARCHAR(80) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'VERIFIED', 'REJECTED', 'SUSPENDED')),
    verified_at TIMESTAMPTZ,
    verified_by UUID REFERENCES app_user(id),
    rejection_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_bus_operator_status ON bus_operator (status);

CREATE TABLE driver (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES app_user(id),
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    license_number VARCHAR(80) NOT NULL UNIQUE,
    joining_date DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_driver_operator ON driver (operator_id);

CREATE TABLE audit_log (
    id BIGSERIAL PRIMARY KEY,
    user_id UUID REFERENCES app_user(id),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(80),
    entity_id UUID,
    metadata JSONB,
    ip_address VARCHAR(45),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_log_user_created ON audit_log (user_id, created_at DESC);

CREATE TABLE bus_stop (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    code VARCHAR(40) NOT NULL,
    name VARCHAR(200) NOT NULL,
    address VARCHAR(300),
    latitude NUMERIC(10, 7) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude NUMERIC(10, 7) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    location GEOGRAPHY(Point, 4326) GENERATED ALWAYS AS
        (ST_SetSRID(ST_MakePoint(longitude::double precision, latitude::double precision), 4326)::geography) STORED,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_bus_stop_code UNIQUE (operator_id, code)
);
CREATE INDEX ix_bus_stop_location ON bus_stop USING GIST (location);
CREATE INDEX ix_bus_stop_operator ON bus_stop (operator_id);

CREATE TABLE route (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    code VARCHAR(40) NOT NULL,
    name VARCHAR(200) NOT NULL,
    origin_stop_id UUID NOT NULL REFERENCES bus_stop(id),
    destination_stop_id UUID NOT NULL REFERENCES bus_stop(id),
    distance_km NUMERIC(10, 3) NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_route_code UNIQUE (operator_id, code),
    CONSTRAINT ck_route_stops_differ CHECK (origin_stop_id <> destination_stop_id)
);
CREATE INDEX ix_route_operator ON route (operator_id);

CREATE TABLE route_stop (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id UUID NOT NULL REFERENCES route(id) ON DELETE CASCADE,
    stop_id UUID NOT NULL REFERENCES bus_stop(id),
    stop_sequence INTEGER NOT NULL CHECK (stop_sequence > 0),
    distance_from_origin_km NUMERIC(10, 3) NOT NULL DEFAULT 0,
    dwell_seconds INTEGER NOT NULL DEFAULT 30 CHECK (dwell_seconds >= 0),
    CONSTRAINT uq_route_stop_sequence UNIQUE (route_id, stop_sequence),
    CONSTRAINT uq_route_stop_stop UNIQUE (route_id, stop_id)
);
CREATE INDEX ix_route_stop_route ON route_stop (route_id, stop_sequence);

CREATE TABLE bus (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    registration_number VARCHAR(40) NOT NULL UNIQUE,
    model VARCHAR(120),
    bus_type VARCHAR(30) NOT NULL CHECK (bus_type IN ('AC_SEATER', 'NON_AC_SEATER', 'AC_SLEEPER', 'NON_AC_SLEEPER')),
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    has_reserved_seats BOOLEAN NOT NULL DEFAULT FALSE,
    gps_device_id VARCHAR(80) UNIQUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_bus_operator ON bus (operator_id);

CREATE TABLE schedule (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    route_id UUID NOT NULL REFERENCES route(id),
    bus_id UUID NOT NULL REFERENCES bus(id),
    departure_time TIME NOT NULL,
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes > 0),
    days_of_week INTEGER[] NOT NULL DEFAULT '{0,1,2,3,4,5,6}',
    fare_amount NUMERIC(10, 2) NOT NULL CHECK (fare_amount >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    seat_layout_code VARCHAR(40),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_schedule_route ON schedule (route_id, departure_time);
CREATE INDEX ix_schedule_operator ON schedule (operator_id);

CREATE TABLE trip (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    schedule_id UUID REFERENCES schedule(id),
    route_id UUID NOT NULL REFERENCES route(id),
    bus_id UUID NOT NULL REFERENCES bus(id),
    driver_id UUID REFERENCES driver(id),
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    service_date DATE NOT NULL,
    planned_departure TIMESTAMPTZ NOT NULL,
    planned_arrival TIMESTAMPTZ NOT NULL,
    actual_departure TIMESTAMPTZ,
    actual_arrival TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED'
        CHECK (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    current_latitude NUMERIC(10, 7),
    current_longitude NUMERIC(10, 7),
    last_location_at TIMESTAMPTZ,
    gps_status VARCHAR(20) NOT NULL DEFAULT 'NO_SIGNAL'
        CHECK (gps_status IN ('NO_SIGNAL', 'LIVE', 'STALE', 'DEMO')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_trip_operator_date ON trip (operator_id, service_date DESC);
CREATE INDEX ix_trip_status_departure ON trip (status, planned_departure);
CREATE INDEX ix_trip_driver_status ON trip (driver_id, status);
CREATE UNIQUE INDEX uq_trip_schedule_date ON trip (schedule_id, service_date) WHERE schedule_id IS NOT NULL;

CREATE TABLE gps_location (
    id BIGSERIAL PRIMARY KEY,
    trip_id UUID NOT NULL REFERENCES trip(id) ON DELETE CASCADE,
    latitude NUMERIC(10, 7) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude NUMERIC(10, 7) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    speed_kmh NUMERIC(6, 2) NOT NULL DEFAULT 0 CHECK (speed_kmh >= 0),
    heading_deg NUMERIC(6, 2),
    accuracy_m NUMERIC(8, 2),
    recorded_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    source VARCHAR(10) NOT NULL DEFAULT 'DEVICE' CHECK (source IN ('DEVICE', 'DEMO', 'MANUAL')),
    location GEOGRAPHY(Point, 4326) GENERATED ALWAYS AS
        (ST_SetSRID(ST_MakePoint(longitude::double precision, latitude::double precision), 4326)::geography) STORED
);
CREATE INDEX ix_gps_location_trip_time ON gps_location (trip_id, recorded_at DESC);
CREATE INDEX ix_gps_location_geo ON gps_location USING GIST (location);

CREATE TABLE seat_inventory (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID NOT NULL REFERENCES trip(id) ON DELETE CASCADE,
    seat_number VARCHAR(10) NOT NULL,
    seat_type VARCHAR(20) NOT NULL DEFAULT 'SEATER',
    status VARCHAR(15) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (status IN ('AVAILABLE', 'BLOCKED', 'BOOKED')),
    locked_until TIMESTAMPTZ,
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_seat_inventory_trip_seat UNIQUE (trip_id, seat_number)
);

CREATE TABLE booking (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference VARCHAR(30) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES app_user(id),
    trip_id UUID NOT NULL REFERENCES trip(id),
    boarding_stop_id UUID NOT NULL REFERENCES bus_stop(id),
    alighting_stop_id UUID NOT NULL REFERENCES bus_stop(id),
    passenger_count INTEGER NOT NULL CHECK (passenger_count > 0),
    fare_amount NUMERIC(10, 2) NOT NULL CHECK (fare_amount >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT'
        CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED', 'REFUNDED', 'EXPIRED')),
    version INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    cancellation_reason VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_booking_user_created ON booking (user_id, created_at DESC);
CREATE INDEX ix_booking_trip_status ON booking (trip_id, status);

CREATE TABLE booking_seat (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES booking(id) ON DELETE CASCADE,
    trip_id UUID NOT NULL REFERENCES trip(id),
    seat_number VARCHAR(10) NOT NULL,
    fare_amount NUMERIC(10, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_booking_seat_trip_seat UNIQUE (trip_id, seat_number)
);

CREATE TABLE payment (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL UNIQUE REFERENCES booking(id),
    provider VARCHAR(20) NOT NULL CHECK (provider IN ('SANDBOX', 'STRIPE')),
    provider_intent_id VARCHAR(120) NOT NULL UNIQUE,
    amount NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    failure_reason VARCHAR(300),
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE refund (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID NOT NULL REFERENCES payment(id),
    booking_id UUID NOT NULL REFERENCES booking(id),
    amount NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    provider_refund_id VARCHAR(120) UNIQUE,
    reason VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ
);

CREATE TABLE ticket (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES booking(id),
    trip_id UUID NOT NULL REFERENCES trip(id),
    passenger_name VARCHAR(150) NOT NULL,
    seat_number VARCHAR(10),
    boarding_stop_id UUID NOT NULL REFERENCES bus_stop(id),
    alighting_stop_id UUID NOT NULL REFERENCES bus_stop(id),
    qr_nonce VARCHAR(80) NOT NULL UNIQUE,
    signature TEXT NOT NULL,
    status VARCHAR(15) NOT NULL DEFAULT 'VALID'
        CHECK (status IN ('VALID', 'USED', 'CANCELLED', 'EXPIRED')),
    issued_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ
);
CREATE INDEX ix_ticket_trip_status ON ticket (trip_id, status);

CREATE TABLE ticket_validation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES ticket(id),
    trip_id UUID NOT NULL REFERENCES trip(id),
    driver_id UUID REFERENCES driver(id),
    verified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    verification_mode VARCHAR(10) NOT NULL CHECK (verification_mode IN ('ONLINE', 'OFFLINE')),
    device_id VARCHAR(120),
    synced_at TIMESTAMPTZ,
    result VARCHAR(10) NOT NULL CHECK (result IN ('ACCEPTED', 'REJECTED'))
);
CREATE INDEX ix_ticket_validation_ticket ON ticket_validation (ticket_id);

CREATE TABLE notification (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    trip_id UUID REFERENCES trip(id),
    type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    data JSONB,
    channel VARCHAR(20) NOT NULL DEFAULT 'IN_APP' CHECK (channel IN ('IN_APP', 'PUSH', 'EMAIL')),
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_notification_user_created ON notification (user_id, created_at DESC);

CREATE TABLE passenger_feedback (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id),
    trip_id UUID REFERENCES trip(id),
    bus_id UUID REFERENCES bus(id),
    rating INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_feedback_trip ON passenger_feedback (trip_id);

CREATE TABLE service_disruption (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    trip_id UUID REFERENCES trip(id),
    route_id UUID REFERENCES route(id),
    type VARCHAR(40) NOT NULL CHECK (type IN ('DELAY', 'BREAKDOWN', 'ROUTE_CHANGE', 'SKIPPED_STOP', 'CANCELLATION')),
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    description TEXT,
    reported_by UUID REFERENCES app_user(id),
    starts_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ends_at TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_disruption_operator_active ON service_disruption (operator_id, active);

CREATE TABLE lost_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES app_user(id),
    stop_id UUID REFERENCES bus_stop(id),
    trip_id UUID REFERENCES trip(id),
    item_name VARCHAR(150) NOT NULL,
    description TEXT,
    contact_phone VARCHAR(20),
    status VARCHAR(20) NOT NULL DEFAULT 'REPORTED'
        CHECK (status IN ('REPORTED', 'FOUND', 'CLAIMED', 'CLOSED')),
    reported_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ
);

CREATE TABLE occupancy_record (
    id BIGSERIAL PRIMARY KEY,
    trip_id UUID NOT NULL REFERENCES trip(id) ON DELETE CASCADE,
    reported_by UUID REFERENCES app_user(id),
    passenger_count INTEGER NOT NULL CHECK (passenger_count >= 0),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    source VARCHAR(10) NOT NULL DEFAULT 'DRIVER' CHECK (source IN ('DRIVER', 'ESTIMATED'))
);
CREATE INDEX ix_occupancy_trip_time ON occupancy_record (trip_id, recorded_at DESC);

CREATE TABLE favourite_route (
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    route_id UUID NOT NULL REFERENCES route(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, route_id)
);

CREATE TABLE favourite_bus (
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    bus_id UUID NOT NULL REFERENCES bus(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, bus_id)
);

CREATE TABLE reminder (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    trip_id UUID NOT NULL REFERENCES trip(id),
    stop_id UUID NOT NULL REFERENCES bus_stop(id),
    minutes_before INTEGER NOT NULL CHECK (minutes_before > 0),
    status VARCHAR(15) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'TRIGGERED', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_reminder_trip_status ON reminder (trip_id, status);

CREATE TABLE outbox_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type VARCHAR(80) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(120) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(15) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PROCESSED', 'FAILED')),
    attempts INTEGER NOT NULL DEFAULT 0,
    available_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ
);
CREATE INDEX ix_outbox_pending ON outbox_event (status, available_at);
