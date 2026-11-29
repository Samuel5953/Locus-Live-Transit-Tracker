package com.smartbus.server.payments.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.booking.domain.Booking;
import com.smartbus.server.booking.domain.Payment;
import com.smartbus.server.booking.domain.Refund;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.booking.infrastructure.PaymentRepository;
import com.smartbus.server.booking.infrastructure.RefundRepository;
import com.smartbus.server.booking.application.BookingService;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.notifications.application.NotificationService;
import com.smartbus.server.payments.api.dto.CheckoutResponse;
import com.smartbus.server.payments.api.dto.PaymentResponse;
import com.smartbus.server.payments.api.dto.RefundResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final BookingRepository bookingRepository;
    private final BookingService bookingService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final PaymentProvider paymentProvider;

    public PaymentService(
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            BookingRepository bookingRepository,
            BookingService bookingService,
            NotificationService notificationService,
            AuditService auditService,
            PaymentProvider paymentProvider) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.bookingRepository = bookingRepository;
        this.bookingService = bookingService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.paymentProvider = paymentProvider;
    }

    @Transactional
    public CheckoutResponse checkout(UUID userId, UUID bookingId) {
        Booking booking = findOwnedBooking(userId, bookingId);
        if (!"PENDING_PAYMENT".equals(booking.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Booking is not awaiting payment");
        }
        Instant now = Instant.now();
        if (booking.getExpiresAt() != null && !booking.getExpiresAt().isAfter(now)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Booking lock has expired");
        }

        Payment payment = paymentRepository.findByBookingId(bookingId).orElse(null);
        if (payment == null) {
            payment = new Payment();
            payment.setBookingId(bookingId);
            payment.setProvider(paymentProvider.code());
            payment.setAmount(booking.getFareAmount());
            payment.setCurrency(booking.getCurrency());
            payment.setStatus("PENDING");
            payment.setCreatedAt(now);
        } else if ("PENDING".equals(payment.getStatus())) {
            // Reuse the existing pending intent.
        } else if ("FAILED".equals(payment.getStatus())) {
            payment.setStatus("PENDING");
            payment.setFailureReason(null);
            payment.setProviderIntentId(paymentProvider.createIntent(
                    bookingId, booking.getFareAmount(), booking.getCurrency()));
        } else {
            throw new BusinessException(ErrorCode.CONFLICT, "Booking already has a settled payment");
        }
        if (payment.getProviderIntentId() == null) {
            payment.setProviderIntentId(paymentProvider.createIntent(
                    bookingId, booking.getFareAmount(), booking.getCurrency()));
        }
        payment.setUpdatedAt(now);
        paymentRepository.saveAndFlush(payment);
        return toCheckout(payment, booking);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID userId, UUID bookingId) {
        findOwnedBooking(userId, bookingId);
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Payment not found"));
        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse simulateSandbox(
            UUID userId,
            UUID paymentId,
            String outcome,
            String failureReason) {
        if (!"SANDBOX".equals(paymentProvider.code())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Sandbox simulation is disabled");
        }
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Payment not found"));
        findOwnedBooking(userId, payment.getBookingId());
        if ("SUCCEEDED".equalsIgnoreCase(outcome)) {
            processSuccess(payment);
        } else if ("FAILED".equalsIgnoreCase(outcome)) {
            processFailure(payment, failureReason == null || failureReason.isBlank()
                    ? "Sandbox payment failed"
                    : failureReason);
        } else {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Outcome must be SUCCEEDED or FAILED");
        }
        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse handleWebhook(String providerCode, String payload, String signature) {
        if (!paymentProvider.code().equalsIgnoreCase(providerCode)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Unknown payment provider");
        }
        if (!paymentProvider.verifyWebhook(payload, signature)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Invalid webhook signature");
        }

        PaymentWebhookEvent event;
        try {
            event = paymentProvider.parseWebhook(payload);
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, exception.getMessage());
        }
        Payment payment = paymentRepository.findByProviderIntentId(event.intentId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Payment not found"));

        if ("SUCCEEDED".equalsIgnoreCase(event.status())) {
            processSuccess(payment);
        } else if ("FAILED".equalsIgnoreCase(event.status())) {
            processFailure(payment, event.failureReason());
        } else if (!"IGNORED".equalsIgnoreCase(event.status())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Unsupported webhook status");
        }
        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse refund(UUID userId, UUID bookingId, String reason) {
        Booking booking = findOwnedBooking(userId, bookingId);
        if (!"CONFIRMED".equals(booking.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Only confirmed bookings can be refunded");
        }
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Payment not found"));
        if (!"SUCCEEDED".equals(payment.getStatus())
                && !"PARTIALLY_REFUNDED".equals(payment.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Payment is not refundable");
        }
        String refundReason = reason == null || reason.isBlank() ? "Passenger refund" : reason;
        bookingService.cancel(userId, bookingId, refundReason);
        refundInternal(payment, payment.getAmount(), refundReason);
        notificationService.create(userId, booking.getTripId(), "PAYMENT_REFUNDED", "Refund issued",
                "Your payment was refunded and the booking was cancelled.",
                Map.of("paymentId", payment.getId().toString(), "bookingId", bookingId.toString()));
        auditService.record(userId, "PAYMENT_REFUNDED", "PAYMENT", payment.getId(),
                Map.of("bookingId", bookingId.toString()), null);
        return toResponse(payment);
    }

    private void processSuccess(Payment payment) {
        if ("SUCCEEDED".equals(payment.getStatus())
                || "REFUNDED".equals(payment.getStatus())
                || "PARTIALLY_REFUNDED".equals(payment.getStatus())) {
            return;
        }
        Booking booking = bookingRepository.findById(payment.getBookingId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Booking not found"));
        Instant now = Instant.now();
        boolean expired = booking.getExpiresAt() != null && !booking.getExpiresAt().isAfter(now);
        boolean confirmable = "CONFIRMED".equals(booking.getStatus())
                || ("PENDING_PAYMENT".equals(booking.getStatus()) && !expired);
        if (!confirmable) {
            payment.setStatus("FAILED");
            payment.setFailureReason("Booking could not be confirmed before payment settled");
            payment.setUpdatedAt(now);
            paymentRepository.saveAndFlush(payment);
            refundInternal(payment, payment.getAmount(), "Auto-refund: booking could not be confirmed");
            notificationService.create(booking.getUserId(), booking.getTripId(), "PAYMENT_FAILED",
                    "Payment refunded",
                    "Your booking lock expired before payment completed, so the charge was refunded.",
                    Map.of("paymentId", payment.getId().toString(), "bookingId", booking.getId().toString()));
            auditService.record(booking.getUserId(), "PAYMENT_AUTO_REFUNDED", "PAYMENT", payment.getId(),
                    Map.of("bookingId", booking.getId().toString()), null);
            return;
        }
        bookingService.confirm(booking.getUserId(), booking.getId());

        payment.setStatus("SUCCEEDED");
        payment.setPaidAt(now);
        payment.setFailureReason(null);
        payment.setUpdatedAt(now);
        paymentRepository.saveAndFlush(payment);

        notificationService.create(booking.getUserId(), booking.getTripId(), "PAYMENT_SUCCEEDED",
                "Payment received",
                "Your payment was received and your booking is confirmed.",
                Map.of("paymentId", payment.getId().toString(), "bookingId", booking.getId().toString()));
        notificationService.create(booking.getUserId(), booking.getTripId(), "BOOKING_CONFIRMED",
                "Booking confirmed",
                "Your tickets are ready. Open your booking to view the QR codes.",
                Map.of("bookingId", booking.getId().toString()));
        auditService.record(booking.getUserId(), "PAYMENT_SUCCEEDED", "PAYMENT", payment.getId(),
                Map.of("bookingId", booking.getId().toString()), null);
    }

    private void processFailure(Payment payment, String failureReason) {
        if ("SUCCEEDED".equals(payment.getStatus())
                || "REFUNDED".equals(payment.getStatus())
                || "PARTIALLY_REFUNDED".equals(payment.getStatus())) {
            return;
        }
        payment.setStatus("FAILED");
        payment.setFailureReason(truncate(failureReason == null || failureReason.isBlank()
                ? "Payment failed"
                : failureReason));
        payment.setUpdatedAt(Instant.now());
        paymentRepository.saveAndFlush(payment);
        bookingRepository.findById(payment.getBookingId()).ifPresent(booking ->
                notificationService.create(booking.getUserId(), booking.getTripId(), "PAYMENT_FAILED",
                        "Payment failed",
                        "Your payment could not be completed. Your seats stay locked until the booking expires.",
                        Map.of("paymentId", payment.getId().toString(), "bookingId", booking.getId().toString())));
    }

    private void refundInternal(Payment payment, BigDecimal amount, String reason) {
        Instant now = Instant.now();
        if (amount != null && amount.signum() > 0) {
            Refund refund = new Refund();
            refund.setPaymentId(payment.getId());
            refund.setBookingId(payment.getBookingId());
            refund.setAmount(amount);
            refund.setStatus("SUCCEEDED");
            refund.setProviderRefundId(paymentProvider.refund(
                    payment.getProviderIntentId(), amount, payment.getCurrency()));
            refund.setReason(truncate(reason));
            refund.setCreatedAt(now);
            refund.setProcessedAt(now);
            refundRepository.saveAndFlush(refund);
        }
        payment.setStatus(amount != null && amount.compareTo(payment.getAmount()) < 0
                ? "PARTIALLY_REFUNDED"
                : "REFUNDED");
        payment.setUpdatedAt(now);
        paymentRepository.saveAndFlush(payment);
    }

    private Booking findOwnedBooking(UUID userId, UUID bookingId) {
        return bookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Booking not found"));
    }

    private CheckoutResponse toCheckout(Payment payment, Booking booking) {
        return new CheckoutResponse(
                payment.getId(),
                payment.getBookingId(),
                payment.getProvider(),
                payment.getProviderIntentId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                booking.getExpiresAt());
    }

    private PaymentResponse toResponse(Payment payment) {
        List<RefundResponse> refunds = refundRepository
                .findAllByPaymentIdOrderByCreatedAtDesc(payment.getId()).stream()
                .map(refund -> new RefundResponse(
                        refund.getId(),
                        refund.getAmount(),
                        refund.getStatus(),
                        refund.getProviderRefundId(),
                        refund.getReason(),
                        refund.getProcessedAt()))
                .toList();
        return new PaymentResponse(
                payment.getId(),
                payment.getBookingId(),
                payment.getProvider(),
                payment.getProviderIntentId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getFailureReason(),
                payment.getPaidAt(),
                payment.getCreatedAt(),
                refunds);
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 300 ? value : value.substring(0, 300);
    }
}
