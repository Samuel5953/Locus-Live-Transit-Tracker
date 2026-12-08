package com.smartbus.server.fleet.infrastructure;

import com.smartbus.server.fleet.domain.RouteStop;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface RouteStopRepository extends JpaRepository<RouteStop, UUID> {

    List<RouteStop> findAllByRouteIdOrderByStopSequence(UUID routeId);

    List<RouteStop> findAllByStopId(UUID stopId);

    List<RouteStop> findAllByRouteIdInOrderByRouteIdAscStopSequenceAsc(Collection<UUID> routeIds);

    void deleteAllByRouteId(UUID routeId);
}
