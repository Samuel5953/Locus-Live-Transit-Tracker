package com.smartbus.server.trips.infrastructure;

import com.smartbus.server.trips.domain.SeatInventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SeatInventoryRepository extends JpaRepository<SeatInventory, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SeatInventory s where s.tripId = :tripId and s.seatNumber = :seatNumber")
    Optional<SeatInventory> lockByTripIdAndSeatNumber(@Param("tripId") UUID tripId, @Param("seatNumber") String seatNumber);

    @Query("select s from SeatInventory s where s.tripId = :tripId order by length(s.seatNumber), s.seatNumber")
    List<SeatInventory> findAllByTripIdOrderBySeatNumber(@Param("tripId") UUID tripId);

    long countByTripId(UUID tripId);

    long countByTripIdAndStatus(UUID tripId, String status);

    List<SeatInventory> findAllByStatusAndLockedUntilBefore(String status, Instant cutoff);
}
