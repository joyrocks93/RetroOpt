package com.retroopt.ticketing.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Emitted by payment-notification-worker once payment settles and the QR ticket artifact
 * is stored in Supabase Storage.
 */
public record PaymentSucceededEvent(
        UUID eventId,
        UUID bookingId,
        UUID userId,
        UUID showId,
        String paymentReference,
        BigDecimal amountPaid,
        String currency,
        String qrTicketPath,
        Instant occurredAt
) {
}
