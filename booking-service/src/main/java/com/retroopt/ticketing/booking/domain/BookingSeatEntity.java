package com.retroopt.ticketing.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "booking_seats", schema = "public")
public class BookingSeatEntity {

    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "seat_id", nullable = false)
    private UUID seatId;

    @Column(name = "show_id", nullable = false)
    private UUID showId;

    @Column(name = "price_paid", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePaid;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected BookingSeatEntity() {
    }

    public static BookingSeatEntity createActive(
            UUID bookingId,
            UUID seatId,
            UUID showId,
            BigDecimal pricePaid,
            Instant now) {
        BookingSeatEntity entity = new BookingSeatEntity();
        entity.id = UUID.randomUUID();
        entity.bookingId = bookingId;
        entity.seatId = seatId;
        entity.showId = showId;
        entity.pricePaid = pricePaid;
        entity.active = true;
        entity.createdAt = now;
        return entity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getSeatId() {
        return seatId;
    }

    public UUID getShowId() {
        return showId;
    }

    public BigDecimal getPricePaid() {
        return pricePaid;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
