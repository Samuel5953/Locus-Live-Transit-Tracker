package com.smartbus.server.fleet.infrastructure;

import com.smartbus.server.fleet.domain.Route;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RouteRepository extends JpaRepository<Route, UUID> {

    Optional<Route> findByOperatorIdAndCode(UUID operatorId, String code);

    Optional<Route> findByIdAndOperatorId(UUID id, UUID operatorId);

    List<Route> findAllByOperatorId(UUID operatorId);
}
