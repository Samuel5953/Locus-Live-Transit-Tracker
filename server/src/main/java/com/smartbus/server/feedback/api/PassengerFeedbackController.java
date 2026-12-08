package com.smartbus.server.feedback.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.feedback.api.dto.FeedbackRequest;
import com.smartbus.server.feedback.api.dto.FeedbackResponse;
import com.smartbus.server.feedback.application.FeedbackService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger/feedback")
@PreAuthorize("isAuthenticated()")
public class PassengerFeedbackController {

    private final FeedbackService feedbackService;

    public PassengerFeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<FeedbackResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody FeedbackRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(feedbackService.create(userId(principal), request), "Feedback submitted"));
    }

    @GetMapping
    public ApiResponse<List<FeedbackResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(feedbackService.listMine(userId(principal)));
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
