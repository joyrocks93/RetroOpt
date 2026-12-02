package com.retroopt.ticketing.booking.domain;

import com.retroopt.ticketing.common.domain.BookingStatus;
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

@Entity
@Table(name = "bookings", schema = "public")
public class BookingEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "show_id", nullable = false)
    private UUID showId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private BookingStatus status;

    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "qr_ticket_path", length = 512)
    private String qrTicketPath;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BookingEntity() {
    }

    public static BookingEntity createPending(
            UUID id,
            UUID userId,
            UUID showId,
            BigDecimal totalAmount,
            String currency,
            String idempotencyKey,
            Instant expiresAt,
            Instant now) {
        BookingEntity booking = new BookingEntity();
        booking.id = id;
        booking.userId = userId;
        booking.showId = showId;
        booking.status = BookingStatus.PENDING;
        booking.totalAmount = totalAmount;
        booking.currency = currency;
        booking.idempotencyKey = idempotencyKey;
        booking.expiresAt = expiresAt;
        booking.createdAt = now;
        booking.updatedAt = now;
        return booking;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getShowId() {
        return showId;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getQrTicketPath() {
        return qrTicketPath;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
