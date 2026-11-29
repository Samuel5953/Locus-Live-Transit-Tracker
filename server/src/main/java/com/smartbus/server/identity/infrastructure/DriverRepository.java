package com.smartbus.server.identity.infrastructure;

import com.smartbus.server.identity.domain.Driver;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DriverRepository extends JpaRepository<Driver, UUID> {

    Optional<Driver> findByUserId(UUID userId);

    Optional<Driver> findByIdAndOperatorId(UUID id, UUID operatorId);

    Optional<Driver> findByLicenseNumber(String licenseNumber);

    List<Driver> findAllByOperatorId(UUID operatorId);
}
