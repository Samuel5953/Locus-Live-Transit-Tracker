package com.smartbus.server.identity.infrastructure;

import com.smartbus.server.identity.domain.BusOperator;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BusOperatorRepository extends JpaRepository<BusOperator, UUID> {

    Optional<BusOperator> findByUserId(UUID userId);

    List<BusOperator> findAllByStatus(String status);
}
