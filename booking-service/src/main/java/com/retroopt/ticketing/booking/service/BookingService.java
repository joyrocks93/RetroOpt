package com.retroopt.ticketing.booking.service;

import com.retroopt.ticketing.booking.api.BookingDtos.BookingResponse;
import com.retroopt.ticketing.booking.api.BookingDtos.CreateBookingRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Coordinates booking creation outside the Spring {@code @Transactional} proxy so
 * commit-time {@link ObjectOptimisticLockingFailureException} and database constraint
 * violations are cleanly translated into HTTP 409 conflict responses.
 */
@Service
public class BookingService {

    private final BookingPersistenceService persistenceService;

    public BookingService(BookingPersistenceService persistenceService) {
        this.persistenceService = persistenceService;
    }

    public BookingResponse createBooking(CreateBookingRequest request, String idempotencyKey) {
        try {
            return persistenceService.reserveSeats(request, idempotencyKey);
        } catch (ObjectOptimisticLockingFailureException ex) {
            throw new ConcurrentBookingConflictException(
                    "Selected seat was modified concurrently by another booking request. Please retry.", ex);
        } catch (DataIntegrityViolationException ex) {
            throw new ConcurrentBookingConflictException(
                    "Seat allocation conflict detected by database constraint.", ex);
        }
    }

    public BookingResponse getBooking(UUID bookingId) {
        return persistenceService.getBooking(bookingId);
    }
}
