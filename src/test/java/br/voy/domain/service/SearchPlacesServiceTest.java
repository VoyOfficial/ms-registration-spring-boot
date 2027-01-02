package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SearchPlacesServiceTest {

    private static final double LATITUDE = -29.366054;
    private static final double LONGITUDE = -50.877113;
    private static final Coordinates USER = new Coordinates(LATITUDE, LONGITUDE);

    @Mock GooglePlacesPort googlePlacesPort;

    @Mock PlaceRepository placeRepository;

    @Mock PlacePersistService placePersistService;

    @InjectMocks SearchPlacesService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "pageSize", 20);
        ReflectionTestUtils.setField(service, "earthRadiusKm", 6371.0);
        ReflectionTestUtils.setField(service, "minRatingsForRank", 10);
        ReflectionTestUtils.setField(service, "duplicateRadiusMeters", 50);
        ReflectionTestUtils.setField(service, "hardExclusionPolicy", new HardExclusionPolicy());
        ReflectionTestUtils.setField(
                service, "searchDuplicateCollapser", new SearchDuplicateCollapser());
    }

    @Test
    @DisplayName("Must return DB places matching name case-insensitive")
    void mustReturnDbPlacesMatchingNameCaseInsensitive() {
        stubDb(
                "hard",
                List.of(
                        place("gp1", "Hard Rock Cafe", "restaurant", 4.5f, 100, -29.37, -50.88),
                        place("gp2", "HARD Rock Bar", "bar", 4.0f, 50, -29.38, -50.89)));
        stubEmptyGoogle();

        var result = service.searchPlaces("hard", USER, null, null, null);

        assertEquals(2, result.getPlaces().size());
        assertTrue(
                result.getPlaces().stream()
                        .map(Place::getName)
                        .collect(Collectors.toSet())
                        .containsAll(Set.of("Hard Rock Cafe", "HARD Rock Bar")));
        assertNotNull(result.getPlaces().get(0).getDistanceFromUserLocation());
        verify(googlePlacesPort).textSearch(eq("hard"), any(), anyInt(), isNull(), isNull());
    }

    @Test
    @DisplayName("Must filter by Portuguese type labels mapped to google_types")
    void mustFilterByPortugueseTypeLabels() {
        stubDb(
                "cafe",
                List.of(
                        place("gp1", "Cafe A", "restaurant", 4.5f, 10, -29.37, -50.88),
                        place("gp2", "Cafe B", "cafe", 4.0f, 20, -29.38, -50.89),
                        place("gp3", "Cafe C", "lodging", 3.5f, 5, -29.39, -50.90)));
        stubEmptyGoogle();

        var result = service.searchPlaces("cafe", USER, List.of("Cafeteiras"), null, null);

        assertEquals(1, result.getPlaces().size());
        assertEquals("Cafe B", result.getPlaces().get(0).getName());
    }

    @Test
    @DisplayName("Must not filter by category when types absent or empty")
    void mustNotFilterWhenTypesAbsentOrEmpty() {
        stubDb(
                "local",
                List.of(
                        place("gp1", "Local A", "restaurant", 4.5f, 10, -29.37, -50.88),
                        place("gp2", "Local B", "park", 4.0f, 20, -29.38, -50.89)));
        stubEmptyGoogle();

        assertEquals(2, service.searchPlaces("local", USER, null, null, null).getPlaces().size());
        assertEquals(
                2, service.searchPlaces("local", USER, List.of(), null, null).getPlaces().size());
    }

    @Test
    @DisplayName("Must order by Mais avaliados (rating desc)")
    void mustOrderByMostRated() {
        stubOrderedSpots();
        stubEmptyGoogle();

        var names =
                namesOf(
                        service.searchPlaces(
                                "spot", USER, null, PlaceSearchOrdination.MOST_RATED, null));

        assertEquals(List.of("High", "Mid", "Low"), names);
    }

    @Test
    @DisplayName("Must order by Mais comentados (userRatingsTotal desc)")
    void mustOrderByMostCommented() {
        stubDb(
                "spot",
                List.of(
                        place("gp1", "Few", "restaurant", 5.0f, 5, -29.37, -50.88),
                        place("gp2", "Many", "restaurant", 3.0f, 500, -29.38, -50.89),
                        place("gp3", "Some", "restaurant", 4.0f, 50, -29.39, -50.90)));
        stubEmptyGoogle();

        var names =
                namesOf(
                        service.searchPlaces(
                                "spot", USER, null, PlaceSearchOrdination.MOST_COMMENTED, null));

        assertEquals(List.of("Many", "Some", "Few"), names);
    }

    @Test
    @DisplayName("Must order by closest by default when ordination absent")
    void mustOrderByClosestByDefault() {
        stubDb(
                "spot",
                List.of(
                        place("gp1", "Far", "restaurant", 5.0f, 10, -29.50, -51.00),
                        place("gp2", "Near", "restaurant", 3.0f, 10, -29.3661, -50.8772),
                        place("gp3", "Mid", "restaurant", 4.0f, 10, -29.40, -50.90)));
        stubEmptyGoogle();

        var result = service.searchPlaces("spot", USER, null, null, null);

        assertEquals(List.of("Near", "Mid"), namesOf(result));
    }

    @Test
    @DisplayName("Must supplement from Google Text Search without duplicating googlePlaceId")
    void mustSupplementFromGoogleTextSearchWithoutDuplicates() {
        ReflectionTestUtils.setField(service, "pageSize", 3);
        stubDb("rock", List.of(place("gp1", "Rock DB", "restaurant", 4.0f, 10, -29.37, -50.88)));
        List<Place> googlePlaces =
                List.of(
                        place("gp1", "Rock DB", "restaurant", 4.0f, 10, -29.37, -50.88),
                        place("gp2", "Rock Google A", "restaurant", 4.5f, 20, -29.38, -50.89),
                        place("gp3", "Rock Google B", "restaurant", 4.2f, 15, -29.39, -50.90));
        doReturn(new NearbyPlaces(googlePlaces, null))
                .when(googlePlacesPort)
                .textSearch(eq("rock"), any(), anyInt(), isNull(), isNull());

        var result = service.searchPlaces("rock", USER, null, null, null);

        assertEquals(3, result.getPlaces().size());
        assertEquals(
                Set.of("gp1", "gp2", "gp3"),
                result.getPlaces().stream()
                        .map(Place::getGooglePlaceId)
                        .collect(Collectors.toSet()));
        verify(placePersistService, times(3)).saveIfAbsent(any());
    }

    @Test
    @DisplayName("Must paginate across pages with HMAC nextPageToken")
    void mustPaginateAcrossPagesWithToken() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "Spot",
                List.of(
                        place("gp1", "A Spot", "restaurant", 4.0f, 10, -29.3661, -50.8772),
                        place("gp2", "B Spot", "restaurant", 4.0f, 10, -29.3662, -50.8773),
                        place("gp3", "C Spot", "restaurant", 4.0f, 10, -29.3663, -50.8774),
                        place("gp4", "D Spot", "restaurant", 4.0f, 10, -29.3664, -50.8775)));

        var firstPage = service.searchPlaces("Spot", USER, null, null, null);
        assertEquals(2, firstPage.getPlaces().size());
        assertNotNull(firstPage.getNextTokenPage());

        var secondPage =
                service.searchPlaces("Spot", USER, null, null, firstPage.getNextTokenPage());
        assertEquals(2, secondPage.getPlaces().size());

        Set<String> overlap =
                firstPage.getPlaces().stream()
                        .map(Place::getGooglePlaceId)
                        .collect(Collectors.toCollection(HashSet::new));
        overlap.retainAll(
                secondPage.getPlaces().stream()
                        .map(Place::getGooglePlaceId)
                        .collect(Collectors.toSet()));
        assertTrue(overlap.isEmpty());
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("Must treat invalid token as first page")
    void mustTreatInvalidTokenAsFirstPage() {
        stubDb("x", List.of(place("gp1", "X Place", "restaurant", 4.0f, 10, -29.37, -50.88)));
        stubEmptyGoogle();
        String unsigned =
                java.util.Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("100".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        var result = service.searchPlaces("x", USER, null, null, unsigned);

        assertEquals(1, result.getPlaces().size());
        assertEquals("gp1", result.getPlaces().get(0).getGooglePlaceId());
        verify(googlePlacesPort).textSearch(eq("x"), eq(USER), anyInt(), isNull(), isNull());
    }

    @Test
    @DisplayName("Must filter Entretenimento, order by closest, and still call Text Search")
    void mustFilterEntertainmentAndCallTextSearchWhenFilteredPageIsShort() {
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            dbPlaces.add(
                    place(
                            "pizza-" + index,
                            "Pizza " + index,
                            "restaurant",
                            4.0f,
                            10,
                            -29.37,
                            -50.88));
        }
        dbPlaces.add(
                place(
                        "far-attr",
                        "Pizza Museum Far",
                        "tourist_attraction",
                        4.0f,
                        10,
                        -29.40,
                        -50.90));
        dbPlaces.add(
                place(
                        "near-attr",
                        "Pizza Museum Near",
                        "tourist_attraction",
                        3.0f,
                        10,
                        -29.3661,
                        -50.8772));
        stubDb("Pizza", dbPlaces);
        stubEmptyGoogle();

        var result =
                service.searchPlaces(
                        "Pizza", USER, List.of("Entretenimento"), "Mais próximo", null);

        assertEquals(List.of("Pizza Museum Near", "Pizza Museum Far"), namesOf(result));
        verify(googlePlacesPort)
                .textSearch(eq("Pizza"), eq(USER), eq(5000), eq("tourist_attraction"), isNull());
    }

    @Test
    @DisplayName("Must skip Google when DB already fills the page")
    void mustSkipGoogleWhenDbFillsPage() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "full",
                List.of(
                        place("gp1", "Full 1", "restaurant", 4.0f, 10, -29.37, -50.88),
                        place("gp2", "Full 2", "restaurant", 4.0f, 10, -29.38, -50.89),
                        place("gp3", "Full 3", "restaurant", 4.0f, 10, -29.39, -50.90)));

        var result = service.searchPlaces("full", USER, null, null, null);

        assertEquals(2, result.getPlaces().size());
        assertNotNull(result.getNextTokenPage());
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("Must ignore higher-rated places outside the 5 km search radius")
    void mustIgnoreHigherRatedPlacesOutsideSearchRadius() {
        stubDb(
                "Pizza",
                List.of(
                        place(
                                "far",
                                "Pizzaria Dom Formagio",
                                "restaurant",
                                5.0f,
                                400,
                                37.422,
                                -122.084),
                        place("near", "Pizza Guys", "restaurant", 4.2f, 50, -29.37, -50.88)));
        stubEmptyGoogle();

        var names =
                namesOf(
                        service.searchPlaces(
                                "Pizza", USER, null, PlaceSearchOrdination.MOST_RATED, null));

        assertEquals(List.of("Pizza Guys"), names);
        verify(googlePlacesPort).textSearch(eq("Pizza"), eq(USER), eq(5000), isNull(), isNull());
    }

    @Test
    @DisplayName("Must call Google when every DB name match is outside the search radius")
    void mustCallGoogleWhenDbMatchesAreOutsideRadius() {
        List<Place> places = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            places.add(
                    place(
                            "gramado-" + index,
                            "Pizza Gramado " + index,
                            "restaurant",
                            5.0f,
                            200,
                            -29.37,
                            -50.87));
        }
        places.add(place("near", "Pizza Guys", "restaurant", 4.0f, 40, 37.417, -122.131));
        stubDb("Pizza", places);
        doReturn(
                        new NearbyPlaces(
                                List.of(
                                        place(
                                                "google-near",
                                                "Pizza Google",
                                                "restaurant",
                                                4.8f,
                                                30,
                                                37.418,
                                                -122.09),
                                        place(
                                                "google-far",
                                                "Pizza Remote",
                                                "restaurant",
                                                4.9f,
                                                80,
                                                -29.38,
                                                -50.88)),
                                null))
                .when(googlePlacesPort)
                .textSearch(eq("Pizza"), any(), eq(5000), isNull(), isNull());

        Coordinates mountainView = new Coordinates(37.421998333333335, -122.084);
        var result =
                service.searchPlaces(
                        "Pizza", mountainView, null, PlaceSearchOrdination.MOST_RATED, null);

        assertEquals(List.of("Pizza Google", "Pizza Guys"), namesOf(result));
        verify(placePersistService, times(1)).saveIfAbsent(any());
        verify(googlePlacesPort)
                .textSearch(eq("Pizza"), eq(mountainView), eq(5000), isNull(), isNull());
    }

    @Test
    @DisplayName("Must keep high volume ahead of closer perfect low volume on Mais avaliados")
    void mostRatedKeepsHighVolumeAheadOfCloserPerfectLowVolume() {
        stubDb(
                "spot",
                List.of(
                        place("gp-low", "Closer Low", "restaurant", 5.0f, 2, -29.3661, -50.8772),
                        place(
                                "gp-high",
                                "Farther High",
                                "restaurant",
                                4.5f,
                                1316,
                                -29.40,
                                -50.90)));
        stubEmptyGoogle();

        var names =
                namesOf(
                        service.searchPlaces(
                                "spot", USER, null, PlaceSearchOrdination.MOST_RATED, null));

        assertEquals(List.of("Farther High", "Closer Low"), names);
    }

    @Test
    @DisplayName("Must treat nine ratings as unranked and ten as ranked")
    void mostRatedTreatsNineRatingsAsUnrankedAndTenAsRanked() {
        stubDb(
                "spot",
                List.of(
                        place("gp-nine", "Nine", "restaurant", 5.0f, 9, -29.3661, -50.8772),
                        place("gp-ten", "Ten", "restaurant", 4.0f, 10, -29.40, -50.90)));
        stubEmptyGoogle();

        var names =
                namesOf(
                        service.searchPlaces(
                                "spot", USER, null, PlaceSearchOrdination.MOST_RATED, null));

        assertEquals(List.of("Ten", "Nine"), names);
    }

    @Test
    @DisplayName("Must order unranked Mais avaliados places by distance")
    void mostRatedOrdersUnrankedPlacesByDistance() {
        stubDb(
                "spot",
                List.of(
                        place("gp-far", "Far Unranked", "restaurant", 5.0f, 2, -29.40, -50.90),
                        place(
                                "gp-near",
                                "Near Unranked",
                                "restaurant",
                                3.0f,
                                2,
                                -29.3661,
                                -50.8772)));
        stubEmptyGoogle();

        var names =
                namesOf(
                        service.searchPlaces(
                                "spot", USER, null, PlaceSearchOrdination.MOST_RATED, null));

        assertEquals(List.of("Near Unranked", "Far Unranked"), names);
    }

    @Test
    @DisplayName("Must keep low volume places when ordering by closest or most commented")
    void lowVolumePlaceStillAppearsWhenClosestOrMostCommented() {
        stubDb(
                "spot",
                List.of(
                        place("gp-low", "Low Volume", "restaurant", 5.0f, 2, -29.3661, -50.8772),
                        place("gp-high", "High Volume", "restaurant", 4.5f, 1316, -29.40, -50.90)));
        stubEmptyGoogle();

        assertEquals(
                List.of("Low Volume", "High Volume"),
                namesOf(service.searchPlaces("spot", USER, null, null, null)));
        assertEquals(
                List.of("High Volume", "Low Volume"),
                namesOf(
                        service.searchPlaces(
                                "spot", USER, null, PlaceSearchOrdination.MOST_COMMENTED, null)));
    }

    @Test
    @DisplayName("Must apply hard exclusion policy on search")
    void searchAppliesHardExclusionPolicy() {
        Place pending =
                place("gp-pending", "Pending Spot", "restaurant", 4.5f, 20, -29.37, -50.88)
                        .toBuilder()
                        .visibility(br.voy.domain.entity.PlaceVisibility.PENDING_REVIEW)
                        .build();
        Place merged =
                place("gp-merged", "Merged Spot", "restaurant", 4.5f, 20, -29.37, -50.88)
                        .toBuilder()
                        .mergedIntoId(99L)
                        .build();
        Place closed =
                place("gp-closed", "Closed Spot", "restaurant", 4.5f, 20, -29.37, -50.88)
                        .toBuilder()
                        .permanentlyClosed(true)
                        .build();
        Place invalid = place("gp-invalid", "Invalid Spot", "restaurant", 4.5f, 20, 0.0, 0.0);
        Place open = place("gp-open", "Open Spot", "restaurant", 4.5f, 20, -29.37, -50.88);
        stubDb("spot", List.of(pending, merged, closed, invalid, open));
        stubEmptyGoogle();

        var names = namesOf(service.searchPlaces("spot", USER, null, null, null));

        assertEquals(List.of("Open Spot"), names);
    }

    @Test
    @DisplayName("Must skip persist when Google hit loses to published survivor")
    void googleHitLosingToPublishedSurvivorDoesNotPersist() {
        stubDb(
                "cafe",
                List.of(place("gp-real", "Cafe Banca", "cafe", 4.5f, 1316, -29.3661, -50.8772)));
        Place loser = place("gp-ghost", "Cafe Banca", "cafe", 5.0f, 2, -29.36611, -50.8772);
        doReturn(new NearbyPlaces(List.of(loser), null))
                .when(googlePlacesPort)
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());

        var result = service.searchPlaces("cafe", USER, null, null, null);

        assertEquals(List.of("gp-real"), idsOf(result));
        verify(placePersistService, never()).saveIfAbsent(loser);
    }

    @Test
    @DisplayName("Must persist Google hit when it wins the published group")
    void googleHitWinningPublishedGroupStillPersists() {
        stubDb("cafe", List.of(place("gp-low", "Cafe Banca", "cafe", 5.0f, 2, -29.3661, -50.8772)));
        Place winner = place("gp-real", "Cafe Banca", "cafe", 4.5f, 1316, -29.36611, -50.8772);
        doReturn(new NearbyPlaces(List.of(winner), null))
                .when(googlePlacesPort)
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());

        var result = service.searchPlaces("cafe", USER, null, null, null);

        assertEquals(List.of("gp-real"), idsOf(result));
        verify(placePersistService).saveIfAbsent(winner);
    }

    @Test
    @DisplayName("Must read min ratings and duplicate radius from fields")
    void minRatingsAndDuplicateRadiusComeFromProperties() {
        ReflectionTestUtils.setField(service, "minRatingsForRank", 20);
        stubDb(
                "spot",
                List.of(
                        place("gp-ten", "Ten", "restaurant", 4.9f, 10, -29.3661, -50.8772),
                        place("gp-twenty", "Twenty", "restaurant", 4.0f, 20, -29.40, -50.90)));
        stubEmptyGoogle();

        assertEquals(
                List.of("Twenty", "Ten"),
                namesOf(
                        service.searchPlaces(
                                "spot", USER, null, PlaceSearchOrdination.MOST_RATED, null)));

        ReflectionTestUtils.setField(service, "minRatingsForRank", 10);
        ReflectionTestUtils.setField(service, "duplicateRadiusMeters", 10);
        stubDb(
                "dup",
                List.of(
                        place("gp-a", "Same Name", "restaurant", 4.5f, 100, -29.36610, -50.87720),
                        place("gp-b", "Same Name", "restaurant", 4.4f, 10, -29.36630, -50.87720)));
        stubEmptyGoogle();

        assertEquals(2, service.searchPlaces("dup", USER, null, null, null).getPlaces().size());
    }

    @Test
    @DisplayName("Must collapse Google survivor before paging regardless of hit order")
    void googleSurvivorWinsRegardlessOfHitOrderWhenPageWouldFill() {
        // cenary
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = new ArrayList<>();
        dbPlaces.add(place("gp-ghost", "Cafe Pair", "cafe", 5.0f, 2, -29.36610, -50.87720));
        for (int index = 0; index < 18; index++) {
            dbPlaces.add(
                    place(
                            "gp-db-" + index,
                            "Cafe Db " + index,
                            "cafe",
                            4.0f,
                            20,
                            -29.36620,
                            -50.87720));
        }
        stubDb("cafe", dbPlaces);
        Place extra = place("gp-extra", "Cafe Extra", "cafe", 4.1f, 30, -29.36630, -50.87720);
        Place real = place("gp-real", "Cafe Pair", "cafe", 4.5f, 1316, -29.36611, -50.87720);

        // action
        doReturn(new NearbyPlaces(List.of(extra, real), null))
                .when(googlePlacesPort)
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());
        var extraFirst = service.searchPlaces("cafe", USER, null, null, null);

        doReturn(new NearbyPlaces(List.of(real, extra), null))
                .when(googlePlacesPort)
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());
        var realFirst = service.searchPlaces("cafe", USER, null, null, null);

        // validation
        assertEquals(idsOf(extraFirst), idsOf(realFirst));
        assertTrue(idsOf(extraFirst).contains("gp-real"));
        assertTrue(idsOf(extraFirst).stream().noneMatch("gp-ghost"::equals));
        assertEquals(20, extraFirst.getPlaces().size());
        assertNotNull(extraFirst.getNextTokenPage());
        var secondPage =
                service.searchPlaces("cafe", USER, null, null, extraFirst.getNextTokenPage());
        assertTrue(idsOf(secondPage).stream().noneMatch("gp-real"::equals));
        assertTrue(idsOf(secondPage).stream().noneMatch("gp-ghost"::equals));
    }

    @Test
    @DisplayName("Must keep remaining DB and Google hits on page two after a DB-only first page")
    void pageTwoKeepsRemainingDbAndGoogleHitAfterDbOnlyFirstPage() {
        // cenary
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            dbPlaces.add(
                    place(
                            "gp-db-" + index,
                            "Cafe Db " + index,
                            "cafe",
                            4.0f,
                            20,
                            -29.3700 - (index * 0.0001),
                            -50.87720));
        }
        stubDb("cafe", dbPlaces);
        Place googleHit = place("gp-google", "Cafe Google", "cafe", 4.2f, 40, -29.36610, -50.87720);

        // action
        var firstPage = service.searchPlaces("cafe", USER, null, null, null);
        stubGoogle(List.of(googleHit), null);
        var secondPage = nextCafePage(firstPage);

        // validation
        assertEquals(20, firstPage.getPlaces().size());
        assertTrue(idsOf(secondPage).contains("gp-db-20"));
        assertTrue(idsOf(secondPage).contains("gp-google"));
    }

    @Test
    @DisplayName(
            "Must return the Google winner on page two when the leftover DB row loses the pair")
    void pageTwoReturnsGoogleWinnerWhenLeftoverDbRowLosesThePair() {
        // cenary
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            dbPlaces.add(
                    place(
                            "gp-db-" + index,
                            "Cafe Db " + index,
                            "cafe",
                            4.0f,
                            20,
                            -29.36610,
                            -50.87720));
        }
        dbPlaces.add(place("gp-ghost", "Cafe Pair", "cafe", 5.0f, 2, -29.37000, -50.87720));
        stubDb("cafe", dbPlaces);
        Place real = place("gp-real", "Cafe Pair", "cafe", 4.5f, 1316, -29.37004, -50.87720);

        // action
        var firstPage = service.searchPlaces("cafe", USER, null, null, null);
        stubGoogle(List.of(real), "more");
        var secondPage = nextCafePage(firstPage);

        // validation
        assertEquals(20, firstPage.getPlaces().size());
        assertTrue(idsOf(firstPage).stream().noneMatch("gp-ghost"::equals));
        assertTrue(idsOf(secondPage).contains("gp-real"));
        assertTrue(idsOf(secondPage).stream().noneMatch("gp-ghost"::equals));
    }

    @Test
    @DisplayName(
            "Must return the Google winner on page two when the ghost already filled the DB page")
    void pageTwoReturnsGoogleWinnerWhenGhostAlreadyFilledDbPage() {
        // cenary
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = new ArrayList<>();
        dbPlaces.add(place("gp-ghost", "Cafe Pair", "cafe", 5.0f, 2, -29.36610, -50.87720));
        for (int index = 0; index < 20; index++) {
            dbPlaces.add(
                    place(
                            "gp-db-" + index,
                            "Cafe Db " + index,
                            "cafe",
                            4.0f,
                            20,
                            -29.37000,
                            -50.87720));
        }
        stubDb("cafe", dbPlaces);
        Place real = place("gp-real", "Cafe Pair", "cafe", 4.5f, 1316, -29.36614, -50.87720);

        // action
        var firstPage = service.searchPlaces("cafe", USER, null, null, null);
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
        stubGoogle(List.of(real), null);
        var secondPage = nextCafePage(firstPage);

        // validation
        assertEquals(20, firstPage.getPlaces().size());
        assertTrue(idsOf(firstPage).contains("gp-ghost"));
        assertTrue(idsOf(secondPage).contains("gp-real"));
        assertTrue(idsOf(secondPage).stream().noneMatch("gp-ghost"::equals));
    }

    @Test
    @DisplayName("Must not repeat local places without Google id on the next page")
    void pageTwoDoesNotRepeatLocalPlacesWithoutGoogleId() {
        // cenary
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            dbPlaces.add(
                    localPlace(100L + index, "Cafe Local " + index, -29.36610 - (index * 0.0001)));
        }
        dbPlaces.add(place("gp-later-0", "Cafe Later 0", "cafe", 4.0f, 20, -29.38000, -50.87720));
        stubDb("cafe", dbPlaces);
        stubEmptyGoogle();

        // action
        var firstPage = service.searchPlaces("cafe", USER, null, null, null);
        var secondPage = nextCafePage(firstPage);

        // validation
        assertEquals(20, firstPage.getPlaces().size());
        assertEquals(2, secondPage.getPlaces().size());
        assertTrue(namesOf(secondPage).contains("Cafe Local 20"));
        assertTrue(idsOf(secondPage).contains("gp-later-0"));
        Set<Long> overlap =
                firstPage.getPlaces().stream()
                        .map(Place::getId)
                        .collect(Collectors.toCollection(HashSet::new));
        overlap.retainAll(
                secondPage.getPlaces().stream().map(Place::getId).collect(Collectors.toSet()));
        assertTrue(overlap.isEmpty());
    }

    @Test
    @DisplayName("Must keep Google page one leftovers and next page hits on page two")
    void pageTwoKeepsGooglePageOneLeftoversAndNextPageHits() {
        // cenary
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            dbPlaces.add(
                    place(
                            "gp-db-" + index,
                            "Cafe Db " + index,
                            "cafe",
                            4.0f,
                            20,
                            -29.3680,
                            -50.87720));
        }
        stubDb("cafe", dbPlaces);
        List<Place> googlePageOne = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            googlePageOne.add(
                    place(
                            "gp-g1-" + index,
                            "Cafe G1 " + index,
                            "cafe",
                            4.1f,
                            30,
                            -29.3690,
                            -50.87720));
        }
        Place googlePageTwo = place("gp-g2-0", "Cafe G2 0", "cafe", 4.3f, 50, -29.3695, -50.87720);
        doReturn(new NearbyPlaces(googlePageOne, "g2"))
                .when(googlePlacesPort)
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());
        doReturn(new NearbyPlaces(List.of(googlePageTwo), null))
                .when(googlePlacesPort)
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), eq("g2"));

        // action
        var firstPage = service.searchPlaces("cafe", USER, null, null, null);
        assertNotNull(firstPage.getNextTokenPage());
        List<Place> persisted = new ArrayList<>(dbPlaces);
        persisted.addAll(googlePageOne);
        stubDb("cafe", persisted);
        var secondPage =
                service.searchPlaces("cafe", USER, null, null, firstPage.getNextTokenPage());

        // validation
        assertEquals(20, firstPage.getPlaces().size());
        int leftovers = 0;
        for (Place googlePlace : googlePageOne) {
            String leftover = googlePlace.getGooglePlaceId();
            if (!idsOf(firstPage).contains(leftover)) {
                leftovers++;
                assertTrue(idsOf(secondPage).contains(leftover));
            }
        }
        assertTrue(leftovers > 0);
        var thirdPage = nextCafePage(secondPage);
        assertTrue(idsOf(thirdPage).contains("gp-g2-0"));
    }

    @Test
    @DisplayName("Must keep the stored id when Google returns the same place id")
    void combinedSearchKeepsStoredIdAndPhotoForSameGooglePlaceId() {
        // cenary
        Place stored =
                place("gp-same", "Cafe Stored", "cafe", 4.0f, 20, -29.36610, -50.87720).toBuilder()
                        .id(7L)
                        .build();
        stubDb("cafe", List.of(stored));
        stubGoogle(
                List.of(place("gp-same", "Cafe Stored", "cafe", 4.9f, 1316, -29.36610, -50.87720)),
                null);

        // action
        var result = service.searchPlaces("cafe", USER, null, null, null);

        // validation
        assertEquals(1, result.getPlaces().size());
        assertEquals(7L, result.getPlaces().get(0).getId());
        assertEquals("gp-same", result.getPlaces().get(0).getGooglePlaceId());
    }

    @Test
    @DisplayName("Must return one row when the same Google place id has another name or is farther")
    void sameGooglePlaceIdAppearsOnceDespiteNameOrDistance() {
        // cenary
        Place stored =
                place("gp-same", "Cafe Stored", "cafe", 4.0f, 20, -29.36610, -50.87720).toBuilder()
                        .id(8L)
                        .build();
        stubDb("cafe", List.of(stored));
        stubGoogle(
                List.of(place("gp-same", "Other Label", "cafe", 4.2f, 40, -29.37610, -50.87720)),
                null);

        // action
        var result = service.searchPlaces("cafe", USER, null, null, null);

        // validation
        assertEquals(1, result.getPlaces().size());
        assertEquals("Cafe Stored", result.getPlaces().get(0).getName());
    }

    @Test
    @DisplayName("Must not bring back a pending local place through the Google hit")
    void googleHitDoesNotRestorePendingLocalPlace() {
        // cenary
        Place open = place("gp-open", "Cafe Open", "cafe", 4.2f, 20, -29.36610, -50.87720);
        Place pending =
                place("gp-pending", "Cafe Hidden", "cafe", 4.5f, 20, -29.36610, -50.87720)
                        .toBuilder()
                        .visibility(br.voy.domain.entity.PlaceVisibility.PENDING_REVIEW)
                        .build();
        stubDb("cafe", List.of(open, pending));
        stubGoogle(
                List.of(place("gp-pending", "Cafe Hidden", "cafe", 4.5f, 20, -29.36610, -50.87720)),
                null);

        // action
        var result = service.searchPlaces("cafe", USER, null, null, null);

        // validation
        assertEquals(List.of("Cafe Open"), namesOf(result));
        assertTrue(idsOf(result).stream().noneMatch("gp-pending"::equals));
    }

    @Test
    @DisplayName("Must keep a Google winner leftover when its name does not contain the query")
    void pageTwoReturnsGoogleWinnerWhoseNameDoesNotContainTheQuery() {
        // cenary
        ReflectionTestUtils.setField(service, "pageSize", 20);
        List<Place> dbPlaces = cafeRows("gp-db-", "Cafe Db ", 9, 4.0f, 20, -29.36610);
        dbPlaces.add(place("gp-loser", "Cafe Pair", "cafe", 5.0f, 2, -29.36910, -50.87720));
        stubDb("cafe", dbPlaces);
        List<Place> googlePlaces = cafeRows("gp-g-", "Cafe G ", 15, 4.1f, 30, -29.36710);
        googlePlaces.add(place("gp-winner", "Café Pair", "cafe", 4.5f, 1316, -29.36914, -50.87720));
        stubGoogle(googlePlaces, "g2");

        // action
        var firstPage = service.searchPlaces("cafe", USER, null, null, null);
        var secondPage = nextCafePage(firstPage);

        // validation
        assertEquals(20, firstPage.getPlaces().size());
        assertTrue(idsOf(firstPage).stream().noneMatch("gp-winner"::equals));
        assertTrue(idsOf(secondPage).contains("gp-winner"));
        assertTrue(idsOf(secondPage).stream().noneMatch("gp-loser"::equals));
        verify(googlePlacesPort, times(2))
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());
    }

    @Test
    @DisplayName("Must call Google once when the first Google page does not fill the page")
    void searchCallsGoogleOnceWhenFirstGooglePageIsShort() {
        // cenary
        stubDb("cafe", List.of(place("gp-db", "Cafe Db", "cafe", 4.0f, 20, -29.36610, -50.87720)));
        stubGoogle(
                List.of(place("gp-g", "Cafe Google", "cafe", 4.1f, 30, -29.36610, -50.87720)),
                "g2");

        // action
        var result = service.searchPlaces("cafe", USER, null, null, null);

        // validation
        assertEquals(2, result.getPlaces().size());
        assertNotNull(result.getNextTokenPage());
        verify(googlePlacesPort, times(1))
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());
        verify(googlePlacesPort, never())
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), eq("g2"));
    }

    @Test
    @DisplayName("Must return empty when DB and Google have no matches")
    void mustReturnEmptyWhenNoMatches() {
        stubDb("zzz", List.of());
        stubEmptyGoogle();

        var result = service.searchPlaces("zzz", USER, null, null, null);

        assertTrue(result.getPlaces().isEmpty());
        assertNull(result.getNextTokenPage());
    }

    private void stubOrderedSpots() {
        stubDb(
                "spot",
                List.of(
                        place("gp1", "Low", "restaurant", 3.0f, 200, -29.37, -50.88),
                        place("gp2", "High", "restaurant", 4.9f, 10, -29.38, -50.89),
                        place("gp3", "Mid", "restaurant", 4.0f, 50, -29.39, -50.90)));
    }

    private NearbyPlaces nextCafePage(NearbyPlaces firstPage) {
        assertNotNull(firstPage.getNextTokenPage());
        return service.searchPlaces("cafe", USER, null, null, firstPage.getNextTokenPage());
    }

    private void stubGoogle(List<Place> places, String nextToken) {
        doReturn(new NearbyPlaces(places, nextToken))
                .when(googlePlacesPort)
                .textSearch(eq("cafe"), any(), anyInt(), isNull(), isNull());
    }

    private void stubDb(String term, List<Place> places) {
        when(placeRepository.findPlacesByNameContaining(term)).thenReturn(places);
    }

    private void stubEmptyGoogle() {
        when(googlePlacesPort.textSearch(anyString(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    private static List<String> namesOf(NearbyPlaces result) {
        return result.getPlaces().stream().map(Place::getName).collect(Collectors.toList());
    }

    private static List<String> idsOf(NearbyPlaces result) {
        return result.getPlaces().stream()
                .map(Place::getGooglePlaceId)
                .collect(Collectors.toList());
    }

    private static List<Place> cafeRows(
            String idPrefix,
            String namePrefix,
            int count,
            float rating,
            int total,
            double latitude) {
        return SearchPlacesServiceTestSupport.cafeRows(
                idPrefix, namePrefix, count, rating, total, latitude);
    }

    private static Place localPlace(Long id, String name, double latitude) {
        return SearchPlacesServiceTestSupport.localPlace(id, name, latitude);
    }

    private static Place place(
            String googlePlaceId,
            String name,
            String googleTypes,
            Float rating,
            Integer userRatingsTotal,
            double latitude,
            double longitude) {
        return SearchPlacesServiceTestSupport.place(
                googlePlaceId, name, googleTypes, rating, userRatingsTotal, latitude, longitude);
    }
}
