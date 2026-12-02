package com.retroopt.ticketing.booking.domain;

import com.retroopt.ticketing.common.domain.SeatStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Seat inventory entity protected by JPA Optimistic Locking ({@code @Version}).
 *
 * <p><b>System Design Trade-off:</b> Relying on pessimistic DB row locks ({@code SELECT FOR UPDATE})
 * under flash-sale spikes exhausts the small Supavisor/HikariCP pool (max 5 connections).
 * Instead, {@code @Version} allows lock-free reads and fails fast at commit time if another
 * transaction modified the seat first. In Phase 2, Redisson distributed locks sit in front of
 * this layer to shed contention in Redis before hitting PostgreSQL.
 */
@Entity
@Table(name = "seats", schema = "public")
public class SeatEntity {

    @Id
    private UUID id;

    @Column(name = "show_id", nullable = false)
    private UUID showId;

    @Column(nullable = false, length = 64)
    private String section;

    @Column(name = "row_label", nullable = false, length = 16)
    private String rowLabel;

    @Column(name = "seat_number", nullable = false, length = 16)
    private String seatNumber;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SeatStatus status;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "locked_by_booking_id")
    private UUID lockedByBookingId;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SeatEntity() {
    }

    public void lockForBooking(UUID bookingId, Instant lockExpiry, Instant now) {
        if (this.status != SeatStatus.AVAILABLE) {
            throw new IllegalStateException(
                    "Seat " + section + "-" + rowLabel + seatNumber + " is not available (status=" + status + ")");
        }
        this.status = SeatStatus.LOCKED;
        this.lockedByBookingId = bookingId;
        this.lockedUntil = lockExpiry;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getShowId() {
        return showId;
    }

    public String getSection() {
        return section;
    }

    public String getRowLabel() {
        return rowLabel;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public SeatStatus getStatus() {
        return status;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public UUID getLockedByBookingId() {
        return lockedByBookingId;
    }

    public Long getVersion() {
        return version;
    }
}
