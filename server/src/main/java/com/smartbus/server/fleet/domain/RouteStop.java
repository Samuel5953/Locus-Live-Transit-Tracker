package com.smartbus.server.fleet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "route_stop")
public class RouteStop {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "route_id", nullable = false)
    private UUID routeId;

    @Column(name = "stop_id", nullable = false)
    private UUID stopId;

    @Column(name = "stop_sequence", nullable = false)
    private int stopSequence;

    @Column(name = "distance_from_origin_km", nullable = false, precision = 10, scale = 3)
    private BigDecimal distanceFromOriginKm = BigDecimal.ZERO;

    @Column(name = "dwell_seconds", nullable = false)
    private int dwellSeconds = 30;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getRouteId() { return routeId; }
    public void setRouteId(UUID routeId) { this.routeId = routeId; }
    public UUID getStopId() { return stopId; }
    public void setStopId(UUID stopId) { this.stopId = stopId; }
    public int getStopSequence() { return stopSequence; }
    public void setStopSequence(int stopSequence) { this.stopSequence = stopSequence; }
    public BigDecimal getDistanceFromOriginKm() { return distanceFromOriginKm; }
    public void setDistanceFromOriginKm(BigDecimal distanceFromOriginKm) { this.distanceFromOriginKm = distanceFromOriginKm; }
    public int getDwellSeconds() { return dwellSeconds; }
    public void setDwellSeconds(int dwellSeconds) { this.dwellSeconds = dwellSeconds; }
}
