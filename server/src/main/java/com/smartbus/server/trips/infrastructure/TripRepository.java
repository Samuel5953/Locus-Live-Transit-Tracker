package com.smartbus.server.trips.infrastructure;

import com.smartbus.server.trips.domain.Trip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TripRepository extends JpaRepository<Trip, UUID> {

    List<Trip> findAllByStatus(String status);

    List<Trip> findAllByDriverIdAndStatus(UUID driverId, String status);

    List<Trip> findAllByOperatorIdAndPlannedDepartureBetween(UUID operatorId, Instant from, Instant to);

    List<Trip> findAllByRouteIdAndPlannedDepartureBetween(UUID routeId, Instant from, Instant to);

    List<Trip> findAllByStatusAndPlannedDepartureBefore(String status, Instant cutoff);

    List<Trip> findAllByGpsStatus(String gpsStatus);

    Optional<Trip> findByIdAndOperatorId(UUID id, UUID operatorId);

    Optional<Trip> findByIdAndDriverId(UUID id, UUID driverId);

    List<Trip> findAllByOperatorIdOrderByPlannedDepartureDesc(UUID operatorId);

    List<Trip> findAllByDriverIdOrderByPlannedDepartureDesc(UUID driverId);

    List<Trip> findAllByStatusAndOperatorId(String status, UUID operatorId);

    List<Trip> findAllByRouteIdAndStatusIn(UUID routeId, Collection<String> statuses);

    Optional<Trip> findByScheduleIdAndServiceDate(UUID scheduleId, java.time.LocalDate serviceDate);

    List<Trip> findAllByRouteIdInAndServiceDateAndStatusIn(
            Collection<UUID> routeIds, LocalDate serviceDate, Collection<String> statuses);

    List<Trip> findAllByRouteIdAndServiceDateAndStatusIn(
            UUID routeId, LocalDate serviceDate, Collection<String> statuses);
}
