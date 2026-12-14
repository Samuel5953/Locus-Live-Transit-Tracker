package com.smartbus.server.booking.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.booking.api.dto.BookingRequest;
import com.smartbus.server.booking.api.dto.BookingResponse;
import com.smartbus.server.booking.api.dto.TripSeatResponse;
import com.smartbus.server.booking.application.BookingService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger")
public class PassengerBookingController {

    private final BookingService bookingService;

    public PassengerBookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/bookings")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BookingResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody BookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(bookingService.create(userId(principal), request), "Booking created"));
    }

    @GetMapping("/bookings")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<BookingResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(bookingService.list(userId(principal)));
    }

    @GetMapping("/bookings/{bookingId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<BookingResponse> get(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID bookingId) {
        return ApiResponse.ok(bookingService.get(userId(principal), bookingId));
    }

    @PostMapping("/bookings/{bookingId}/confirm")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<BookingResponse> confirm(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID bookingId) {
        return ApiResponse.ok(bookingService.confirm(userId(principal), bookingId), "Booking confirmed");
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<BookingResponse> cancel(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID bookingId,
            @RequestParam(name = "reason", required = false) String reason) {
        return ApiResponse.ok(bookingService.cancel(userId(principal), bookingId, reason), "Booking cancelled");
    }

    @GetMapping("/trips/{tripId}/seats")
    public ApiResponse<List<TripSeatResponse>> seats(@PathVariable UUID tripId) {
        return ApiResponse.ok(bookingService.seatsForTrip(tripId));
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
