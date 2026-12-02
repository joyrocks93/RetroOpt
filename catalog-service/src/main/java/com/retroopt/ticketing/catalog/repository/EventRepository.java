package com.retroopt.ticketing.catalog.repository;

import com.retroopt.ticketing.catalog.domain.EventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EventRepository extends JpaRepository<EventEntity, UUID> {

    List<EventEntity> findByStatusOrderByCreatedAtDesc(String status);

    List<EventEntity> findByStatusAndCategoryIgnoreCaseOrderByCreatedAtDesc(String status, String category);
}
