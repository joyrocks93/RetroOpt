package com.retroopt.ticketing.catalog.service;

import com.retroopt.ticketing.catalog.api.CatalogDtos.EventSummaryResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.SeatDto;
import com.retroopt.ticketing.catalog.api.CatalogDtos.SeatMapResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.ShowDetailResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.ShowSummary;
import com.retroopt.ticketing.catalog.api.CatalogDtos.VenueSummary;
import com.retroopt.ticketing.catalog.domain.EventEntity;
import com.retroopt.ticketing.catalog.domain.SeatEntity;
import com.retroopt.ticketing.catalog.domain.ShowEntity;
import com.retroopt.ticketing.catalog.repository.EventRepository;
import com.retroopt.ticketing.catalog.repository.SeatRepository;
import com.retroopt.ticketing.catalog.repository.ShowRepository;
import com.retroopt.ticketing.common.domain.SeatStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CatalogQueryService {

    private final EventRepository eventRepository;
    private final ShowRepository showRepository;
    private final SeatRepository seatRepository;

    public CatalogQueryService(
            EventRepository eventRepository,
            ShowRepository showRepository,
            SeatRepository seatRepository) {
        this.eventRepository = eventRepository;
        this.showRepository = showRepository;
        this.seatRepository = seatRepository;
    }

    public List<EventSummaryResponse> listActiveEvents(String category) {
        List<EventEntity> events = (category == null || category.isBlank())
                ? eventRepository.findByStatusOrderByCreatedAtDesc("ACTIVE")
                : eventRepository.findByStatusAndCategoryIgnoreCaseOrderByCreatedAtDesc("ACTIVE", category.trim());

        return events.stream()
                .map(CatalogQueryService::toEventSummary)
                .toList();
    }

    public List<ShowSummary> listShowsForEvent(UUID eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new NoSuchElementException("Event not found: " + eventId);
        }
        return showRepository.findByEventIdOrderByStartsAtAsc(eventId).stream()
                .map(show -> new ShowSummary(
                        show.getId(),
                        eventId,
                        show.getVenue().getName(),
                        show.getVenue().getCity(),
                        show.getStartsAt(),
                        show.getEndsAt(),
                        show.getBasePrice(),
                        show.getCurrency(),
                        show.getStatus()))
                .toList();
    }

    public ShowDetailResponse getShowDetails(UUID showId) {
        ShowEntity show = showRepository.findWithDetailsById(showId)
                .orElseThrow(() -> new NoSuchElementException("Show not found: " + showId));

        return new ShowDetailResponse(
                show.getId(),
                toEventSummary(show.getEvent()),
                new VenueSummary(
                        show.getVenue().getId(),
                        show.getVenue().getName(),
                        show.getVenue().getCity(),
                        show.getVenue().getAddress(),
                        show.getVenue().getTotalCapacity()),
                show.getStartsAt(),
                show.getEndsAt(),
                show.getBasePrice(),
                show.getCurrency(),
                show.getStatus());
    }

    public SeatMapResponse getSeatMap(UUID showId) {
        if (!showRepository.existsById(showId)) {
            throw new NoSuchElementException("Show not found: " + showId);
        }
        List<SeatEntity> seats = seatRepository.findOrderedByShowId(showId);

        long available = 0;
        long locked = 0;
        long booked = 0;
        for (SeatEntity seat : seats) {
            if (seat.getStatus() == SeatStatus.AVAILABLE) {
                available++;
            } else if (seat.getStatus() == SeatStatus.LOCKED) {
                locked++;
            } else if (seat.getStatus() == SeatStatus.BOOKED) {
                booked++;
            }
        }

        List<SeatDto> seatDtos = seats.stream()
                .map(seat -> new SeatDto(
                        seat.getId(),
                        seat.getSection(),
                        seat.getRowLabel(),
                        seat.getSeatNumber(),
                        seat.getPrice(),
                        seat.getStatus()))
                .toList();

        return new SeatMapResponse(showId, seats.size(), available, locked, booked, seatDtos);
    }

    private static EventSummaryResponse toEventSummary(EventEntity event) {
        return new EventSummaryResponse(
                event.getId(),
                event.getTitle(),
                event.getCategory(),
                event.getDescription(),
                event.getDurationMinutes(),
                event.getStatus());
    }
}
