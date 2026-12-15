package com.smartbus.server.tracking.infrastructure;

import com.smartbus.server.tracking.domain.DriverGrievance;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DriverGrievanceRepository extends JpaRepository<DriverGrievance, UUID> {

    List<DriverGrievance> findAllByDriverIdOrderByCreatedAtDesc(UUID driverId);

    List<DriverGrievance> findAllByOperatorIdOrderByCreatedAtDesc(UUID operatorId);

    Optional<DriverGrievance> findByIdAndOperatorId(UUID id, UUID operatorId);
}
