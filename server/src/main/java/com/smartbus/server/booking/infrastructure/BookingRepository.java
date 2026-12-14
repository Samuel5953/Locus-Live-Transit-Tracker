package com.smartbus.server.booking.infrastructure;

import com.smartbus.server.booking.domain.Booking;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByReference(String reference);

    Optional<Booking> findByIdAndUserId(UUID id, UUID userId);

    List<Booking> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    List<Booking> findAllByTripIdAndStatus(UUID tripId, String status);

    boolean existsByUserIdAndTripIdAndStatus(UUID userId, UUID tripId, String status);

    List<Booking> findAllByTripIdIn(Collection<UUID> tripIds);

    List<Booking> findAllByStatusAndExpiresAtBefore(String status, Instant cutoff);

    @Query("select b.userId, count(b) from Booking b where b.userId in :userIds group by b.userId")
    List<Object[]> countBookingsByUserIds(@Param("userIds") Collection<UUID> userIds);
}
