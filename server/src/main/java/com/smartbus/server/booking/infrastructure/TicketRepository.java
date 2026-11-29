package com.smartbus.server.booking.infrastructure;

import com.smartbus.server.booking.domain.Ticket;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    Optional<Ticket> findByQrNonce(String qrNonce);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.qrNonce = :qrNonce")
    Optional<Ticket> lockByQrNonce(@Param("qrNonce") String qrNonce);

    List<Ticket> findAllByBookingId(UUID bookingId);

    List<Ticket> findAllByTripIdAndStatus(UUID tripId, String status);
}
