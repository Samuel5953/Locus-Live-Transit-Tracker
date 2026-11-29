package com.smartbus.server.notifications.infrastructure;

import com.smartbus.server.notifications.domain.Reminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReminderRepository extends JpaRepository<Reminder, UUID> {

    List<Reminder> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    List<Reminder> findAllByStatus(String status);

    Optional<Reminder> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByUserIdAndTripIdAndStopIdAndStatus(UUID userId, UUID tripId, UUID stopId, String status);
}
