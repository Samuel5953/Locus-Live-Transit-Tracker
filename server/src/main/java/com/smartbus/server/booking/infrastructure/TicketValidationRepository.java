package com.smartbus.server.booking.infrastructure;

import com.smartbus.server.booking.domain.TicketValidation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface TicketValidationRepository extends JpaRepository<TicketValidation, UUID> {

    List<TicketValidation> findAllByTicketIdOrderByVerifiedAtDesc(UUID ticketId);
}
