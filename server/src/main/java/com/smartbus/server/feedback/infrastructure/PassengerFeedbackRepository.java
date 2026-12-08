package com.smartbus.server.feedback.infrastructure;

import com.smartbus.server.feedback.domain.PassengerFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface PassengerFeedbackRepository extends JpaRepository<PassengerFeedback, UUID> {

    List<PassengerFeedback> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    List<PassengerFeedback> findAllByTripIdInOrderByCreatedAtDesc(Collection<UUID> tripIds);

    boolean existsByUserIdAndTripId(UUID userId, UUID tripId);
}
