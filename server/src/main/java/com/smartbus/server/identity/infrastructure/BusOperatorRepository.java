package com.smartbus.server.identity.infrastructure;

import com.smartbus.server.identity.domain.BusOperator;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BusOperatorRepository extends JpaRepository<BusOperator, UUID> {

    Optional<BusOperator> findByUserId(UUID userId);

    List<BusOperator> findAllByUserIdIn(Collection<UUID> userIds);

    List<BusOperator> findAllByStatus(String status);
}
