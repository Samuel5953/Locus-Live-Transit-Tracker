CREATE TABLE driver_leave_request (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES driver(id) ON DELETE CASCADE,
    operator_id UUID NOT NULL REFERENCES bus_operator(id) ON DELETE CASCADE,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    reason TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    operator_note VARCHAR(500),
    reviewed_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_driver_leave_dates CHECK (end_date >= start_date)
);
CREATE INDEX ix_driver_leave_driver ON driver_leave_request (driver_id, created_at DESC);
CREATE INDEX ix_driver_leave_operator ON driver_leave_request (operator_id, status, created_at DESC);

CREATE TABLE driver_grievance (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES driver(id) ON DELETE CASCADE,
    operator_id UUID NOT NULL REFERENCES bus_operator(id) ON DELETE CASCADE,
    trip_id UUID NOT NULL REFERENCES trip(id) ON DELETE CASCADE,
    category VARCHAR(40) NOT NULL CHECK (category IN ('SCHEDULE_ISSUE', 'VEHICLE_CONDITION', 'ROUTE_HAZARD', 'PASSENGER_ISSUE', 'OTHER')),
    subject VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'IN_REVIEW', 'RESOLVED')),
    resolution_note VARCHAR(500),
    resolved_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_driver_grievance_driver ON driver_grievance (driver_id, created_at DESC);
CREATE INDEX ix_driver_grievance_operator ON driver_grievance (operator_id, status, created_at DESC);
