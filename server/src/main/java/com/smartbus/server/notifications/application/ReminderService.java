package com.smartbus.server.notifications.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.infrastructure.RouteStopRepository;
import com.smartbus.server.notifications.api.dto.ReminderRequest;
import com.smartbus.server.notifications.api.dto.ReminderResponse;
import com.smartbus.server.notifications.domain.Reminder;
import com.smartbus.server.notifications.infrastructure.ReminderRepository;
import com.smartbus.server.passenger.api.dto.TripEtaResponse;
import com.smartbus.server.passenger.application.PassengerDiscoveryService;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReminderService {

    private final ReminderRepository reminderRepository;
    private final TripRepository tripRepository;
    private final RouteStopRepository routeStopRepository;
    private final PassengerDiscoveryService passengerDiscoveryService;
    private final NotificationService notificationService;

    public ReminderService(
            ReminderRepository reminderRepository,
            TripRepository tripRepository,
            RouteStopRepository routeStopRepository,
            PassengerDiscoveryService passengerDiscoveryService,
            NotificationService notificationService) {
        this.reminderRepository = reminderRepository;
        this.tripRepository = tripRepository;
        this.routeStopRepository = routeStopRepository;
        this.passengerDiscoveryService = passengerDiscoveryService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ReminderResponse create(UUID userId, ReminderRequest request) {
        Trip trip = tripRepository.findById(request.tripId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        boolean stopOnRoute = routeStopRepository.findAllByRouteIdOrderByStopSequence(trip.getRouteId()).stream()
                .anyMatch(routeStop -> routeStop.getStopId().equals(request.stopId()));
        if (!stopOnRoute) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Stop is not on this trip's route");
        }
        if (reminderRepository.existsByUserIdAndTripIdAndStopIdAndStatus(
                userId, request.tripId(), request.stopId(), "ACTIVE")) {
            throw new BusinessException(ErrorCode.CONFLICT, "A reminder already exists for this stop");
        }
        Reminder reminder = new Reminder();
        reminder.setUserId(userId);
        reminder.setTripId(request.tripId());
        reminder.setStopId(request.stopId());
        reminder.setMinutesBefore(request.minutesBefore());
        reminder.setStatus("ACTIVE");
        reminder.setCreatedAt(Instant.now());
        return toResponse(reminderRepository.save(reminder));
    }

    @Transactional(readOnly = true)
    public List<ReminderResponse> list(UUID userId) {
        return reminderRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ReminderResponse cancel(UUID userId, UUID reminderId) {
        Reminder reminder = reminderRepository.findByIdAndUserId(reminderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Reminder not found"));
        if ("ACTIVE".equals(reminder.getStatus())) {
            reminder.setStatus("CANCELLED");
            reminderRepository.save(reminder);
        }
        return toResponse(reminder);
    }

    @Scheduled(fixedDelayString = "${notifications.reminder-poll-ms:30000}")
    @Transactional
    public void triggerDueReminders() {
        Instant now = Instant.now();
        for (Reminder reminder : reminderRepository.findAllByStatus("ACTIVE")) {
            try {
                TripEtaResponse eta = passengerDiscoveryService.tripEta(
                        reminder.getTripId(), reminder.getStopId());
                Instant arrival = eta.estimatedArrival() != null
                        ? eta.estimatedArrival()
                        : eta.scheduledArrival();
                if (arrival == null) {
                    continue;
                }
                Instant dueAt = arrival.minus(Duration.ofMinutes(reminder.getMinutesBefore()));
                if (now.isBefore(dueAt)) {
                    continue;
                }
                notificationService.create(
                        reminder.getUserId(),
                        reminder.getTripId(),
                        "TRIP_REMINDER",
                        "Your bus is arriving soon",
                        "A bus on this trip is due at your stop in about "
                                + reminder.getMinutesBefore() + " minutes.",
                        Map.of(
                                "reminderId", reminder.getId().toString(),
                                "stopId", reminder.getStopId().toString()));
                reminder.setStatus("TRIGGERED");
                reminderRepository.save(reminder);
            } catch (BusinessException exception) {
                // Trip or stop no longer available; leave the reminder active for the next poll.
            }
        }
    }

    private ReminderResponse toResponse(Reminder reminder) {
        String stopName = null;
        Instant estimatedArrival = null;
        boolean etaAvailable = false;
        try {
            TripEtaResponse eta = passengerDiscoveryService.tripEta(
                    reminder.getTripId(), reminder.getStopId());
            stopName = eta.destinationStopName();
            estimatedArrival = eta.estimatedArrival() != null
                    ? eta.estimatedArrival()
                    : eta.scheduledArrival();
            etaAvailable = eta.etaAvailable();
        } catch (BusinessException exception) {
            // The trip may have ended; still return the stored reminder.
        }
        return new ReminderResponse(
                reminder.getId(),
                reminder.getTripId(),
                reminder.getStopId(),
                stopName,
                reminder.getMinutesBefore(),
                reminder.getStatus(),
                estimatedArrival,
                etaAvailable,
                reminder.getCreatedAt());
    }
}
