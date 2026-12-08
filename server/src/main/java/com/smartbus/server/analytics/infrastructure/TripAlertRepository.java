package com.smartbus.server.analytics.infrastructure;

import com.smartbus.server.analytics.domain.TripAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TripAlertRepository extends JpaRepository<TripAlert, UUID> {

    List<TripAlert> findAllByOperatorIdOrderByDetectedAtDesc(UUID operatorId);

    List<TripAlert> findAllByOperatorIdAndStatusOrderByDetectedAtDesc(UUID operatorId, String status);

    Optional<TripAlert> findByIdAndOperatorId(UUID id, UUID operatorId);

    Optional<TripAlert> findByTripIdAndTypeAndStatus(UUID tripId, String type, String status);

    List<TripAlert> findAllByTripIdAndStatusOrderByDetectedAtDesc(UUID tripId, String status);

    List<TripAlert> findAllByStatusAndLastSeenAtBefore(String status, Instant cutoff);
}
