package com.smartbus.server.analytics.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.analytics.api.dto.OccupancyResponse;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.tracking.application.DriverContextService;
import com.smartbus.server.trips.domain.OccupancyRecord;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.OccupancyRecordRepository;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OccupancyService {

    private final TripRepository tripRepository;
    private final OccupancyRecordRepository occupancyRecordRepository;
    private final SeatInventoryRepository seatInventoryRepository;
    private final DriverContextService driverContextService;
    private final long freshMinutes;
    private final int historyDays;
    private final int historyWindowMinutes;

    public OccupancyService(
            TripRepository tripRepository,
            OccupancyRecordRepository occupancyRecordRepository,
            SeatInventoryRepository seatInventoryRepository,
            DriverContextService driverContextService,
            @Value("${occupancy.fresh-minutes:15}") long freshMinutes,
            @Value("${occupancy.history-days:30}") int historyDays,
            @Value("${occupancy.history-window-minutes:90}") int historyWindowMinutes) {
        this.tripRepository = tripRepository;
        this.occupancyRecordRepository = occupancyRecordRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.driverContextService = driverContextService;
        this.freshMinutes = freshMinutes;
        this.historyDays = historyDays;
        this.historyWindowMinutes = historyWindowMinutes;
    }

    @Transactional
    public OccupancyResponse report(UUID userId, UUID tripId, int passengerCount) {
        if (passengerCount < 0) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Passenger count cannot be negative");
        }
        Driver driver = driverContextService.requireDriver(userId);
        Trip trip = tripRepository.findByIdAndDriverId(tripId, driver.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        if (!"IN_PROGRESS".equals(trip.getStatus())) {
            throw new BusinessException(ErrorCode.TRIP_NOT_ACTIVE, "Start the trip before reporting occupancy");
        }
        OccupancyRecord record = new OccupancyRecord();
        record.setTripId(trip.getId());
        record.setReportedBy(userId);
        record.setPassengerCount(passengerCount);
        record.setRecordedAt(Instant.now());
        record.setSource("DRIVER");
        occupancyRecordRepository.save(record);
        return predict(tripId);
    }

    @Transactional(readOnly = true)
    public OccupancyResponse predict(UUID tripId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        Instant now = Instant.now();
        int capacity = (int) seatInventoryRepository.countByTripId(tripId);
        long booked = seatInventoryRepository.countByTripIdAndStatus(tripId, "BOOKED");

        Optional<OccupancyRecord> latest = occupancyRecordRepository.findTop1ByTripIdOrderByRecordedAtDesc(tripId);
        Integer observed = latest
                .filter(record -> record.getRecordedAt().isAfter(now.minusSeconds(freshMinutes * 60)))
                .map(OccupancyRecord::getPassengerCount)
                .orElse(null);

        History history = history(trip, now);
        int predicted;
        String basis;
        if (observed != null) {
            predicted = Math.max((int) booked, observed);
            basis = "OBSERVED";
        } else if (history.sampleSize() > 0) {
            predicted = (int) Math.round(booked * 0.5 + history.average() * 0.5);
            basis = "HISTORICAL";
        } else {
            predicted = (int) booked;
            basis = "BOOKINGS";
        }
        predicted = Math.max(0, Math.min(predicted, capacity));
        double percent = capacity == 0 ? 0 : Math.round(predicted * 1000.0 / capacity) / 10.0;
        return new OccupancyResponse(
                tripId,
                capacity,
                booked,
                predicted,
                percent,
                level(percent),
                basis,
                history.sampleSize(),
                now);
    }

    private History history(Trip trip, Instant now) {
        Instant from = now.minus(Duration.ofDays(historyDays));
        List<Trip> trips = tripRepository.findAllByRouteIdAndPlannedDepartureBetween(
                trip.getRouteId(), from, now).stream()
                .filter(candidate -> !candidate.getId().equals(trip.getId()))
                .filter(candidate -> withinWindow(trip, candidate))
                .toList();
        if (trips.isEmpty()) {
            return new History(0, 0);
        }
        Map<UUID, Trip> byId = trips.stream()
                .collect(Collectors.toMap(Trip::getId, candidate -> candidate));
        Map<UUID, Integer> maxByTrip = new HashMap<>();
        for (OccupancyRecord record : occupancyRecordRepository.findAllByTripIdInAndRecordedAtAfter(
                byId.keySet(), from)) {
            maxByTrip.merge(record.getTripId(), record.getPassengerCount(), Math::max);
        }
        Collection<Integer> values = maxByTrip.values();
        if (values.isEmpty()) {
            return new History(0, 0);
        }
        double average = values.stream().mapToInt(Integer::intValue).average().orElse(0);
        return new History(values.size(), average);
    }

    private boolean withinWindow(Trip current, Trip candidate) {
        int currentSeconds = current.getPlannedDeparture()
                .atZone(ZoneOffset.UTC).toLocalTime().toSecondOfDay();
        int candidateSeconds = candidate.getPlannedDeparture()
                .atZone(ZoneOffset.UTC).toLocalTime().toSecondOfDay();
        int difference = Math.abs(currentSeconds - candidateSeconds);
        int circular = Math.min(difference, 86400 - difference);
        return circular <= historyWindowMinutes * 60;
    }

    private String level(double percent) {
        if (percent < 40) {
            return "LOW";
        }
        if (percent <= 75) {
            return "MEDIUM";
        }
        return "HIGH";
    }

    private record History(int sampleSize, double average) {
    }
}
