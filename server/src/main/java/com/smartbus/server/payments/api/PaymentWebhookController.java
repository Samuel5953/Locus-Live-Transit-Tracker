package com.smartbus.server.payments.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.payments.api.dto.PaymentResponse;
import com.smartbus.server.payments.application.PaymentService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/webhook")
public class PaymentWebhookController {

    private final PaymentService paymentService;

    public PaymentWebhookController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/{provider}")
    public ApiResponse<PaymentResponse> handle(
            @PathVariable String provider,
            @RequestHeader(name = "X-Payment-Signature", required = false) String signature,
            @RequestBody String payload) {
        return ApiResponse.ok(paymentService.handleWebhook(provider, payload, signature));
    }
}
