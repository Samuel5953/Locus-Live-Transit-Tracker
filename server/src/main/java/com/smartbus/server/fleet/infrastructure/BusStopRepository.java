package com.smartbus.server.fleet.infrastructure;

import com.smartbus.server.fleet.domain.BusStop;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BusStopRepository extends JpaRepository<BusStop, UUID> {

    Optional<BusStop> findByOperatorIdAndCode(UUID operatorId, String code);

    Optional<BusStop> findByIdAndOperatorId(UUID id, UUID operatorId);

    List<BusStop> findAllByOperatorId(UUID operatorId);

    List<BusStop> findTop50ByActiveTrueOrderByNameAsc();

    @Query("""
            select s from BusStop s
            where s.active = true
              and (lower(s.name) like lower(concat('%', :query, '%'))
                or lower(s.code) like lower(concat('%', :query, '%')))
            order by s.name
            """)
    List<BusStop> searchActive(@Param("query") String query);
}
