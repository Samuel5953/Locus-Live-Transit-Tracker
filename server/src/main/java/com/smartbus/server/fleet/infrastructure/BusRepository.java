package com.smartbus.server.fleet.infrastructure;

import com.smartbus.server.fleet.domain.Bus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BusRepository extends JpaRepository<Bus, UUID> {

    Optional<Bus> findByRegistrationNumber(String registrationNumber);

    Optional<Bus> findByIdAndOperatorId(UUID id, UUID operatorId);

    List<Bus> findAllByOperatorId(UUID operatorId);
}
