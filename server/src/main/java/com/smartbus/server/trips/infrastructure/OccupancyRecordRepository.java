package com.smartbus.server.trips.infrastructure;

import com.smartbus.server.trips.domain.OccupancyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OccupancyRecordRepository extends JpaRepository<OccupancyRecord, Long> {

    Optional<OccupancyRecord> findTop1ByTripIdOrderByRecordedAtDesc(UUID tripId);

    List<OccupancyRecord> findTop10ByTripIdOrderByRecordedAtDesc(UUID tripId);

    List<OccupancyRecord> findAllByTripIdInAndRecordedAtAfter(Collection<UUID> tripIds, Instant cutoff);

    List<OccupancyRecord> findAllByTripIdIn(Collection<UUID> tripIds);
}
