package com.smartbus.server.booking.infrastructure;

import com.smartbus.server.booking.domain.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByReference(String reference);

    Optional<Booking> findByIdAndUserId(UUID id, UUID userId);

    List<Booking> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    List<Booking> findAllByTripIdAndStatus(UUID tripId, String status);

    boolean existsByUserIdAndTripIdAndStatus(UUID userId, UUID tripId, String status);

    List<Booking> findAllByTripIdIn(Collection<UUID> tripIds);

    List<Booking> findAllByStatusAndExpiresAtBefore(String status, Instant cutoff);
}
