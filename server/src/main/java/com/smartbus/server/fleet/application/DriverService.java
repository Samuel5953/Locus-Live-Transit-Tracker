package com.smartbus.server.fleet.application;

import com.smartbus.common.domain.Role;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.DriverRequest;
import com.smartbus.server.fleet.api.dto.DriverResponse;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DriverService {

    private final DriverRepository driverRepository;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final OperatorContextService operatorContextService;
    private final FleetCleanupHelper fleetCleanupHelper;
    private final AuditService auditService;

    public DriverService(
            DriverRepository driverRepository,
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            OperatorContextService operatorContextService,
            FleetCleanupHelper fleetCleanupHelper,
            AuditService auditService) {
        this.driverRepository = driverRepository;
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.operatorContextService = operatorContextService;
        this.fleetCleanupHelper = fleetCleanupHelper;
        this.auditService = auditService;
    }

    @Transactional
    public DriverResponse create(UUID userId, DriverRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (appUserRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Email is already registered");
        }
        if (driverRepository.findByLicenseNumber(request.licenseNumber().trim()).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "License number already exists");
        }

        Instant now = Instant.now();
        AppUser driverUser = new AppUser();
        driverUser.setEmail(email);
        driverUser.setPasswordHash(passwordEncoder.encode(request.password()));
        driverUser.setFullName(request.fullName().trim());
        driverUser.setPhone(request.phone());
        driverUser.setRole(Role.DRIVER);
        driverUser.setStatus("ACTIVE");
        driverUser.setEmailVerified(false);
        driverUser.setFailedLoginAttempts(0);
        driverUser.setCreatedAt(now);
        driverUser.setUpdatedAt(now);
        AppUser savedUser = appUserRepository.saveAndFlush(driverUser);

        Driver driver = new Driver();
        driver.setUserId(savedUser.getId());
        driver.setOperatorId(operator.getId());
        driver.setLicenseNumber(request.licenseNumber().trim());
        driver.setJoiningDate(request.joiningDate());
        driver.setStatus("ACTIVE");
        driver.setCreatedAt(now);
        driver.setUpdatedAt(now);
        Driver savedDriver = driverRepository.saveAndFlush(driver);

        auditService.record(
                userId,
                "DRIVER_CREATED",
                "DRIVER",
                savedDriver.getId(),
                Map.of("licenseNumber", savedDriver.getLicenseNumber()),
                null);

        return new DriverResponse(
                savedDriver.getId(),
                savedUser.getId(),
                savedUser.getEmail(),
                savedUser.getFullName(),
                savedDriver.getLicenseNumber(),
                savedDriver.getJoiningDate(),
                savedDriver.getStatus());
    }

    public List<DriverResponse> list(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        List<Driver> drivers = driverRepository.findAllByOperatorId(operator.getId());
        Map<UUID, AppUser> users = appUserRepository.findAllById(
                        drivers.stream().map(Driver::getUserId).toList())
                .stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        return drivers.stream()
                .map(driver -> {
                    AppUser user = users.get(driver.getUserId());
                    if (user == null) {
                        throw new BusinessException(ErrorCode.NOT_FOUND, "Driver user not found");
                    }
                    return new DriverResponse(
                            driver.getId(),
                            user.getId(),
                            user.getEmail(),
                            user.getFullName(),
                            driver.getLicenseNumber(),
                            driver.getJoiningDate(),
                            driver.getStatus());
                })
                .toList();
    }

    @Transactional
    public void delete(UUID userId, UUID driverId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Driver driver = driverRepository.findByIdAndOperatorId(driverId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Driver not found"));
        fleetCleanupHelper.deleteDriver(driver.getId(), driver.getUserId());
        auditService.record(
                userId,
                "DRIVER_DELETED",
                "DRIVER",
                driver.getId(),
                Map.of("licenseNumber", driver.getLicenseNumber()),
                null);
    }
}
