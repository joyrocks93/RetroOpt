package com.retroopt.ticketing.catalog.repository;

import com.retroopt.ticketing.catalog.domain.SeatEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SeatRepository extends JpaRepository<SeatEntity, UUID> {

    @Query("""
            SELECT s FROM SeatEntity s
            WHERE s.showId = :showId
            ORDER BY s.section ASC, s.rowLabel ASC, LENGTH(s.seatNumber) ASC, s.seatNumber ASC
            """)
    List<SeatEntity> findOrderedByShowId(@Param("showId") UUID showId);
}
