package com.smartbus.server.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    @Column(name = "passenger_name", nullable = false, length = 150)
    private String passengerName;

    @Column(name = "seat_number", length = 120)
    private String seatNumber;

    @Column(name = "boarding_stop_id", nullable = false)
    private UUID boardingStopId;

    @Column(name = "alighting_stop_id", nullable = false)
    private UUID alightingStopId;

    @Column(name = "qr_nonce", nullable = false, unique = true, length = 80)
    private String qrNonce;

    @Column(nullable = false, columnDefinition = "text")
    private String signature;

    @Column(nullable = false, length = 15)
    private String status = "VALID";

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getBookingId() { return bookingId; }
    public void setBookingId(UUID bookingId) { this.bookingId = bookingId; }
    public UUID getTripId() { return tripId; }
    public void setTripId(UUID tripId) { this.tripId = tripId; }
    public String getPassengerName() { return passengerName; }
    public void setPassengerName(String passengerName) { this.passengerName = passengerName; }
    public String getSeatNumber() { return seatNumber; }
    public void setSeatNumber(String seatNumber) { this.seatNumber = seatNumber; }
    public UUID getBoardingStopId() { return boardingStopId; }
    public void setBoardingStopId(UUID boardingStopId) { this.boardingStopId = boardingStopId; }
    public UUID getAlightingStopId() { return alightingStopId; }
    public void setAlightingStopId(UUID alightingStopId) { this.alightingStopId = alightingStopId; }
    public String getQrNonce() { return qrNonce; }
    public void setQrNonce(String qrNonce) { this.qrNonce = qrNonce; }
    public String getSignature() { return signature; }
    public void setSignature(String signature) { this.signature = signature; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getIssuedAt() { return issuedAt; }
    public void setIssuedAt(Instant issuedAt) { this.issuedAt = issuedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getUsedAt() { return usedAt; }
    public void setUsedAt(Instant usedAt) { this.usedAt = usedAt; }
}
