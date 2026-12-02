package com.retroopt.ticketing.catalog.repository;

import com.retroopt.ticketing.catalog.domain.ShowEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShowRepository extends JpaRepository<ShowEntity, UUID> {

    @EntityGraph(attributePaths = {"event", "venue"})
    Optional<ShowEntity> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {"venue"})
    List<ShowEntity> findByEventIdOrderByStartsAtAsc(UUID eventId);
}
