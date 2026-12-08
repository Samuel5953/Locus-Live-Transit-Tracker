package com.smartbus.server.booking.infrastructure;

import com.smartbus.server.booking.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByBookingId(UUID bookingId);

    Optional<Payment> findByProviderIntentId(String providerIntentId);

    List<Payment> findAllByBookingIdIn(Collection<UUID> bookingIds);
}
