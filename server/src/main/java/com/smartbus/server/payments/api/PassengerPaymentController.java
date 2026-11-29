package com.smartbus.server.payments.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.payments.api.dto.CheckoutResponse;
import com.smartbus.server.payments.api.dto.PaymentResponse;
import com.smartbus.server.payments.application.PaymentService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger")
@PreAuthorize("isAuthenticated()")
public class PassengerPaymentController {

    private final PaymentService paymentService;

    public PassengerPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/bookings/{bookingId}/checkout")
    public ResponseEntity<ApiResponse<CheckoutResponse>> checkout(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID bookingId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(paymentService.checkout(userId(principal), bookingId), "Checkout started"));
    }

    @GetMapping("/bookings/{bookingId}/payment")
    public ApiResponse<PaymentResponse> payment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID bookingId) {
        return ApiResponse.ok(paymentService.getPayment(userId(principal), bookingId));
    }

    @PostMapping("/payments/{paymentId}/sandbox-confirm")
    public ApiResponse<PaymentResponse> sandboxConfirm(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID paymentId,
            @RequestParam(name = "outcome", defaultValue = "SUCCEEDED") String outcome,
            @RequestParam(name = "failureReason", required = false) String failureReason) {
        return ApiResponse.ok(paymentService.simulateSandbox(
                userId(principal), paymentId, outcome, failureReason), "Sandbox payment processed");
    }

    @PostMapping("/bookings/{bookingId}/refund")
    public ApiResponse<PaymentResponse> refund(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID bookingId,
            @RequestParam(name = "reason", required = false) String reason) {
        return ApiResponse.ok(paymentService.refund(userId(principal), bookingId, reason), "Refund issued");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
