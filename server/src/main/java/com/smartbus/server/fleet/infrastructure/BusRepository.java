package com.smartbus.server.fleet.infrastructure;

import com.smartbus.server.fleet.domain.Bus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BusRepository extends JpaRepository<Bus, UUID> {

    Optional<Bus> findByRegistrationNumber(String registrationNumber);

    Optional<Bus> findByIdAndOperatorId(UUID id, UUID operatorId);

    List<Bus> findAllByOperatorId(UUID operatorId);

    List<Bus> findAllByOperatorIdIn(Collection<UUID> operatorIds);

    @Query("select b.operatorId, count(b) from Bus b where b.operatorId in :operatorIds group by b.operatorId")
    List<Object[]> countBusesByOperatorIds(@Param("operatorIds") Collection<UUID> operatorIds);
}
