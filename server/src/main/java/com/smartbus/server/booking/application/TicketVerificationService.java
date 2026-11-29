package com.smartbus.server.booking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.server.booking.api.dto.OfflineSyncRequest;
import com.smartbus.server.booking.api.dto.OfflineSyncResponse;
import com.smartbus.server.booking.api.dto.OfflineValidationRequest;
import com.smartbus.server.booking.api.dto.PublicKeyResponse;
import com.smartbus.server.booking.api.dto.VerifyTicketRequest;
import com.smartbus.server.booking.api.dto.VerifyTicketResponse;
import com.smartbus.server.booking.domain.Ticket;
import com.smartbus.server.booking.domain.TicketValidation;
import com.smartbus.server.booking.infrastructure.TicketRepository;
import com.smartbus.server.booking.infrastructure.TicketValidationRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.tracking.application.DriverContextService;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketVerificationService {

    private final DriverContextService driverContextService;
    private final TripRepository tripRepository;
    private final TicketRepository ticketRepository;
    private final TicketValidationRepository validationRepository;
    private final TicketSigningService signingService;
    private final TicketQrCodec qrCodec;
    private final AuditService auditService;

    public TicketVerificationService(
            DriverContextService driverContextService,
            TripRepository tripRepository,
            TicketRepository ticketRepository,
            TicketValidationRepository validationRepository,
            TicketSigningService signingService,
            TicketQrCodec qrCodec,
            AuditService auditService) {
        this.driverContextService = driverContextService;
        this.tripRepository = tripRepository;
        this.ticketRepository = ticketRepository;
        this.validationRepository = validationRepository;
        this.signingService = signingService;
        this.qrCodec = qrCodec;
        this.auditService = auditService;
    }

    @Transactional
    public VerifyTicketResponse verifyOnline(UUID userId, VerifyTicketRequest request) {
        Driver driver = driverContextService.requireDriver(userId);
        Instant now = Instant.now();
        VerifyTicketResponse response = verify(driver, request.qrCode(), request.tripId(),
                request.deviceId(), now, "ONLINE", null);
        auditService.record(userId, "TICKET_VERIFIED", "TICKET", response.ticketId(),
                Map.of("result", response.result(), "mode", "ONLINE"), null);
        return response;
    }

    @Transactional
    public OfflineSyncResponse syncOffline(UUID userId, OfflineSyncRequest request) {
        Driver driver = driverContextService.requireDriver(userId);
        Instant syncedAt = Instant.now();
        int accepted = 0;
        int rejected = 0;
        List<VerifyTicketResponse> results = new ArrayList<>();
        for (OfflineValidationRequest validation : request.validations()) {
            Instant verifiedAt = validation.verifiedAt() == null ? syncedAt : validation.verifiedAt();
            VerifyTicketResponse response = verify(driver, validation.qrCode(), validation.tripId(),
                    validation.deviceId(), verifiedAt, "OFFLINE", syncedAt);
            results.add(response);
            if ("ACCEPTED".equals(response.result())) {
                accepted++;
            } else {
                rejected++;
            }
        }
        auditService.record(userId, "TICKET_OFFLINE_SYNCED", "TICKET_VALIDATION", null,
                Map.of("accepted", accepted, "rejected", rejected), null);
        return new OfflineSyncResponse(accepted, rejected, results);
    }

    public PublicKeyResponse publicKey() {
        return new PublicKeyResponse(signingService.algorithm(), signingService.publicKeyBase64());
    }

    private VerifyTicketResponse verify(
            Driver driver,
            String qrCode,
            UUID requestedTripId,
            String deviceId,
            Instant verifiedAt,
            String mode,
            Instant syncedAt) {
        TicketQrCodec.DecodedTicket decoded;
        try {
            decoded = qrCodec.decode(qrCode);
        } catch (BusinessException exception) {
            return new VerifyTicketResponse(
                    "REJECTED", exception.getMessage(), null, null, null, requestedTripId, verifiedAt);
        }

        TicketQrData data = decoded.data();
        Ticket ticket = ticketRepository.lockByQrNonce(data.qrNonce()).orElse(null);
        String rejection = evaluate(driver, ticket, data, decoded.signature(), requestedTripId, verifiedAt);

        if (ticket != null) {
            recordValidation(ticket, driver, deviceId, verifiedAt, mode, syncedAt, rejection == null);
            if (rejection == null) {
                ticket.setStatus("USED");
                ticket.setUsedAt(verifiedAt);
                ticketRepository.save(ticket);
            }
        }

        return new VerifyTicketResponse(
                rejection == null ? "ACCEPTED" : "REJECTED",
                rejection == null ? "Ticket accepted" : rejection,
                data.ticketId(),
                ticket == null ? null : ticket.getPassengerName(),
                data.seatNumber(),
                data.tripId(),
                verifiedAt);
    }

    private String evaluate(
            Driver driver,
            Ticket ticket,
            TicketQrData data,
            String signature,
            UUID requestedTripId,
            Instant verifiedAt) {
        if (!signingService.verify(data.canonical(), signature)) {
            return "Ticket signature is invalid";
        }
        if (ticket == null) {
            return "Ticket not found";
        }
        if (!Objects.equals(data.ticketId(), ticket.getId())
                || !Objects.equals(data.tripId(), ticket.getTripId())
                || !Objects.equals(data.seatNumber(), ticket.getSeatNumber())
                || !Objects.equals(data.boardingStopId(), ticket.getBoardingStopId())
                || !Objects.equals(data.alightingStopId(), ticket.getAlightingStopId())
                || data.issuedAt().getEpochSecond() != ticket.getIssuedAt().getEpochSecond()
                || data.expiresAt().getEpochSecond() != ticket.getExpiresAt().getEpochSecond()) {
            return "Ticket details do not match the issued record";
        }
        if (requestedTripId != null && !requestedTripId.equals(ticket.getTripId())) {
            return "Ticket belongs to another trip";
        }
        if (!"VALID".equals(ticket.getStatus())) {
            return "USED".equals(ticket.getStatus())
                    ? "Ticket has already been used"
                    : "Ticket is " + ticket.getStatus().toLowerCase();
        }
        if (verifiedAt.isAfter(ticket.getExpiresAt())) {
            return "Ticket has expired";
        }
        Trip trip = tripRepository.findById(ticket.getTripId()).orElse(null);
        if (trip == null || !Objects.equals(trip.getDriverId(), driver.getId())) {
            return "Trip is not assigned to this driver";
        }
        return null;
    }

    private void recordValidation(
            Ticket ticket,
            Driver driver,
            String deviceId,
            Instant verifiedAt,
            String mode,
            Instant syncedAt,
            boolean accepted) {
        TicketValidation validation = new TicketValidation();
        validation.setTicketId(ticket.getId());
        validation.setTripId(ticket.getTripId());
        validation.setDriverId(driver.getId());
        validation.setVerifiedAt(verifiedAt);
        validation.setVerificationMode(mode);
        validation.setDeviceId(deviceId);
        validation.setSyncedAt(syncedAt);
        validation.setResult(accepted ? "ACCEPTED" : "REJECTED");
        validationRepository.save(validation);
    }
}
