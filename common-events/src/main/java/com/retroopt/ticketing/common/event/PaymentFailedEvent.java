package com.retroopt.ticketing.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Emitted by payment-notification-worker when payment fails or rejects, triggering
 * compensating seat release in booking-service.
 */
public record PaymentFailedEvent(
        UUID eventId,
        UUID bookingId,
        UUID userId,
        UUID showId,
        String failureReason,
        Instant occurredAt
) {
}
