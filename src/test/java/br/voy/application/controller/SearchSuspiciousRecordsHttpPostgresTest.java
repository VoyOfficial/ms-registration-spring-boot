package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class SearchSuspiciousRecordsHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    private static final double LATITUDE = -29.3746;
    private static final double LONGITUDE = -50.8764;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void cleanPlaces() {
        jdbcTemplate.execute("TRUNCATE registration.place CASCADE");
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    @Test
    @DisplayName("Must rank high volume ahead of closer perfect low volume")
    void mostRatedPrefersHighVolumeOverCloserPerfectLowVolume() throws Exception {
        insertSearchPlace(
                "gp-low", "Closer Spot", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        insertSearchPlace(
                "gp-high",
                "Farther Spot",
                4.5f,
                1316,
                LATITUDE + 0.01,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);

        JsonNode places = search("spot", "Mais avaliados", null);

        assertEquals(List.of("Farther Spot", "Closer Spot"), names(places));
    }

    @Test
    @DisplayName("Must collapse the same normalized name within fifty meters")
    void sameNormalizedNameWithinFiftyMetersCollapsesToHighestVolume() throws Exception {
        insertSearchPlace(
                "gp-low", "Cafe Banca", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        insertSearchPlace(
                "gp-high",
                "Cafe Banca",
                4.5f,
                1316,
                LATITUDE + 0.00004,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);

        JsonNode places = search("cafe", null, null);

        assertEquals(1, places.size());
        assertEquals("gp-high", places.get(0).path("googlePlaceId").asText());
    }

    @Test
    @DisplayName("Must not return a collapsed Google place id on the next page")
    void collapsedGooglePlaceIdDoesNotReturnOnNextPage() throws Exception {
        insertSearchPlace(
                "gp-low", "Cafe Banca", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        insertSearchPlace(
                "gp-high",
                "Cafe Banca",
                4.5f,
                1316,
                LATITUDE + 0.00004,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);
        for (int index = 0; index < 20; index++) {
            insertSearchPlace(
                    "gp-extra-" + index,
                    "Cafe Extra " + index,
                    4.0f,
                    20,
                    LATITUDE + 0.001,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }

        JsonNode firstBody = searchBody("cafe", null);
        String token = requireToken(firstBody);
        JsonNode second = search("cafe", null, token);
        List<String> secondIds = ids(second);
        assertTrue(secondIds.stream().noneMatch("gp-low"::equals));
        assertTrue(ids(firstBody.path("places")).stream().noneMatch("gp-low"::equals));
        assertTrue(secondIds.stream().anyMatch(id -> id.startsWith("gp-extra-")));
    }

    @Test
    @DisplayName("Must keep the same first page when a Google pair crosses the page boundary")
    void googlePairCrossingPageBoundaryKeepsSameFirstPageForEitherHitOrder() throws Exception {
        // cenary
        insertSearchPlace(
                "gp-ghost", "Cafe Pair", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        for (int index = 0; index < 18; index++) {
            insertSearchPlace(
                    "gp-db-" + index,
                    "Cafe Db " + index,
                    4.0f,
                    20,
                    LATITUDE + 0.0002,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        Place extra =
                Place.builder()
                        .googlePlaceId("gp-extra")
                        .name("Cafe Extra")
                        .rating(4.1f)
                        .userRatingsTotal(30)
                        .latitude(LATITUDE + 0.0003)
                        .longitude(LONGITUDE)
                        .googleTypes("cafe")
                        .address("Rua")
                        .build();
        Place real =
                Place.builder()
                        .googlePlaceId("gp-real")
                        .name("Cafe Pair")
                        .rating(4.5f)
                        .userRatingsTotal(1316)
                        .latitude(LATITUDE + 0.00004)
                        .longitude(LONGITUDE)
                        .googleTypes("cafe")
                        .address("Rua")
                        .build();

        // action
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(List.of(extra, real), null));
        MvcResult extraFirstResult =
                mockMvc.perform(
                                post("/v1/places/search")
                                        .param("place", "cafe")
                                        .param("latitude", String.valueOf(LATITUDE))
                                        .param("longitude", String.valueOf(LONGITUDE))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode extraFirst =
                objectMapper
                        .readTree(extraFirstResult.getResponse().getContentAsString())
                        .path("places");

        jdbcTemplate.execute("TRUNCATE registration.place CASCADE");
        insertSearchPlace(
                "gp-ghost", "Cafe Pair", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        for (int index = 0; index < 18; index++) {
            insertSearchPlace(
                    "gp-db-" + index,
                    "Cafe Db " + index,
                    4.0f,
                    20,
                    LATITUDE + 0.0002,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(List.of(real, extra), null));
        JsonNode realFirst = search("cafe", null, null);

        // validation
        assertEquals(ids(extraFirst), ids(realFirst));
        assertTrue(ids(extraFirst).contains("gp-real"));
        assertTrue(ids(extraFirst).stream().noneMatch("gp-ghost"::equals));
        String token =
                objectMapper
                        .readTree(extraFirstResult.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        assertTrue(token != null && !token.isBlank() && !"null".equals(token));
        JsonNode second = search("cafe", null, token);
        assertTrue(ids(second).stream().noneMatch("gp-real"::equals));
        assertTrue(ids(second).stream().noneMatch("gp-ghost"::equals));
    }

    @Test
    @DisplayName("Must return remaining DB and Google hits on page two after a DB-only first page")
    void pageTwoKeepsRemainingDbAndGoogleHitAfterDbOnlyFirstPage() throws Exception {
        // cenary
        for (int index = 0; index < 21; index++) {
            insertSearchPlace(
                    "gp-db-" + index,
                    "Cafe Db " + index,
                    4.0f,
                    20,
                    LATITUDE + 0.001 + (index * 0.0001),
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        Place googleHit =
                Place.builder()
                        .googlePlaceId("gp-google")
                        .name("Cafe Google")
                        .rating(4.2f)
                        .userRatingsTotal(40)
                        .latitude(LATITUDE)
                        .longitude(LONGITUDE)
                        .googleTypes("cafe")
                        .address("Rua")
                        .build();

        // action
        JsonNode firstBody = searchBody("cafe", null);
        String token = requireToken(firstBody);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(List.of(googleHit), null));
        JsonNode second = search("cafe", null, token);

        // validation
        assertEquals(20, firstBody.path("places").size());
        assertTrue(ids(second).contains("gp-db-20"));
        assertTrue(ids(second).contains("gp-google"));
    }

    @Test
    @DisplayName(
            "Must return the Google winner on page two when the leftover DB row loses the pair")
    void pageTwoReturnsGoogleWinnerWhenLeftoverDbRowLosesThePair() throws Exception {
        // cenary
        for (int index = 0; index < 20; index++) {
            insertSearchPlace(
                    "gp-db-" + index,
                    "Cafe Db " + index,
                    4.0f,
                    20,
                    LATITUDE,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        insertSearchPlace(
                "gp-ghost",
                "Cafe Pair",
                5.0f,
                2,
                LATITUDE + 0.002,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);
        Place real = googleCafe("gp-real", "Cafe Pair", 4.5f, 1316, LATITUDE + 0.00204);

        // action
        JsonNode firstBody = searchBody("cafe", null);
        String token = requireToken(firstBody);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(List.of(real), "more"));
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), eq("more")))
                .thenReturn(new NearbyPlaces(List.of(), null));
        JsonNode second = search("cafe", null, token);

        // validation
        assertEquals(20, firstBody.path("places").size());
        assertTrue(ids(firstBody.path("places")).stream().noneMatch("gp-ghost"::equals));
        assertTrue(ids(second).contains("gp-real"));
        assertTrue(ids(second).stream().noneMatch("gp-ghost"::equals));
    }

    @Test
    @DisplayName(
            "Must return the Google winner on page two when the ghost already filled the DB page")
    void pageTwoReturnsGoogleWinnerWhenGhostAlreadyFilledDbPage() throws Exception {
        // cenary
        insertSearchPlace(
                "gp-ghost", "Cafe Pair", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        for (int index = 0; index < 20; index++) {
            insertSearchPlace(
                    "gp-db-" + index,
                    "Cafe Db " + index,
                    4.0f,
                    20,
                    LATITUDE + 0.002,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        Place real = googleCafe("gp-real", "Cafe Pair", 4.5f, 1316, LATITUDE + 0.00004);

        // action
        JsonNode firstBody = searchBody("cafe", null);
        String token = requireToken(firstBody);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(List.of(real), null));
        JsonNode second = search("cafe", null, token);

        // validation
        assertEquals(20, firstBody.path("places").size());
        assertTrue(ids(firstBody.path("places")).contains("gp-ghost"));
        assertTrue(ids(second).contains("gp-real"));
        assertTrue(ids(second).stream().noneMatch("gp-ghost"::equals));
    }

    @Test
    @DisplayName("Must keep the stored id and photo when Google returns the same place id")
    void combinedSearchKeepsStoredIdAndPhotoForSameGooglePlaceId() throws Exception {
        // cenary
        Long storedId =
                insertSearchPlace(
                        "gp-same",
                        "Cafe Stored",
                        4.0f,
                        20,
                        LATITUDE,
                        LONGITUDE,
                        "PUBLISHED",
                        null,
                        false);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, image_base64, height, width) VALUES (?, 'ref', decode('cGhvdG8=', 'base64'), 1, 1)",
                storedId);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(googleCafe("gp-same", "Cafe Stored", 4.9f, 1316, LATITUDE)),
                                null));

        // action
        JsonNode places = search("cafe", null, null);

        // validation
        assertEquals(1, places.size());
        assertEquals(storedId.longValue(), places.get(0).path("id").asLong());
        assertEquals("gp-same", places.get(0).path("googlePlaceId").asText());
        assertTrue(!places.get(0).path("photo").asText("").isBlank());
    }

    @Test
    @DisplayName("Must return one row when the same Google place id has another name or is farther")
    void sameGooglePlaceIdAppearsOnceDespiteNameOrDistance() throws Exception {
        // cenary
        insertSearchPlace(
                "gp-same", "Cafe Stored", 4.0f, 20, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        googleCafe(
                                                "gp-same",
                                                "Other Label",
                                                4.2f,
                                                40,
                                                LATITUDE + 0.01)),
                                null));

        // action
        JsonNode places = search("cafe", null, null);

        // validation
        assertEquals(1, places.size());
        assertEquals("Cafe Stored", places.get(0).path("name").asText());
        assertEquals("gp-same", places.get(0).path("googlePlaceId").asText());
    }

    @Test
    @DisplayName("Must not bring back a pending local place through the Google hit")
    void googleHitDoesNotRestorePendingLocalPlace() throws Exception {
        // cenary
        insertSearchPlace(
                "gp-open", "Cafe Open", 4.2f, 20, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        insertSearchPlace(
                "gp-pending",
                "Cafe Hidden",
                4.5f,
                20,
                LATITUDE,
                LONGITUDE,
                "PENDING_REVIEW",
                null,
                false);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        googleCafe(
                                                "gp-pending", "Cafe Hidden", 4.5f, 20, LATITUDE)),
                                null));

        // action
        JsonNode places = search("cafe", null, null);

        // validation
        assertEquals(List.of("Cafe Open"), names(places));
        assertTrue(ids(places).stream().noneMatch("gp-pending"::equals));
    }

    @Test
    @DisplayName("Must keep a Google winner leftover when its name does not contain the query")
    void pageTwoReturnsGoogleWinnerWhoseNameDoesNotContainTheQuery() throws Exception {
        // cenary
        for (int index = 0; index < 9; index++) {
            insertSearchPlace(
                    "gp-db-" + index,
                    "Cafe Db " + index,
                    4.0f,
                    20,
                    LATITUDE,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        insertSearchPlace(
                "gp-loser",
                "Cafe Pair",
                5.0f,
                2,
                LATITUDE + 0.003,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);
        List<Place> googlePlaces = new ArrayList<>();
        for (int index = 0; index < 15; index++) {
            googlePlaces.add(
                    googleCafe("gp-g-" + index, "Cafe G " + index, 4.1f, 30, LATITUDE + 0.001));
        }
        googlePlaces.add(googleCafe("gp-winner", "Café Pair", 4.5f, 1316, LATITUDE + 0.00304));
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(googlePlaces, "g2"));
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), eq("g2")))
                .thenReturn(new NearbyPlaces(List.of(), null));

        // action
        JsonNode firstBody = searchBody("cafe", null);
        String token = requireToken(firstBody);
        JsonNode second = search("cafe", null, token);

        // validation
        assertEquals(20, firstBody.path("places").size());
        assertTrue(ids(firstBody.path("places")).stream().noneMatch("gp-winner"::equals));
        assertTrue(ids(second).contains("gp-winner"));
        assertTrue(ids(second).stream().noneMatch("gp-loser"::equals));
    }

    @Test
    @DisplayName("Must not repeat local places without Google id across search pages")
    void pageTwoDoesNotRepeatLocalPlacesWithoutGoogleId() throws Exception {
        // cenary
        for (int index = 0; index < 21; index++) {
            insertLocalSearchPlace("Cafe Local " + index, LATITUDE + (index * 0.0001), LONGITUDE);
        }
        insertSearchPlace(
                "gp-later-0",
                "Cafe Later 0",
                4.0f,
                20,
                LATITUDE + 0.01,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);
        insertSearchPlace(
                "gp-later-1",
                "Cafe Later 1",
                4.0f,
                20,
                LATITUDE + 0.011,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);

        // action
        JsonNode firstBody = searchBody("cafe", null);
        String token = requireToken(firstBody);
        JsonNode second = search("cafe", null, token);

        // validation
        assertEquals(20, firstBody.path("places").size());
        assertTrue(internalIds(firstBody.path("places")).stream().noneMatch(id -> id == 0L));
        assertEquals(3, second.size());
        assertTrue(names(second).contains("Cafe Local 20"));
        assertTrue(ids(second).contains("gp-later-0"));
        assertTrue(ids(second).contains("gp-later-1"));
        Set<Long> overlap = new HashSet<>(internalIds(firstBody.path("places")));
        overlap.retainAll(internalIds(second));
        assertTrue(overlap.isEmpty());
    }

    @Test
    @DisplayName("Must return Google page one leftovers and next page hits on page two")
    void pageTwoKeepsGooglePageOneLeftoversAndNextPageHits() throws Exception {
        // cenary
        for (int index = 0; index < 5; index++) {
            insertSearchPlace(
                    "gp-db-" + index,
                    "Cafe Db " + index,
                    4.0f,
                    20,
                    LATITUDE + 0.002,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        List<Place> googlePageOne = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            googlePageOne.add(
                    Place.builder()
                            .googlePlaceId("gp-g1-" + index)
                            .name("Cafe G1 " + index)
                            .rating(4.1f)
                            .userRatingsTotal(30)
                            .latitude(LATITUDE + 0.003)
                            .longitude(LONGITUDE)
                            .googleTypes("cafe")
                            .address("Rua")
                            .build());
        }
        Place googlePageTwo =
                Place.builder()
                        .googlePlaceId("gp-g2-0")
                        .name("Cafe G2 0")
                        .rating(4.3f)
                        .userRatingsTotal(50)
                        .latitude(LATITUDE + 0.004)
                        .longitude(LONGITUDE)
                        .googleTypes("cafe")
                        .address("Rua")
                        .build();
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(googlePageOne, "g2"));
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), eq("g2")))
                .thenReturn(new NearbyPlaces(List.of(googlePageTwo), null));

        // action
        JsonNode firstBody = searchBody("cafe", null);
        String token = requireToken(firstBody);
        JsonNode second = search("cafe", null, token);

        // validation
        assertEquals(20, firstBody.path("places").size());
        assertTrue(ids(second).contains("gp-g2-0"));
        int leftovers = 0;
        for (int index = 0; index < 20; index++) {
            String leftover = "gp-g1-" + index;
            if (!ids(firstBody.path("places")).contains(leftover)) {
                leftovers++;
                assertTrue(ids(second).contains(leftover));
            }
        }
        assertTrue(leftovers > 0);
    }

    @Test
    @DisplayName("Must return only the high volume cafe from the QA pair")
    void qaCafePairReturnsOnlyHighVolumeSurvivor() throws Exception {
        insertSearchPlace(
                "gp-ghost",
                "Café da banca",
                5.0f,
                2,
                LATITUDE,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);
        insertSearchPlace(
                "gp-real",
                "Café da Banca",
                4.5f,
                1316,
                LATITUDE + 0.00004,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);

        JsonNode places = search("Banca", null, null);

        assertEquals(1, places.size());
        assertEquals("gp-real", places.get(0).path("googlePlaceId").asText());
        assertEquals(1316, places.get(0).path("userRatingsTotal").asInt());
    }

    @Test
    @DisplayName("Must collapse the accented cafe pair returned by Google for query cafe")
    void qaCafePairFromGoogleQueryCafeReturnsOnlyHighVolumeSurvivor() throws Exception {
        // cenary
        Place ghost =
                Place.builder()
                        .googlePlaceId("gp-ghost")
                        .name("Café da banca")
                        .rating(5.0f)
                        .userRatingsTotal(2)
                        .latitude(LATITUDE)
                        .longitude(LONGITUDE)
                        .googleTypes("cafe")
                        .address("Rua")
                        .build();
        Place real =
                Place.builder()
                        .googlePlaceId("gp-real")
                        .name("Café da Banca")
                        .rating(4.5f)
                        .userRatingsTotal(1316)
                        .latitude(LATITUDE + 0.00004)
                        .longitude(LONGITUDE)
                        .googleTypes("cafe")
                        .address("Rua")
                        .build();
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(List.of(ghost, real), null));

        // action
        JsonNode places = search("cafe", null, null);

        // validation
        assertEquals(1, places.size());
        assertEquals("gp-real", places.get(0).path("googlePlaceId").asText());
        assertEquals(1316, places.get(0).path("userRatingsTotal").asInt());
    }

    @Test
    @DisplayName("Must skip insert when Google hit loses to the published survivor")
    void googleLoserDoesNotInsertSecondRow() throws Exception {
        insertSearchPlace(
                "gp-real", "Cafe Banca", 4.5f, 1316, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .googlePlaceId("gp-ghost")
                                                .name("Cafe Banca")
                                                .rating(5.0f)
                                                .userRatingsTotal(2)
                                                .latitude(LATITUDE + 0.00004)
                                                .longitude(LONGITUDE)
                                                .googleTypes("cafe")
                                                .address("Rua")
                                                .build()),
                                null));

        JsonNode places = search("cafe", null, null);

        assertEquals(1, places.size());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
    }

    @Test
    @DisplayName("Must insert Google hit when it wins the published group")
    void googleWinnerInsertsSurvivorRow() throws Exception {
        insertSearchPlace(
                "gp-low", "Cafe Banca", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), isNull(), isNull()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .googlePlaceId("gp-real")
                                                .name("Cafe Banca")
                                                .rating(4.5f)
                                                .userRatingsTotal(1316)
                                                .latitude(LATITUDE + 0.00004)
                                                .longitude(LONGITUDE)
                                                .googleTypes("cafe")
                                                .address("Rua")
                                                .build()),
                                null));

        JsonNode places = search("cafe", null, null);

        assertEquals("gp-real", places.get(0).path("googlePlaceId").asText());
        assertEquals(
                2,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
    }

    @Test
    @DisplayName("Must keep the collapsed duplicate published in Postgres")
    void collapsedDuplicateRemainsPublishedInPostgres() throws Exception {
        insertSearchPlace(
                "gp-low", "Cafe Banca", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        insertSearchPlace(
                "gp-high",
                "Cafe Banca",
                4.5f,
                1316,
                LATITUDE + 0.00004,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);

        search("cafe", null, null);

        assertEquals(
                2,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
        assertEquals(
                2,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE visibility = 'PUBLISHED' AND merged_into_id IS NULL",
                        Integer.class));
    }

    @Test
    @DisplayName("Must hide pending, merged, closed and invalid coordinates")
    void searchHidesPendingMergedClosedAndInvalidCoordinates() throws Exception {
        insertSearchPlace(
                "gp-open", "Open Spot", 4.5f, 20, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        insertSearchPlace(
                "gp-pending",
                "Pending Spot",
                4.5f,
                20,
                LATITUDE,
                LONGITUDE,
                "PENDING_REVIEW",
                null,
                false);
        Long survivorId =
                insertSearchPlace(
                        "gp-survivor",
                        "Survivor Spot",
                        4.5f,
                        20,
                        LATITUDE,
                        LONGITUDE,
                        "PUBLISHED",
                        null,
                        false);
        insertSearchPlace(
                "gp-merged",
                "Merged Spot",
                4.5f,
                20,
                LATITUDE,
                LONGITUDE,
                "PUBLISHED",
                survivorId,
                false);
        insertSearchPlace(
                "gp-closed", "Closed Spot", 4.5f, 20, LATITUDE, LONGITUDE, "PUBLISHED", null, true);
        insertSearchPlace(
                "gp-invalid", "Invalid Spot", 4.5f, 20, 0.0, 0.0, "PUBLISHED", null, false);

        JsonNode places = search("spot", null, null);
        List<String> found = names(places);
        assertTrue(found.contains("Open Spot"));
        assertTrue(found.contains("Survivor Spot"));
        assertTrue(found.stream().noneMatch(name -> name.contains("Pending")));
        assertTrue(found.stream().noneMatch(name -> name.contains("Merged")));
        assertTrue(found.stream().noneMatch(name -> name.contains("Closed")));
        assertTrue(found.stream().noneMatch(name -> name.contains("Invalid")));
    }

    @Test
    @DisplayName("Must keep stored rating and review count in the JSON")
    void responseKeepsStoredRatingAndReviewCount() throws Exception {
        insertSearchPlace(
                "gp-low", "Closer Spot", 5.0f, 2, LATITUDE, LONGITUDE, "PUBLISHED", null, false);

        mockMvc.perform(
                        post("/v1/places/search")
                                .param("place", "spot")
                                .param("latitude", String.valueOf(LATITUDE))
                                .param("longitude", String.valueOf(LONGITUDE))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[0].rating").value(5.0))
                .andExpect(jsonPath("$.places[0].userRatingsTotal").value(2));
    }

    @Test
    @DisplayName("Must keep the five kilometer radius and page size twenty")
    void searchStillRespectsFiveKilometerRadiusAndPageSizeTwenty() throws Exception {
        insertSearchPlace(
                "gp-near", "Pizza Near", 4.2f, 20, LATITUDE, LONGITUDE, "PUBLISHED", null, false);
        insertSearchPlace(
                "gp-far",
                "Pizza Far",
                4.9f,
                20,
                LATITUDE + 0.2,
                LONGITUDE,
                "PUBLISHED",
                null,
                false);
        JsonNode nearOnly = search("pizza", null, null);
        assertEquals(List.of("Pizza Near"), names(nearOnly));

        jdbcTemplate.execute("TRUNCATE registration.place CASCADE");
        for (int index = 0; index < 21; index++) {
            insertSearchPlace(
                    "gp-page-" + index,
                    "Pizza Page " + index,
                    4.0f,
                    20,
                    LATITUDE,
                    LONGITUDE,
                    "PUBLISHED",
                    null,
                    false);
        }
        JsonNode page = search("pizza", null, null);
        assertEquals(20, page.size());
    }

    @Test
    @DisplayName("Must keep HTTP 204 and 400 on the search contract")
    void searchKeepsNoContentAndBadRequest() throws Exception {
        mockMvc.perform(
                        post("/v1/places/search")
                                .param("place", "zzzz")
                                .param("latitude", String.valueOf(LATITUDE))
                                .param("longitude", String.valueOf(LONGITUDE)))
                .andExpect(status().isNoContent());
        mockMvc.perform(
                        post("/v1/places/search")
                                .param("place", "spot")
                                .param("longitude", String.valueOf(LONGITUDE)))
                .andExpect(status().isBadRequest());
    }

    private JsonNode search(String place, String ordination, String nextPageToken)
            throws Exception {
        return searchBody(place, nextPageToken, ordination).path("places");
    }

    private JsonNode searchBody(String place, String nextPageToken) throws Exception {
        return searchBody(place, nextPageToken, null);
    }

    private JsonNode searchBody(String place, String nextPageToken, String ordination)
            throws Exception {
        var request =
                post("/v1/places/search")
                        .param("place", place)
                        .param("latitude", String.valueOf(LATITUDE))
                        .param("longitude", String.valueOf(LONGITUDE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                ordination == null
                                        ? "{}"
                                        : "{\"ordination\":\"" + ordination + "\"}");
        if (nextPageToken != null && !nextPageToken.isBlank()) {
            request.param("nextPageToken", nextPageToken);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private static String requireToken(JsonNode body) {
        String token = body.path("nextPageToken").asText();
        assertTrue(token != null && !token.isBlank() && !"null".equals(token));
        return token;
    }

    private static Place googleCafe(
            String googlePlaceId,
            String name,
            float rating,
            int userRatingsTotal,
            double latitude) {
        return Place.builder()
                .googlePlaceId(googlePlaceId)
                .name(name)
                .rating(rating)
                .userRatingsTotal(userRatingsTotal)
                .latitude(latitude)
                .longitude(LONGITUDE)
                .googleTypes("cafe")
                .address("Rua")
                .build();
    }

    private Long insertLocalSearchPlace(String name, double latitude, double longitude) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, city, latitude, longitude, rating, userratingstotal, google_place_id, google_types, origin, visibility, merged_into_id, permanently_closed) "
                        + "VALUES (?, 'Rua', 'Gramado', ?, ?, 4.0, 20, NULL, 'cafe,restaurant', 'OSM', 'PUBLISHED', NULL, FALSE) RETURNING id",
                Long.class,
                name,
                latitude,
                longitude);
    }

    private Long insertSearchPlace(
            String googlePlaceId,
            String name,
            float rating,
            int userRatingsTotal,
            double latitude,
            double longitude,
            String visibility,
            Long mergedIntoId,
            boolean permanentlyClosed) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, city, latitude, longitude, rating, userratingstotal, google_place_id, google_types, origin, visibility, merged_into_id, permanently_closed) "
                        + "VALUES (?, 'Rua', 'Gramado', ?, ?, ?, ?, ?, 'cafe,restaurant', 'GOOGLE', ?, ?, ?) RETURNING id",
                Long.class,
                name,
                latitude,
                longitude,
                rating,
                userRatingsTotal,
                googlePlaceId,
                visibility,
                mergedIntoId,
                permanentlyClosed);
    }

    private static List<String> names(JsonNode places) {
        List<String> names = new ArrayList<>();
        places.forEach(place -> names.add(place.path("name").asText()));
        return names;
    }

    private static List<String> ids(JsonNode places) {
        List<String> ids = new ArrayList<>();
        places.forEach(place -> ids.add(place.path("googlePlaceId").asText()));
        return ids;
    }

    private static List<Long> internalIds(JsonNode places) {
        List<Long> ids = new ArrayList<>();
        places.forEach(place -> ids.add(place.path("id").asLong()));
        return ids;
    }
}
