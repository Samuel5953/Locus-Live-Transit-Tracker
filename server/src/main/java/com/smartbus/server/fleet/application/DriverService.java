package com.smartbus.server.fleet.application;

import com.smartbus.common.domain.Role;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.DriverRequest;
import com.smartbus.server.fleet.api.dto.DriverResponse;
import com.smartbus.server.fleet.api.dto.DriverUpdateRequest;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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

    private static final int MINIMUM_DRIVER_AGE_YEARS = 21;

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
        String licenseNumber = request.licenseNumber().trim();
        validateMinimumAge(request.dateOfBirth());

        if (appUserRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Email is already registered");
        }
        if (driverRepository.findByLicenseNumber(licenseNumber).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "License number already exists");
        }

        Instant now = Instant.now();
        AppUser driverUser = new AppUser();
        driverUser.setEmail(email);
        driverUser.setPasswordHash(passwordEncoder.encode(request.password()));
        driverUser.setFullName(request.fullName().trim());
        driverUser.setPhone(normalizeOptional(request.phone()));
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
        driver.setLicenseNumber(licenseNumber);
        driver.setDateOfBirth(request.dateOfBirth());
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

        return toResponse(savedDriver, savedUser);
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
                    return toResponse(driver, user);
                })
                .toList();
    }

    @Transactional
    public DriverResponse update(UUID userId, UUID driverId, DriverUpdateRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Driver driver = driverRepository.findByIdAndOperatorId(driverId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Driver not found"));
        AppUser driverUser = appUserRepository.findById(driver.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Driver user not found"));

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String licenseNumber = request.licenseNumber().trim();
        validateMinimumAge(request.dateOfBirth());

        appUserRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(driverUser.getId()))
                .ifPresent(existing -> {
                    throw new BusinessException(ErrorCode.CONFLICT, "Email is already registered");
                });
        driverRepository.findByLicenseNumber(licenseNumber)
                .filter(existing -> !existing.getId().equals(driver.getId()))
                .ifPresent(existing -> {
                    throw new BusinessException(ErrorCode.CONFLICT, "License number already exists");
                });

        Instant now = Instant.now();
        String nextStatus = request.status() == null || request.status().isBlank()
                ? driver.getStatus()
                : request.status();

        driverUser.setEmail(email);
        driverUser.setFullName(request.fullName().trim());
        driverUser.setPhone(normalizeOptional(request.phone()));
        if (request.password() != null && !request.password().isBlank()) {
            driverUser.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        driverUser.setStatus(nextStatus);
        driverUser.setUpdatedAt(now);
        AppUser savedUser = appUserRepository.saveAndFlush(driverUser);

        driver.setLicenseNumber(licenseNumber);
        driver.setDateOfBirth(request.dateOfBirth());
        driver.setJoiningDate(request.joiningDate());
        driver.setStatus(nextStatus);
        driver.setUpdatedAt(now);
        Driver savedDriver = driverRepository.saveAndFlush(driver);

        auditService.record(
                userId,
                "DRIVER_UPDATED",
                "DRIVER",
                savedDriver.getId(),
                Map.of("licenseNumber", savedDriver.getLicenseNumber(), "status", savedDriver.getStatus()),
                null);

        return toResponse(savedDriver, savedUser);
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

    private void validateMinimumAge(LocalDate dateOfBirth) {
        if (dateOfBirth == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Driver birth date is required");
        }
        LocalDate latestAllowedBirthDate = LocalDate.now(ZoneOffset.UTC).minusYears(MINIMUM_DRIVER_AGE_YEARS);
        if (dateOfBirth.isAfter(latestAllowedBirthDate)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Driver must be at least " + MINIMUM_DRIVER_AGE_YEARS + " years old");
        }
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private DriverResponse toResponse(Driver driver, AppUser user) {
        return new DriverResponse(
                driver.getId(),
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                driver.getLicenseNumber(),
                driver.getDateOfBirth(),
                driver.getJoiningDate(),
                driver.getStatus());
    }
}
