package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyV2Round16HttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Open and closed Google fallback hits clip name and address before matching")
    void fallbackClipsNameAndAddressForOpenAndClosedHits() throws Exception {
        String longName = "Pousada Recanto das Hortensias no Vale Encantado Gramado Extra";
        String clippedName = longName.substring(0, 50);
        String longAddress =
                "Avenida das Hortensias numero 12345 bairro Planalto Gramado Rio Grande do Sul Brasil 95670000 complemento fundos";
        String clippedAddress = longAddress.substring(0, 100);
        insertPlace("Open Clip Neighbor", -29.221, -50.721, true, false, 0.8);
        Long openOsm =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES (?, ?, -29.221, -50.721, 'OSM', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class,
                        clippedName,
                        clippedAddress);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name(longName)
                                                .address(longAddress)
                                                .googlePlaceId("ChIJ-open-clip")
                                                .latitude(-29.221)
                                                .longitude(-50.721)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.221")
                                .param("longitude", "-50.721")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertEquals(
                "ChIJ-open-clip",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        openOsm));
        assertEquals(
                clippedAddress,
                jdbcTemplate.queryForObject(
                        "SELECT address FROM registration.place WHERE id = ?",
                        String.class,
                        openOsm));

        insertPlace("Closed Clip Neighbor", -29.231, -50.731, true, false, 0.8);
        Long closedOsm =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES (?, ?, -29.231, -50.731, 'OSM', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class,
                        clippedName,
                        clippedAddress);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name(longName)
                                                .address(longAddress)
                                                .googlePlaceId("ChIJ-closed-clip")
                                                .latitude(-29.231)
                                                .longitude(-50.731)
                                                .permanentlyClosed(true)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.231")
                                .param("longitude", "-50.731")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        closedOsm));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-closed-clip' AND id <> ?",
                        Integer.class,
                        closedOsm));
    }

    @Test
    @DisplayName("A new open Google fallback row stores the clipped name and address")
    void newOpenFallbackRowStoresClippedNameAndAddress() throws Exception {
        String longName = "Cafe Colonial das Hortensias Gramado Serra Gaucha Extra Long";
        String longAddress =
                "Rua Coberta 9999 centro historico Gramado Rio Grande do Sul Brasil CEP 95670000 loja 12 fundos bloco B";
        insertPlace("Clip Persist Neighbor", -29.241, -50.741, true, false, 0.8);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name(longName)
                                                .address(longAddress)
                                                .googlePlaceId("ChIJ-new-clip")
                                                .latitude(-29.241)
                                                .longitude(-50.741)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.241")
                                .param("longitude", "-50.741")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertEquals(
                longName.substring(0, 50),
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.place WHERE google_place_id = 'ChIJ-new-clip'",
                        String.class));
        assertEquals(
                longAddress.substring(0, 100),
                jdbcTemplate.queryForObject(
                        "SELECT address FROM registration.place WHERE google_place_id = 'ChIJ-new-clip'",
                        String.class));
    }
}
