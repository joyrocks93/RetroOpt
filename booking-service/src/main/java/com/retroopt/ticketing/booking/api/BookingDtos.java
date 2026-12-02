package com.retroopt.ticketing.booking.api;

import com.retroopt.ticketing.common.domain.BookingStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BookingDtos {

    private BookingDtos() {
    }

    public record CreateBookingRequest(
            @NotNull(message = "userId is required")
            UUID userId,

            @NotNull(message = "showId is required")
            UUID showId,

            @NotEmpty(message = "At least one seatId must be selected")
            @Size(max = 10, message = "Maximum 10 seats allowed per booking")
            List<@NotNull UUID> seatIds
    ) {
    }

    public record BookedSeatResponse(
            UUID seatId,
            BigDecimal pricePaid,
            boolean active
    ) {
    }

    public record BookingResponse(
            UUID bookingId,
            UUID userId,
            UUID showId,
            BookingStatus status,
            BigDecimal totalAmount,
            String currency,
            Instant expiresAt,
            Instant createdAt,
            List<BookedSeatResponse> seats
    ) {
    }
}
