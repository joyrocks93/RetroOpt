package com.retroopt.ticketing.booking.repository;

import com.retroopt.ticketing.booking.domain.BookingSeatEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingSeatRepository extends JpaRepository<BookingSeatEntity, UUID> {

    List<BookingSeatEntity> findByBookingIdOrderByCreatedAtAsc(UUID bookingId);
}
