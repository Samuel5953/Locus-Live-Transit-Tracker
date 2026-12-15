package com.smartbus.server.fleet.application;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Performs ordered relational cleanup before deleting fleet resources owned by an operator.
 */
@Component
public class FleetCleanupHelper {

    private final JdbcTemplate jdbcTemplate;

    public FleetCleanupHelper(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void deleteBus(UUID busId) {
        deleteTripsWhere("bus_id = ?", busId);
        jdbcTemplate.update("DELETE FROM schedule WHERE bus_id = ?", busId);
        jdbcTemplate.update("UPDATE passenger_feedback SET bus_id = NULL WHERE bus_id = ?", busId);
        jdbcTemplate.update("DELETE FROM bus WHERE id = ?", busId);
    }

    public void deleteStop(UUID operatorId, UUID stopId) {
        List<UUID> routeIds = jdbcTemplate.queryForList(
                "SELECT id FROM route WHERE operator_id = ? AND (origin_stop_id = ? OR destination_stop_id = ?)",
                UUID.class,
                operatorId,
                stopId,
                stopId);
        for (UUID routeId : routeIds) {
            deleteRoute(routeId);
        }
        jdbcTemplate.update("DELETE FROM route_stop WHERE stop_id = ?", stopId);
        jdbcTemplate.update("UPDATE lost_item SET stop_id = NULL WHERE stop_id = ?", stopId);
        jdbcTemplate.update("DELETE FROM reminder WHERE stop_id = ?", stopId);
        deleteBookingsWhere("boarding_stop_id = ? OR alighting_stop_id = ?", stopId, stopId);
        jdbcTemplate.update("DELETE FROM bus_stop WHERE id = ?", stopId);
    }

    public void deleteRoute(UUID routeId) {
        deleteTripsWhere("route_id = ?", routeId);
        jdbcTemplate.update("DELETE FROM service_disruption WHERE route_id = ?", routeId);
        jdbcTemplate.update("DELETE FROM schedule WHERE route_id = ?", routeId);
        jdbcTemplate.update("DELETE FROM route WHERE id = ?", routeId);
    }

    public void deleteDriver(UUID driverId, UUID driverUserId) {
        jdbcTemplate.update("UPDATE trip SET driver_id = NULL WHERE driver_id = ?", driverId);
        jdbcTemplate.update("UPDATE ticket_validation SET driver_id = NULL WHERE driver_id = ?", driverId);
        deleteBookingsWhere("user_id = ?", driverUserId);
        jdbcTemplate.update("DELETE FROM passenger_feedback WHERE user_id = ?", driverUserId);
        jdbcTemplate.update("DELETE FROM lost_item WHERE reporter_id = ?", driverUserId);
        jdbcTemplate.update("UPDATE occupancy_record SET reported_by = NULL WHERE reported_by = ?", driverUserId);
        jdbcTemplate.update("UPDATE service_disruption SET reported_by = NULL WHERE reported_by = ?", driverUserId);
        jdbcTemplate.update("UPDATE bus_operator SET verified_by = NULL WHERE verified_by = ?", driverUserId);
        jdbcTemplate.update("UPDATE audit_log SET user_id = NULL WHERE user_id = ?", driverUserId);
        jdbcTemplate.update("DELETE FROM driver WHERE id = ?", driverId);
        jdbcTemplate.update("DELETE FROM app_user WHERE id = ?", driverUserId);
    }

    public void deleteSchedule(UUID scheduleId) {
        jdbcTemplate.update("UPDATE trip SET schedule_id = NULL WHERE schedule_id = ?", scheduleId);
        jdbcTemplate.update("DELETE FROM schedule WHERE id = ?", scheduleId);
    }

    public void deleteTrip(UUID tripId) {
        deleteTripsWhere("id = ?", tripId);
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
