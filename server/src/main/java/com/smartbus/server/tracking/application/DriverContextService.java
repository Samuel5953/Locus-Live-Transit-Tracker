package com.smartbus.server.tracking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class DriverContextService {

    private final DriverRepository driverRepository;

    public DriverContextService(DriverRepository driverRepository) {
        this.driverRepository = driverRepository;
    }

    public Driver requireDriver(UUID userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "Driver profile not found"));
        if (!"ACTIVE".equals(driver.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Driver is not active");
        }
        return driver;
    }
}
