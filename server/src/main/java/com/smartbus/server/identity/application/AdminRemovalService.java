package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminRemovalService {

    private final AppUserRepository appUserRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final BusRepository busRepository;
    private final JdbcTemplate jdbcTemplate;
    private final AuditService auditService;

    public AdminRemovalService(
            AppUserRepository appUserRepository,
            BusOperatorRepository busOperatorRepository,
            BusRepository busRepository,
            JdbcTemplate jdbcTemplate,
            AuditService auditService) {
        this.appUserRepository = appUserRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.busRepository = busRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.auditService = auditService;
    }

    @Transactional
    public void removeUser(UUID userId, UUID adminId, String ipAddress) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));

        if (user.getRole() == Role.ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Administrator accounts cannot be removed");
        }

        if (user.getRole() == Role.OPERATOR) {
            BusOperator operator = busOperatorRepository.findByUserId(userId).orElse(null);
            if (operator != null) {
                removeOperator(operator.getId(), adminId, ipAddress);
                return;
            }
        }

        deleteUserInternal(user);

        auditService.record(
                adminId,
                "USER_REMOVED",
                "APP_USER",
                userId,
                Map.of("email", user.getEmail(), "role", user.getRole().name()),
                ipAddress);
    }

    @Transactional
    public void removeOperator(UUID operatorId, UUID adminId, String ipAddress) {
        BusOperator operator = busOperatorRepository.findById(operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Operator not found"));

        deleteTripsWhere("operator_id = ?", operatorId);
        jdbcTemplate.update("DELETE FROM service_disruption WHERE operator_id = ?", operatorId);
        jdbcTemplate.update("DELETE FROM trip_alert WHERE operator_id = ?", operatorId);
        jdbcTemplate.update("DELETE FROM schedule WHERE operator_id = ?", operatorId);

        jdbcTemplate.update(
                "UPDATE passenger_feedback SET bus_id = NULL WHERE bus_id IN (SELECT id FROM bus WHERE operator_id = ?)",
                operatorId);
        jdbcTemplate.update("DELETE FROM bus WHERE operator_id = ?", operatorId);

        jdbcTemplate.update("DELETE FROM route WHERE operator_id = ?", operatorId);
        jdbcTemplate.update(
                "UPDATE lost_item SET stop_id = NULL WHERE stop_id IN (SELECT id FROM bus_stop WHERE operator_id = ?)",
                operatorId);
        jdbcTemplate.update(
                "DELETE FROM reminder WHERE stop_id IN (SELECT id FROM bus_stop WHERE operator_id = ?)",
                operatorId);
        deleteBookingsWhere(
                "boarding_stop_id IN (SELECT id FROM bus_stop WHERE operator_id = ?) "
                        + "OR alighting_stop_id IN (SELECT id FROM bus_stop WHERE operator_id = ?)",
                operatorId,
                operatorId);
        jdbcTemplate.update("DELETE FROM bus_stop WHERE operator_id = ?", operatorId);

        List<UUID> driverUserIds = jdbcTemplate.queryForList(
                "SELECT user_id FROM driver WHERE operator_id = ?",
                UUID.class,
                operatorId);
        jdbcTemplate.update("DELETE FROM driver WHERE operator_id = ?", operatorId);
        for (UUID driverUserId : driverUserIds) {
            appUserRepository.findById(driverUserId).ifPresent(this::deleteUserInternal);
        }

        jdbcTemplate.update("DELETE FROM bus_operator WHERE id = ?", operatorId);
        appUserRepository.findById(operator.getUserId()).ifPresent(this::deleteUserInternal);

        auditService.record(
                adminId,
                "OPERATOR_REMOVED",
                "BUS_OPERATOR",
                operatorId,
                Map.of("companyName", operator.getCompanyName()),
                ipAddress);
    }

    @Transactional
    public void removeBus(UUID busId, UUID adminId, String ipAddress) {
        Bus bus = busRepository.findById(busId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Bus not found"));

        deleteTripsWhere("bus_id = ?", busId);
        jdbcTemplate.update("DELETE FROM schedule WHERE bus_id = ?", busId);
        jdbcTemplate.update("UPDATE passenger_feedback SET bus_id = NULL WHERE bus_id = ?", busId);
        jdbcTemplate.update("DELETE FROM bus WHERE id = ?", busId);

        auditService.record(
                adminId,
                "BUS_REMOVED",
                "BUS",
                busId,
                Map.of("registrationNumber", bus.getRegistrationNumber()),
                ipAddress);
    }

    private void deleteUserInternal(AppUser user) {
        UUID userId = user.getId();
        if (user.getRole() == Role.DRIVER) {
            jdbcTemplate.update(
                    "UPDATE trip SET driver_id = NULL WHERE driver_id IN (SELECT id FROM driver WHERE user_id = ?)",
                    userId);
            jdbcTemplate.update(
                    "UPDATE ticket_validation SET driver_id = NULL WHERE driver_id IN (SELECT id FROM driver WHERE user_id = ?)",
                    userId);
            jdbcTemplate.update("DELETE FROM driver WHERE user_id = ?", userId);
        }

        deleteBookingsWhere("user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM passenger_feedback WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM lost_item WHERE reporter_id = ?", userId);
        jdbcTemplate.update("UPDATE occupancy_record SET reported_by = NULL WHERE reported_by = ?", userId);
        jdbcTemplate.update("UPDATE service_disruption SET reported_by = NULL WHERE reported_by = ?", userId);
        jdbcTemplate.update("UPDATE bus_operator SET verified_by = NULL WHERE verified_by = ?", userId);
        jdbcTemplate.update("UPDATE audit_log SET user_id = NULL WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM app_user WHERE id = ?", userId);
    }

    private void deleteTripsWhere(String tripPredicate, Object... args) {
        String tripIdsSql = "SELECT id FROM trip WHERE " + tripPredicate;
        jdbcTemplate.update(
                "DELETE FROM ticket_validation WHERE trip_id IN (" + tripIdsSql + ")",
                args);
        deleteBookingsWhere("trip_id IN (" + tripIdsSql + ")", args);
        jdbcTemplate.update(
                "DELETE FROM reminder WHERE trip_id IN (" + tripIdsSql + ")",
                args);
        jdbcTemplate.update(
                "UPDATE notification SET trip_id = NULL WHERE trip_id IN (" + tripIdsSql + ")",
                args);
        jdbcTemplate.update(
                "DELETE FROM service_disruption WHERE trip_id IN (" + tripIdsSql + ")",
                args);
        jdbcTemplate.update(
                "UPDATE lost_item SET trip_id = NULL WHERE trip_id IN (" + tripIdsSql + ")",
                args);
        jdbcTemplate.update(
                "UPDATE passenger_feedback SET trip_id = NULL WHERE trip_id IN (" + tripIdsSql + ")",
                args);
        jdbcTemplate.update("DELETE FROM trip WHERE " + tripPredicate, args);
    }

    private void deleteBookingsWhere(String bookingPredicate, Object... args) {
        String bookingIdsSql = "SELECT id FROM booking WHERE " + bookingPredicate;
        jdbcTemplate.update(
                "DELETE FROM ticket_validation WHERE ticket_id IN (SELECT id FROM ticket WHERE booking_id IN (" + bookingIdsSql + "))",
                args);
        jdbcTemplate.update(
                "DELETE FROM ticket WHERE booking_id IN (" + bookingIdsSql + ")",
                args);
        jdbcTemplate.update(
                "DELETE FROM refund WHERE booking_id IN (" + bookingIdsSql + ")",
                args);
        jdbcTemplate.update(
                "DELETE FROM payment WHERE booking_id IN (" + bookingIdsSql + ")",
                args);
        jdbcTemplate.update("DELETE FROM booking WHERE " + bookingPredicate, args);
    }
}
