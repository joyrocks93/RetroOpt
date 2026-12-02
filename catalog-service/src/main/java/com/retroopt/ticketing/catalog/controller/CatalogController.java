package com.retroopt.ticketing.catalog.controller;

import com.retroopt.ticketing.catalog.api.CatalogDtos.EventSummaryResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.SeatMapResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.ShowDetailResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.ShowSummary;
import com.retroopt.ticketing.catalog.service.CatalogQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogQueryService catalogQueryService;

    public CatalogController(CatalogQueryService catalogQueryService) {
        this.catalogQueryService = catalogQueryService;
    }

    @GetMapping("/events")
    public List<EventSummaryResponse> listEvents(@RequestParam(required = false) String category) {
        return catalogQueryService.listActiveEvents(category);
    }

    @GetMapping("/events/{eventId}/shows")
    public List<ShowSummary> listShowsByEvent(@PathVariable UUID eventId) {
        return catalogQueryService.listShowsForEvent(eventId);
    }

    @GetMapping("/shows/{showId}")
    public ShowDetailResponse getShow(@PathVariable UUID showId) {
        return catalogQueryService.getShowDetails(showId);
    }

    @GetMapping("/shows/{showId}/seats")
    public SeatMapResponse getSeatMap(@PathVariable UUID showId) {
        return catalogQueryService.getSeatMap(showId);
    }
}
