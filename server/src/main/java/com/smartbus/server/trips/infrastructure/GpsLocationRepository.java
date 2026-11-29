package com.smartbus.server.trips.infrastructure;

import com.smartbus.server.trips.domain.GpsLocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface GpsLocationRepository extends JpaRepository<GpsLocation, Long> {

    List<GpsLocation> findTop60ByTripIdOrderByRecordedAtDesc(UUID tripId);

    java.util.Optional<GpsLocation> findTop1ByTripIdOrderByRecordedAtDesc(UUID tripId);
}
