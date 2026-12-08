package com.smartbus.server.feedback.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.feedback.api.dto.FeedbackResponse;
import com.smartbus.server.feedback.api.dto.FeedbackSummaryResponse;
import com.smartbus.server.feedback.application.FeedbackService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator/feedback")
@PreAuthorize("hasRole('OPERATOR')")
public class OperatorFeedbackController {

    private final FeedbackService feedbackService;

    public OperatorFeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @GetMapping
    public ApiResponse<List<FeedbackResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(feedbackService.listForOperator(userId(principal)));
    }

    @GetMapping("/summary")
    public ApiResponse<FeedbackSummaryResponse> summary(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(feedbackService.summaryForOperator(userId(principal)));
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
