package com.retroopt.ticketing.booking.service;

public class ConcurrentBookingConflictException extends RuntimeException {

    public ConcurrentBookingConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
