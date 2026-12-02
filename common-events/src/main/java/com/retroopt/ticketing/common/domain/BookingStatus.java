package com.retroopt.ticketing.common.domain;

/**
 * Canonical booking state machine persisted in PostgreSQL (`bookings.status`).
 */
public enum BookingStatus {
    PENDING,
    CONFIRMED,
    FAILED,
    EXPIRED,
    CANCELLED
}
