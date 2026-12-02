package com.retroopt.ticketing.catalog.api;

import com.retroopt.ticketing.common.domain.SeatStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record EventSummaryResponse(
            UUID id,
            String title,
            String category,
            String description,
            Integer durationMinutes,
            String status
    ) {
    }

    public record VenueSummary(
            UUID id,
            String name,
            String city,
            String address,
            Integer totalCapacity
    ) {
    }

    public record ShowSummary(
            UUID id,
            UUID eventId,
            String venueName,
            String city,
            Instant startsAt,
            Instant endsAt,
            BigDecimal basePrice,
            String currency,
            String status
    ) {
    }

    public record ShowDetailResponse(
            UUID id,
            EventSummaryResponse event,
            VenueSummary venue,
            Instant startsAt,
            Instant endsAt,
            BigDecimal basePrice,
            String currency,
            String status
    ) {
    }

    public record SeatDto(
            UUID id,
            String section,
            String rowLabel,
            String seatNumber,
            BigDecimal price,
            SeatStatus status
    ) {
    }

    public record SeatMapResponse(
            UUID showId,
            int totalSeats,
            long availableSeats,
            long lockedSeats,
            long bookedSeats,
            List<SeatDto> seats
    ) {
    }
}
