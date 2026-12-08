CREATE TABLE trip_alert (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID NOT NULL REFERENCES trip(id) ON DELETE CASCADE,
    operator_id UUID NOT NULL REFERENCES bus_operator(id),
    type VARCHAR(20) NOT NULL CHECK (type IN ('DEVIATION', 'STOPPAGE')),
    severity VARCHAR(10) NOT NULL DEFAULT 'MEDIUM' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    status VARCHAR(15) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'RESOLVED')),
    detail TEXT,
    detected_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ
);

CREATE INDEX ix_trip_alert_operator_status ON trip_alert (operator_id, status);
CREATE INDEX ix_trip_alert_trip_type_status ON trip_alert (trip_id, type, status);
CREATE UNIQUE INDEX ux_trip_alert_open ON trip_alert (trip_id, type) WHERE status = 'OPEN';
