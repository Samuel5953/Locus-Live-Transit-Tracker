package com.smartbus.server.fleet.infrastructure;

import com.smartbus.server.fleet.domain.Schedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ScheduleRepository extends JpaRepository<Schedule, UUID> {

    List<Schedule> findAllByRouteId(UUID routeId);

    Optional<Schedule> findByIdAndOperatorId(UUID id, UUID operatorId);

    List<Schedule> findAllByOperatorId(UUID operatorId);
}
