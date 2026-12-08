package com.smartbus.server.booking.infrastructure;

import com.smartbus.server.booking.domain.Refund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface RefundRepository extends JpaRepository<Refund, UUID> {

    List<Refund> findAllByBookingIdOrderByCreatedAtDesc(UUID bookingId);

    List<Refund> findAllByPaymentIdOrderByCreatedAtDesc(UUID paymentId);

    List<Refund> findAllByBookingIdIn(Collection<UUID> bookingIds);
}
