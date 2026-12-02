package com.retroopt.ticketing.booking.repository;

import com.retroopt.ticketing.booking.domain.ShowRefEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ShowRefRepository extends JpaRepository<ShowRefEntity, UUID> {
}
