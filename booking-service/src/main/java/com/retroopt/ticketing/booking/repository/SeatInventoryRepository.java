package com.retroopt.ticketing.booking.repository;

import com.retroopt.ticketing.booking.domain.SeatEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SeatInventoryRepository extends JpaRepository<SeatEntity, UUID> {

    List<SeatEntity> findAllByShowIdAndIdInOrderByIdAsc(UUID showId, Collection<UUID> ids);
}
