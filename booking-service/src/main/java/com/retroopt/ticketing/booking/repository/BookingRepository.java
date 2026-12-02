package com.retroopt.ticketing.booking.repository;

import com.retroopt.ticketing.booking.domain.BookingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<BookingEntity, UUID> {

    Optional<BookingEntity> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);
}
