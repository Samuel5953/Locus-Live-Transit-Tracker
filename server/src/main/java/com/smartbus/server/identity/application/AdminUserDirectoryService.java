package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.identity.api.dto.AdminBusSummaryResponse;
import com.smartbus.server.identity.api.dto.AdminUserSummaryResponse;
import com.smartbus.server.identity.api.dto.AdminUsersOverviewResponse;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserDirectoryService {

    private static final List<Role> DIRECTORY_ROLES = List.of(Role.PASSENGER, Role.OPERATOR, Role.DRIVER);

    private final AppUserRepository appUserRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final BookingRepository bookingRepository;
    private final BusRepository busRepository;

    public AdminUserDirectoryService(
            AppUserRepository appUserRepository,
            BusOperatorRepository busOperatorRepository,
            BookingRepository bookingRepository,
            BusRepository busRepository) {
        this.appUserRepository = appUserRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.bookingRepository = bookingRepository;
        this.busRepository = busRepository;
    }

    @Transactional(readOnly = true)
    public AdminUsersOverviewResponse directory() {
        List<AppUser> users = appUserRepository.findAllByRoleInOrderByCreatedAtDesc(DIRECTORY_ROLES);
        if (users.isEmpty()) {
            return new AdminUsersOverviewResponse(0, 0, 0, 0, 0, 0, 0, 0, 0, List.of(), List.of(), List.of(), List.of());
        }

        List<UUID> userIds = users.stream().map(AppUser::getId).toList();
        Map<UUID, BusOperator> operatorsByUserId = new HashMap<>();
        for (BusOperator operator : busOperatorRepository.findAllByUserIdIn(userIds)) {
            operatorsByUserId.put(operator.getUserId(), operator);
        }

        Map<UUID, Long> bookingCounts = toCountMap(bookingRepository.countBookingsByUserIds(userIds));

        List<UUID> activeOperatorIds = operatorsByUserId.values().stream()
                .filter(op -> !"REJECTED".equals(op.getStatus()))
                .map(BusOperator::getId)
                .toList();

        List<Bus> operatorBuses = activeOperatorIds.isEmpty()
                ? List.of()
                : busRepository.findAllByOperatorIdIn(activeOperatorIds);

        Map<UUID, BusOperator> operatorsById = new HashMap<>();
        for (BusOperator operator : operatorsByUserId.values()) {
            operatorsById.put(operator.getId(), operator);
        }

        Map<UUID, Long> busCounts = new HashMap<>();
        long availableBuses = 0;
        List<AdminBusSummaryResponse> busSummaries = new ArrayList<>(operatorBuses.size());
        for (Bus bus : operatorBuses) {
            busCounts.merge(bus.getOperatorId(), 1L, Long::sum);
            if (bus.isActive()) {
                availableBuses++;
            }
            BusOperator owner = operatorsById.get(bus.getOperatorId());
            busSummaries.add(new AdminBusSummaryResponse(
                    bus.getId(),
                    bus.getOperatorId(),
                    owner != null ? owner.getCompanyName() : "Operator",
                    bus.getRegistrationNumber(),
                    bus.getModel(),
                    bus.getBusType(),
                    bus.getCapacity(),
                    bus.isHasReservedSeats(),
                    bus.isActive()));
        }

        long totalCustomers = 0;
        long totalOperators = 0;
        long activeAccounts = 0;
        long pendingOperators = 0;
        long verifiedOperators = 0;
        long rejectedOperators = 0;

        List<AdminUserSummaryResponse> summaries = new ArrayList<>();
        List<AdminUserSummaryResponse> declined = new ArrayList<>();
        List<AdminUserSummaryResponse> drivers = new ArrayList<>();

        for (AppUser user : users) {
            BusOperator operator = operatorsByUserId.get(user.getId());
            boolean isDeclinedOperator = user.getRole() == Role.OPERATOR
                    && operator != null
                    && "REJECTED".equals(operator.getStatus());

            AdminUserSummaryResponse summary = new AdminUserSummaryResponse(
                    user.getId(),
                    user.getEmail(),
                    user.getFullName(),
                    user.getPhone(),
                    user.getRole(),
                    user.getStatus(),
                    user.isEmailVerified(),
                    user.getLastLoginAt(),
                    user.getCreatedAt(),
                    operator != null ? operator.getId() : null,
                    operator != null ? operator.getCompanyName() : null,
                    operator != null ? operator.getRegistrationNumber() : null,
                    operator != null ? operator.getStatus() : null,
                    operator != null ? operator.getRejectionReason() : null,
                    bookingCounts.getOrDefault(user.getId(), 0L),
                    operator != null ? busCounts.getOrDefault(operator.getId(), 0L) : 0L);

            if (user.getRole() == Role.DRIVER) {
                drivers.add(summary);
                continue;
            }

            if (isDeclinedOperator) {
                rejectedOperators++;
                declined.add(summary);
                continue;
            }

            if ("ACTIVE".equals(user.getStatus())) {
                activeAccounts++;
            }

            if (user.getRole() == Role.PASSENGER) {
                totalCustomers++;
            } else if (user.getRole() == Role.OPERATOR) {
                totalOperators++;
                if (operator != null) {
                    if ("PENDING".equals(operator.getStatus())) {
                        pendingOperators++;
                    } else if ("VERIFIED".equals(operator.getStatus())) {
                        verifiedOperators++;
                    }
                }
            }

            summaries.add(summary);
        }

        return new AdminUsersOverviewResponse(
                totalCustomers + totalOperators,
                totalCustomers,
                totalOperators,
                activeAccounts,
                pendingOperators,
                verifiedOperators,
                rejectedOperators,
                busSummaries.size(),
                availableBuses,
                summaries,
                declined,
                drivers,
                busSummaries);
    }

    private Map<UUID, Long> toCountMap(List<Object[]> rows) {
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[0] instanceof UUID id && row[1] instanceof Number count) {
                counts.put(id, count.longValue());
            }
        }
        return counts;
    }
}
