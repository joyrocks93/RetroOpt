package com.retroopt.ticketing.booking;

import com.retroopt.ticketing.booking.api.BookingDtos.CreateBookingRequest;
import com.retroopt.ticketing.booking.service.BookingPersistenceService;
import com.retroopt.ticketing.booking.service.BookingService;
import com.retroopt.ticketing.booking.service.ConcurrentBookingConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingServiceUnitTest {

    @Test
    void translatesOptimisticLockingFailureIntoConflictException() {
        BookingPersistenceService persistenceService = mock(BookingPersistenceService.class);
        when(persistenceService.reserveSeats(any(), isNull()))
                .thenThrow(new ObjectOptimisticLockingFailureException("SeatEntity", UUID.randomUUID()));

        BookingService service = new BookingService(persistenceService);
        CreateBookingRequest request = new CreateBookingRequest(
                UUID.randomUUID(), UUID.randomUUID(), List.of(UUID.randomUUID()));

        assertThatThrownBy(() -> service.createBooking(request, null))
                .isInstanceOf(ConcurrentBookingConflictException.class)
                .hasMessageContaining("concurrently");
    }

    @Test
    void translatesUniqueConstraintViolationIntoConflictException() {
        BookingPersistenceService persistenceService = mock(BookingPersistenceService.class);
        when(persistenceService.reserveSeats(any(), isNull()))
                .thenThrow(new DataIntegrityViolationException("uq_booking_seats_active_seat"));

        BookingService service = new BookingService(persistenceService);
        CreateBookingRequest request = new CreateBookingRequest(
                UUID.randomUUID(), UUID.randomUUID(), List.of(UUID.randomUUID()));

        assertThatThrownBy(() -> service.createBooking(request, null))
                .isInstanceOf(ConcurrentBookingConflictException.class);
    }
}
