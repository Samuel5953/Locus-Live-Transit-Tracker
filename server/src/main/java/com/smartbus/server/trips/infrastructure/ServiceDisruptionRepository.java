package com.smartbus.server.trips.infrastructure;

import com.smartbus.server.trips.domain.ServiceDisruption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ServiceDisruptionRepository extends JpaRepository<ServiceDisruption, UUID> {

    List<ServiceDisruption> findAllByOperatorIdOrderByCreatedAtDesc(UUID operatorId);

    List<ServiceDisruption> findAllByActiveTrueOrderByCreatedAtDesc();

    List<ServiceDisruption> findAllByActiveTrueAndRouteIdOrderByCreatedAtDesc(UUID routeId);

    List<ServiceDisruption> findAllByActiveTrueAndTripIdOrderByCreatedAtDesc(UUID tripId);

    Optional<ServiceDisruption> findByIdAndOperatorId(UUID id, UUID operatorId);
}
