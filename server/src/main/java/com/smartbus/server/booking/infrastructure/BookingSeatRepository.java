package com.smartbus.server.booking.infrastructure;

import com.smartbus.server.booking.domain.BookingSeat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface BookingSeatRepository extends JpaRepository<BookingSeat, UUID> {

    boolean existsByTripIdAndSeatNumber(UUID tripId, String seatNumber);

    List<BookingSeat> findAllByBookingId(UUID bookingId);
}
