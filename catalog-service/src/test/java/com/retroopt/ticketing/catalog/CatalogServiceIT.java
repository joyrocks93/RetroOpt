package com.retroopt.ticketing.catalog;

import com.retroopt.ticketing.catalog.api.CatalogDtos.EventSummaryResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.SeatMapResponse;
import com.retroopt.ticketing.catalog.api.CatalogDtos.ShowDetailResponse;
import com.retroopt.ticketing.catalog.service.CatalogQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class CatalogServiceIT {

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
    private CatalogQueryService catalogQueryService;

    @Test
    void validatesSchemaAndLoadsSeededFlashSaleSeatMap() {
        List<EventSummaryResponse> events = catalogQueryService.listActiveEvents(null);
        assertThat(events).hasSize(2);

        ShowDetailResponse show = catalogQueryService.getShowDetails(FLASH_SALE_SHOW_ID);
        assertThat(show.venue().city()).isEqualTo("Mumbai");

        SeatMapResponse seatMap = catalogQueryService.getSeatMap(FLASH_SALE_SHOW_ID);
        assertThat(seatMap.totalSeats()).isEqualTo(50);
        assertThat(seatMap.availableSeats()).isEqualTo(50);
        assertThat(seatMap.bookedSeats()).isZero();
    }
}
