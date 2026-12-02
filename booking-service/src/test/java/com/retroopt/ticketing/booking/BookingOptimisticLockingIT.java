package com.retroopt.ticketing.booking;

import com.retroopt.ticketing.booking.api.BookingDtos.BookingResponse;
import com.retroopt.ticketing.booking.api.BookingDtos.CreateBookingRequest;
import com.retroopt.ticketing.booking.domain.SeatEntity;
import com.retroopt.ticketing.booking.repository.SeatInventoryRepository;
import com.retroopt.ticketing.booking.service.BookingService;
import com.retroopt.ticketing.booking.service.ConcurrentBookingConflictException;
import com.retroopt.ticketing.booking.service.SeatUnavailableException;
import com.retroopt.ticketing.common.domain.BookingStatus;
import com.retroopt.ticketing.common.domain.SeatStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies Phase 1 requirements against a real PostgreSQL container initialized with
 * the exact Supabase migration SQL and seed data:
 * 1. Hibernate `ddl-auto=validate` matches the Supabase schema cleanly.
 * 2. Concurrent booking attempts for the same seat produce zero double-bookings.
 * 3. Simultaneous transaction updates on the same SeatEntity version trigger OptimisticLockingFailureException.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class BookingOptimisticLockingIT {

    private static final UUID FLASH_SALE_SHOW_ID = UUID.fromString("33333333-3333-3333-3333-333333333301");

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("postgres")
            .withUsername("postgres")
            .withPassword("postgres")
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../supabase/migrations/20261203000001_initial_schema.sql"),
                    "/docker-entrypoint-initdb.d/01_schema.sql")
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../supabase/seed.sql"),
                    "/docker-entrypoint-initdb.d/02_seed.sql");

    @DynamicPropertySource
    static void registerDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private BookingService bookingService;

    @Autowired
    private SeatInventoryRepository seatInventoryRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void concurrentBookingsForSameSeatNeverDoubleBook() throws Exception {
        UUID contestedSeatId = jdbcTemplate.queryForObject(
                "SELECT id FROM public.seats WHERE show_id = ? AND row_label = 'A' AND seat_number = '1'",
                UUID.class,
                FLASH_SALE_SHOW_ID);
        assertThat(contestedSeatId).isNotNull();

        int contenders = 10;
        CountDownLatch ready = new CountDownLatch(contenders);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        try (ExecutorService executor = Executors.newFixedThreadPool(contenders)) {
            List<Future<Void>> futures = new ArrayList<>();
            for (int i = 0; i < contenders; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        BookingResponse response = bookingService.createBooking(
                                new CreateBookingRequest(UUID.randomUUID(), FLASH_SALE_SHOW_ID, List.of(contestedSeatId)),
                                null);
                        assertThat(response.status()).isEqualTo(BookingStatus.PENDING);
                        successes.incrementAndGet();
                    } catch (ConcurrentBookingConflictException | SeatUnavailableException ex) {
                        conflicts.incrementAndGet();
                    }
                    return null;
                }));
            }

            ready.await();
            start.countDown();
            for (Future<Void> future : futures) {
                future.get();
            }
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(contenders - 1);

        Integer activeAllocations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM public.booking_seats WHERE seat_id = ? AND is_active = TRUE",
                Integer.class,
                contestedSeatId);
        assertThat(activeAllocations).isEqualTo(1);

        String seatStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM public.seats WHERE id = ?",
                String.class,
                contestedSeatId);
        assertThat(seatStatus).isEqualTo(SeatStatus.LOCKED.name());
    }

    @Test
    void simultaneousEntityUpdatesThrowOptimisticLockingFailureException() throws Exception {
        UUID seatId = jdbcTemplate.queryForObject(
                "SELECT id FROM public.seats WHERE show_id = ? AND row_label = 'A' AND seat_number = '2'",
                UUID.class,
                FLASH_SALE_SHOW_ID);
        assertThat(seatId).isNotNull();

        // Force both transactions to load the exact same SeatEntity version before either commits.
        CyclicBarrier bothLoaded = new CyclicBarrier(2);
        AtomicInteger optimisticFailures = new AtomicInteger();
        AtomicInteger commits = new AtomicInteger();

        Callable<Void> task = () -> {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    SeatEntity seat = seatInventoryRepository.findById(seatId).orElseThrow();
                    try {
                        bothLoaded.await();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                    Instant now = Instant.now();
                    seat.lockForBooking(UUID.randomUUID(), now.plusSeconds(600), now);
                    seatInventoryRepository.saveAndFlush(seat);
                });
                commits.incrementAndGet();
            } catch (ObjectOptimisticLockingFailureException ex) {
                optimisticFailures.incrementAndGet();
            }
            return null;
        };

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Void> f1 = executor.submit(task);
            Future<Void> f2 = executor.submit(task);
            f1.get();
            f2.get();
        }

        assertThat(commits.get()).isEqualTo(1);
        assertThat(optimisticFailures.get()).isEqualTo(1);
    }
}
