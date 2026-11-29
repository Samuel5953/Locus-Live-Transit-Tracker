package com.smartbus.server.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "passenger_profile")
public class PassengerProfile {

    @Id
    @Column(name = "user_id")
    private UUID id;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "emergency_contact", length = 20)
    private String emergencyContact;

    @Column(name = "home_latitude", precision = 10, scale = 7)
    private java.math.BigDecimal homeLatitude;

    @Column(name = "home_longitude", precision = 10, scale = 7)
    private java.math.BigDecimal homeLongitude;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public String getEmergencyContact() { return emergencyContact; }
    public void setEmergencyContact(String emergencyContact) { this.emergencyContact = emergencyContact; }
    public java.math.BigDecimal getHomeLatitude() { return homeLatitude; }
    public void setHomeLatitude(java.math.BigDecimal homeLatitude) { this.homeLatitude = homeLatitude; }
    public java.math.BigDecimal getHomeLongitude() { return homeLongitude; }
    public void setHomeLongitude(java.math.BigDecimal homeLongitude) { this.homeLongitude = homeLongitude; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
