package com.smartbus.server.planner.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.planner.api.dto.JourneyPlanResponse;
import com.smartbus.server.planner.application.JourneyPlannerService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger/journeys")
@PreAuthorize("isAuthenticated()")
public class PassengerPlannerController {

    private final JourneyPlannerService journeyPlannerService;

    public PassengerPlannerController(JourneyPlannerService journeyPlannerService) {
        this.journeyPlannerService = journeyPlannerService;
    }

    @GetMapping
    public ApiResponse<List<JourneyPlanResponse>> plan(
            @RequestParam UUID originStopId,
            @RequestParam UUID destinationStopId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Integer maxTransfers) {
        return ApiResponse.ok(journeyPlannerService.plan(
                originStopId, destinationStopId, date, maxTransfers));
    }
}
