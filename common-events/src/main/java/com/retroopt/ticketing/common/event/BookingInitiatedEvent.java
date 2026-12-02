package com.retroopt.ticketing.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Emitted by booking-service after seats are locked in PostgreSQL (`LOCKED`) and a `PENDING`
 * booking record is committed. Consumed by payment-notification-worker to settle payment.
 */
public record BookingInitiatedEvent(
        UUID eventId,
        UUID bookingId,
        UUID userId,
        UUID showId,
        List<UUID> seatIds,
        BigDecimal totalAmount,
        String currency,
        Instant expiresAt,
        Instant occurredAt
) {
}
