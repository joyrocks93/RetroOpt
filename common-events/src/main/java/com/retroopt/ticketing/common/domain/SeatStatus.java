package com.retroopt.ticketing.common.domain;

/**
 * Canonical seat lifecycle states persisted in PostgreSQL (`seats.status`).
 */
public enum SeatStatus {
    AVAILABLE,
    LOCKED,
    BOOKED
}
