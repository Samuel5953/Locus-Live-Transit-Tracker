package com.smartbus.server.tracking.infrastructure;

import com.smartbus.server.tracking.domain.DriverLeaveRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DriverLeaveRequestRepository extends JpaRepository<DriverLeaveRequest, UUID> {

    List<DriverLeaveRequest> findAllByDriverIdOrderByCreatedAtDesc(UUID driverId);

    List<DriverLeaveRequest> findAllByOperatorIdOrderByCreatedAtDesc(UUID operatorId);

    Optional<DriverLeaveRequest> findByIdAndDriverId(UUID id, UUID driverId);

    Optional<DriverLeaveRequest> findByIdAndOperatorId(UUID id, UUID operatorId);
}
