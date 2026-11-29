package com.smartbus.server.booking.api.dto;

public record TripSeatResponse(
        String seatNumber,
        String seatType,
        String status) {
}
