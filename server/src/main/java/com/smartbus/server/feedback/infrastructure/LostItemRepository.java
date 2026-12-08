package com.smartbus.server.feedback.infrastructure;

import com.smartbus.server.feedback.domain.LostItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LostItemRepository extends JpaRepository<LostItem, UUID> {

    List<LostItem> findAllByReporterIdOrderByReportedAtDesc(UUID reporterId);

    List<LostItem> findAllByTripIdInOrderByReportedAtDesc(Collection<UUID> tripIds);

    Optional<LostItem> findByIdAndReporterId(UUID id, UUID reporterId);
}
