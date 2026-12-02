package com.retroopt.ticketing.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Emitted when a PENDING booking exceeds its 10-minute lock TTL without settlement,
 * releasing held seats back to AVAILABLE.
 */
public record BookingExpiredEvent(
        UUID eventId,
        UUID bookingId,
        UUID showId,
        String reason,
        Instant occurredAt
) {
}
