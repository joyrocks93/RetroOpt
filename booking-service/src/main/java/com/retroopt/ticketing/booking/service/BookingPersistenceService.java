package com.retroopt.ticketing.booking.service;

import com.retroopt.ticketing.booking.api.BookingDtos.BookedSeatResponse;
import com.retroopt.ticketing.booking.api.BookingDtos.BookingResponse;
import com.retroopt.ticketing.booking.api.BookingDtos.CreateBookingRequest;
import com.retroopt.ticketing.booking.domain.BookingEntity;
import com.retroopt.ticketing.booking.domain.BookingSeatEntity;
import com.retroopt.ticketing.booking.domain.SeatEntity;
import com.retroopt.ticketing.booking.domain.ShowRefEntity;
import com.retroopt.ticketing.booking.repository.BookingRepository;
import com.retroopt.ticketing.booking.repository.BookingSeatRepository;
import com.retroopt.ticketing.booking.repository.SeatInventoryRepository;
import com.retroopt.ticketing.booking.repository.ShowRefRepository;
import com.retroopt.ticketing.common.domain.SeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Transactional boundary for seat reservation and booking persistence.
 *
 * <p><b>System Design Trade-off (Layer 2 Concurrency Control):</b>
 * Every {@link SeatEntity} carries a JPA {@code @Version} column. When two concurrent requests
 * read the same seat at version {@code v}, Hibernate executes
 * {@code UPDATE seats SET status = 'LOCKED', version = v + 1 WHERE id = ? AND version = v}.
 * Only one transaction matches {@code version = v}; the loser receives 0 updated rows and
 * Hibernate throws {@code ObjectOptimisticLockingFailureException}. Even if an edge case
 * bypasses optimistic checks, PostgreSQL's partial unique index
 * {@code uq_booking_seats_active_seat} rejects any duplicate active reservation.
 */
@Service
public class BookingPersistenceService {

    private final ShowRefRepository showRefRepository;
    private final SeatInventoryRepository seatInventoryRepository;
    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final Duration holdTtl;

    public BookingPersistenceService(
            ShowRefRepository showRefRepository,
            SeatInventoryRepository seatInventoryRepository,
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            @Value("${booking.hold-ttl:10m}") Duration holdTtl) {
        this.showRefRepository = showRefRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.holdTtl = holdTtl;
    }

    @Transactional
    public BookingResponse reserveSeats(CreateBookingRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = bookingRepository.findByUserIdAndIdempotencyKey(request.userId(), idempotencyKey.trim());
            if (existing.isPresent()) {
                return toResponse(existing.get(), bookingSeatRepository.findByBookingIdOrderByCreatedAtAsc(existing.get().getId()));
            }
        }

        ShowRefEntity show = showRefRepository.findById(request.showId())
                .orElseThrow(() -> new NoSuchElementException("Show not found: " + request.showId()));

        if (!"ON_SALE".equalsIgnoreCase(show.getStatus())) {
            throw new SeatUnavailableException("Show is not open for booking (status=" + show.getStatus() + ")");
        }

        // Canonical sorted unique seat IDs prevent lock-ordering anomalies across multi-seat requests.
        List<UUID> distinctSortedSeatIds = request.seatIds().stream()
                .distinct()
                .sorted()
                .toList();

        List<SeatEntity> seats = seatInventoryRepository.findAllByShowIdAndIdInOrderByIdAsc(
                request.showId(), distinctSortedSeatIds);

        if (seats.size() != distinctSortedSeatIds.size()) {
            throw new NoSuchElementException("One or more requested seats do not belong to show " + request.showId());
        }

        Instant now = Instant.now();
        Instant expiresAt = now.plus(holdTtl);

        for (SeatEntity seat : seats) {
            if (seat.getStatus() != SeatStatus.AVAILABLE) {
                throw new SeatUnavailableException(
                        "Seat " + seat.getSection() + "-" + seat.getRowLabel() + seat.getSeatNumber()
                                + " is currently " + seat.getStatus());
            }
        }

        BigDecimal totalAmount = seats.stream()
                .map(SeatEntity::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        UUID bookingId = UUID.randomUUID();
        String normalizedKey = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.trim();

        BookingEntity booking = BookingEntity.createPending(
                bookingId,
                request.userId(),
                request.showId(),
                totalAmount,
                show.getCurrency(),
                normalizedKey,
                expiresAt,
                now);
        bookingRepository.saveAndFlush(booking);

        for (SeatEntity seat : seats) {
            seat.lockForBooking(bookingId, expiresAt, now);
        }
        // Flush immediately inside the transaction so @Version conflicts surface deterministically.
        seatInventoryRepository.saveAllAndFlush(seats);

        List<BookingSeatEntity> bookingSeats = seats.stream()
                .map(seat -> BookingSeatEntity.createActive(
                        bookingId,
                        seat.getId(),
                        request.showId(),
                        seat.getPrice(),
                        now))
                .toList();
        bookingSeatRepository.saveAllAndFlush(bookingSeats);

        return toResponse(booking, bookingSeats);
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(UUID bookingId) {
        BookingEntity booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NoSuchElementException("Booking not found: " + bookingId));
        List<BookingSeatEntity> seats = bookingSeatRepository.findByBookingIdOrderByCreatedAtAsc(bookingId);
        return toResponse(booking, seats);
    }

    private static BookingResponse toResponse(BookingEntity booking, List<BookingSeatEntity> bookingSeats) {
        List<BookedSeatResponse> seatResponses = bookingSeats.stream()
                .map(bs -> new BookedSeatResponse(bs.getSeatId(), bs.getPricePaid(), bs.isActive()))
                .toList();

        return new BookingResponse(
                booking.getId(),
                booking.getUserId(),
                booking.getShowId(),
                booking.getStatus(),
                booking.getTotalAmount(),
                booking.getCurrency(),
                booking.getExpiresAt(),
                booking.getCreatedAt(),
                seatResponses);
    }
}
