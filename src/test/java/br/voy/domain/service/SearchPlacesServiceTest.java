package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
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
import br.voy.domain.entity.SearchSnapshot;
import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.exception.googlePlaces.NearbyPlaceInvalidRequestApiClientException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.SearchSnapshotPort;
import br.voy.domain.repository.PlaceRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchPlacesServiceTest {

    private static final double LATITUDE = -29.366054;
    private static final double LONGITUDE = -50.877113;
    private static final Coordinates USER = new Coordinates(LATITUDE, LONGITUDE);

    @Mock GooglePlacesPort googlePlacesPort;

    @Mock PlaceRepository placeRepository;

    @Mock PlacePersistService placePersistService;

    @Mock SearchSnapshotPort searchSnapshotPort;

    @InjectMocks SearchPlacesService service;

    private final Map<Long, Place> byId = new HashMap<>();
    private final Map<String, Place> byGoogleId = new HashMap<>();
    private final Map<String, SearchSnapshot> snapshots = new HashMap<>();
    private final AtomicLong nextId = new AtomicLong(1);
    private final List<Long> retryDelays = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "pageSize", 20);
        ReflectionTestUtils.setField(service, "earthRadiusKm", 6371.0);
        ReflectionTestUtils.setField(service, "paginationTtlSeconds", 1800L);
        service.retryPause = retryDelays::add;
        byId.clear();
        byGoogleId.clear();
        snapshots.clear();
        retryDelays.clear();
        nextId.set(1);
        when(placeRepository.findPlacesByGooglePlaceIds(anyList()))
                .thenAnswer(
                        invocation -> {
                            List<String> ids = invocation.getArgument(0);
                            List<Place> found = new ArrayList<>();
                            for (String id : ids) {
                                Place place = byGoogleId.get(id);
                                if (place != null) {
                                    found.add(place);
                                }
                            }
                            return found;
                        });
        when(placeRepository.findPlacesByIds(anyList()))
                .thenAnswer(
                        invocation -> {
                            List<Long> ids = invocation.getArgument(0);
                            List<Place> found = new ArrayList<>();
                            for (Long id : ids) {
                                Place place = byId.get(id);
                                if (place != null) {
                                    found.add(place);
                                }
                            }
                            java.util.Collections.reverse(found);
                            return found;
                        });
        when(searchSnapshotPort.put(anyList(), anyLong()))
                .thenAnswer(
                        invocation -> {
                            String key = "snap-" + snapshots.size();
                            snapshots.put(
                                    key,
                                    SearchSnapshot.builder()
                                            .id(key)
                                            .placeIds(new ArrayList<>(invocation.getArgument(0)))
                                            .expiresAtEpochMillis(invocation.getArgument(1))
                                            .build());
                            return Optional.of(key);
                        });
        when(searchSnapshotPort.get(anyString(), anyLong()))
                .thenAnswer(
                        invocation ->
                                Optional.ofNullable(snapshots.get(invocation.getArgument(0))));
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
        verify(googlePlacesPort)
                .textSearchWithoutPhotos(eq("hard"), any(), anyInt(), isNull(), isNull());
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
                .textSearchWithoutPhotos(eq("rock"), any(), anyInt(), isNull(), isNull());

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
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("Must reject invalid token")
    void mustTreatInvalidTokenAsInvalidPaginationToken() {
        stubDb("x", List.of(place("gp1", "X Place", "restaurant", 4.0f, 10, -29.37, -50.88)));
        stubEmptyGoogle();
        String unsigned =
                java.util.Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("100".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThrows(
                InvalidPaginationTokenException.class,
                () -> service.searchPlaces("x", USER, null, null, unsigned));
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("Must treat blank token as first page")
    void mustTreatBlankTokenAsFirstPage() {
        stubDb("x", List.of(place("gp1", "X Place", "restaurant", 4.0f, 10, -29.37, -50.88)));
        stubEmptyGoogle();

        var result = service.searchPlaces("x", USER, null, null, "  ");

        assertEquals(1, result.getPlaces().size());
        assertEquals("gp1", result.getPlaces().get(0).getGooglePlaceId());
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
                .textSearchWithoutPhotos(
                        eq("Pizza"), eq(USER), eq(5000), eq("tourist_attraction"), isNull());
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
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName(
            "Must resolve Google hits in one batch and never load a full gallery per candidate")
    void mustResolveGoogleHitsInOneBatchWithoutPerCandidateLookup() {
        stubDb("batch", List.of(place("db1", "Batch DB", "restaurant", 4.0f, 10, -29.37, -50.88)));
        Place googleHit = place("g1", "Batch Google", "restaurant", 4.1f, 11, -29.371, -50.881);
        doReturn(new NearbyPlaces(List.of(googleHit), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("batch"), any(), anyInt(), isNull(), isNull());

        var result = service.searchPlaces("batch", USER, null, null, null);

        assertEquals(2, result.getPlaces().size());
        verify(placeRepository, times(1)).findPlacesByGooglePlaceIds(anyList());
        verify(placeRepository, never()).findPlaceByGooglePlaceId(anyString());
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
        verify(googlePlacesPort)
                .textSearchWithoutPhotos(eq("Pizza"), eq(USER), eq(5000), isNull(), isNull());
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
                .textSearchWithoutPhotos(eq("Pizza"), any(), eq(5000), isNull(), isNull());

        Coordinates mountainView = new Coordinates(37.421998333333335, -122.084);
        var result =
                service.searchPlaces(
                        "Pizza", mountainView, null, PlaceSearchOrdination.MOST_RATED, null);

        assertEquals(List.of("Pizza Google", "Pizza Guys"), namesOf(result));
        verify(placePersistService, times(1)).saveIfAbsent(any());
        verify(googlePlacesPort)
                .textSearchWithoutPhotos(
                        eq("Pizza"), eq(mountainView), eq(5000), isNull(), isNull());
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

    @Test
    void mustKeepClosestOrderAcrossPagesWhenGoogleLaterPageHasNearerHit() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb("restaurante", List.of());
        Place far = place("g-far", "Far", "restaurant", 4.0f, 10, -29.385, -50.877);
        Place mid = place("g-mid", "Mid", "restaurant", 4.0f, 10, -29.376, -50.877);
        Place near = place("g-near", "Near", "restaurant", 4.0f, 10, -29.3662, -50.8772);
        doReturn(new NearbyPlaces(List.of(far, mid), "google-2"))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("restaurante"), any(), anyInt(), isNull(), isNull());
        doReturn(new NearbyPlaces(List.of(near), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(
                        eq("restaurante"), any(), anyInt(), isNull(), eq("google-2"));

        var first = service.searchPlaces("restaurante", USER, null, null, null);
        var second =
                service.searchPlaces("restaurante", USER, null, null, first.getNextTokenPage());

        assertEquals(List.of("Near", "Mid"), namesOf(first));
        assertEquals(List.of("Far"), namesOf(second));
        assertTrue(distance(second.getPlaces().get(0)) >= distance(first.getPlaces().get(1)));
    }

    @Test
    void mustEmitPagesAsSlicesOfTheCombinedSortedSet() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "slice",
                List.of(place("db-far", "DbFar", "restaurant", 4.0f, 10, -29.385, -50.877)));
        Place googleNear = place("g-near", "GNear", "restaurant", 4.0f, 10, -29.3662, -50.8772);
        Place googleMid = place("g-mid", "GMid", "restaurant", 4.0f, 10, -29.376, -50.877);
        doReturn(new NearbyPlaces(List.of(googleNear, googleMid), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("slice"), any(), anyInt(), isNull(), isNull());

        var first = service.searchPlaces("slice", USER, null, null, null);
        var second = service.searchPlaces("slice", USER, null, null, first.getNextTokenPage());

        assertEquals(List.of("GNear", "GMid"), namesOf(first));
        assertEquals(List.of("DbFar"), namesOf(second));
        assertEquals(List.of("GNear", "GMid", "DbFar"), concat(first, second));
    }

    @Test
    void mustEmitPagesAsSlicesOfTheLocalSortedSetWhenGoogleIsSkipped() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "local-slice",
                List.of(
                        place("a", "A", "restaurant", 4.0f, 10, -29.3661, -50.8772),
                        place("b", "B", "restaurant", 4.0f, 10, -29.3663, -50.8774),
                        place("c", "C", "restaurant", 4.0f, 10, -29.3665, -50.8776)));

        var first = service.searchPlaces("local-slice", USER, null, null, null);
        var second =
                service.searchPlaces("local-slice", USER, null, null, first.getNextTokenPage());

        assertEquals(List.of("A", "B"), namesOf(first));
        assertEquals(List.of("C"), namesOf(second));
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    void mustKeepSnapshotOrderWhenFindPlacesByIdsDoesNotPreserveOrder() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "reorder",
                List.of(
                        place("d", "Far", "restaurant", 4.0f, 10, -29.385, -50.877),
                        place("c", "Mid", "restaurant", 4.0f, 10, -29.376, -50.877),
                        place("b", "Near", "restaurant", 4.0f, 10, -29.3663, -50.8774),
                        place("a", "Nearer", "restaurant", 4.0f, 10, -29.3661, -50.8772)));

        var first = service.searchPlaces("reorder", USER, null, null, null);
        var second = service.searchPlaces("reorder", USER, null, null, first.getNextTokenPage());

        assertEquals(List.of("Nearer", "Near"), namesOf(first));
        assertEquals(List.of("Mid", "Far"), namesOf(second));
        assertEquals(List.of("Nearer", "Near", "Mid", "Far"), concat(first, second));
    }

    @Test
    void mustKeepMostRatedOrderAcrossPages() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "rated",
                List.of(
                        place("r1", "High", "restaurant", 4.9f, 10, -29.37, -50.88),
                        place("r2", "Mid", "restaurant", 4.5f, 10, -29.38, -50.89),
                        place("r3", "Low", "restaurant", 4.0f, 10, -29.39, -50.90)));

        var first =
                service.searchPlaces("rated", USER, null, PlaceSearchOrdination.MOST_RATED, null);
        var second =
                service.searchPlaces(
                        "rated",
                        USER,
                        null,
                        PlaceSearchOrdination.MOST_RATED,
                        first.getNextTokenPage());

        assertEquals(List.of("High", "Mid"), namesOf(first));
        assertEquals(List.of("Low"), namesOf(second));
        assertTrue(first.getPlaces().get(1).getRating() >= second.getPlaces().get(0).getRating());
    }

    @Test
    void mustKeepMostRatedOrderWhenGoogleLaterPageHasHigherRating() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb("rated-google", List.of());
        Place low = place("g-low", "Low", "restaurant", 3.1f, 10, -29.37, -50.88);
        Place mid = place("g-mid", "Mid", "restaurant", 3.8f, 10, -29.38, -50.89);
        Place high = place("g-high", "High", "restaurant", 4.9f, 10, -29.39, -50.90);
        doReturn(new NearbyPlaces(List.of(low, mid), "google-2"))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("rated-google"), any(), anyInt(), isNull(), isNull());
        doReturn(new NearbyPlaces(List.of(high), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(
                        eq("rated-google"), any(), anyInt(), isNull(), eq("google-2"));

        var first =
                service.searchPlaces(
                        "rated-google", USER, null, PlaceSearchOrdination.MOST_RATED, null);
        var second =
                service.searchPlaces(
                        "rated-google",
                        USER,
                        null,
                        PlaceSearchOrdination.MOST_RATED,
                        first.getNextTokenPage());

        assertEquals(List.of("High", "Mid"), namesOf(first));
        assertEquals(List.of("Low"), namesOf(second));
        assertTrue(first.getPlaces().get(1).getRating() >= second.getPlaces().get(0).getRating());
    }

    @Test
    void mustKeepMostCommentedOrderAcrossPages() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "commented",
                List.of(
                        place("c1", "Many", "restaurant", 4.0f, 500, -29.37, -50.88),
                        place("c2", "Some", "restaurant", 4.0f, 50, -29.38, -50.89),
                        place("c3", "Few", "restaurant", 4.0f, 5, -29.39, -50.90)));

        var first =
                service.searchPlaces(
                        "commented", USER, null, PlaceSearchOrdination.MOST_COMMENTED, null);
        var second =
                service.searchPlaces(
                        "commented",
                        USER,
                        null,
                        PlaceSearchOrdination.MOST_COMMENTED,
                        first.getNextTokenPage());

        assertEquals(List.of("Many", "Some"), namesOf(first));
        assertEquals(List.of("Few"), namesOf(second));
        assertTrue(
                first.getPlaces().get(1).getUserRatingsTotal()
                        >= second.getPlaces().get(0).getUserRatingsTotal());
    }

    @Test
    void mustKeepMostCommentedOrderWhenGoogleLaterPageHasMoreComments() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb("commented-google", List.of());
        Place few = place("g-few", "Few", "restaurant", 4.0f, 5, -29.37, -50.88);
        Place some = place("g-some", "Some", "restaurant", 4.0f, 40, -29.38, -50.89);
        Place many = place("g-many", "Many", "restaurant", 4.0f, 400, -29.39, -50.90);
        doReturn(new NearbyPlaces(List.of(few, some), "google-2"))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(
                        eq("commented-google"), any(), anyInt(), isNull(), isNull());
        doReturn(new NearbyPlaces(List.of(many), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(
                        eq("commented-google"), any(), anyInt(), isNull(), eq("google-2"));

        var first =
                service.searchPlaces(
                        "commented-google", USER, null, PlaceSearchOrdination.MOST_COMMENTED, null);
        var second =
                service.searchPlaces(
                        "commented-google",
                        USER,
                        null,
                        PlaceSearchOrdination.MOST_COMMENTED,
                        first.getNextTokenPage());

        assertEquals(List.of("Many", "Some"), namesOf(first));
        assertEquals(List.of("Few"), namesOf(second));
        assertTrue(
                first.getPlaces().get(1).getUserRatingsTotal()
                        >= second.getPlaces().get(0).getUserRatingsTotal());
    }

    @Test
    void mustPlaceNearerGoogleHitOnFirstPageWhenLocalPageIsShort() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "short",
                List.of(place("db-far", "DbFar", "restaurant", 4.0f, 10, -29.385, -50.877)));
        Place googleNear = place("g-near", "GNear", "restaurant", 4.0f, 10, -29.3662, -50.8772);
        doReturn(new NearbyPlaces(List.of(googleNear), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("short"), any(), anyInt(), isNull(), isNull());

        var first = service.searchPlaces("short", USER, null, null, null);

        assertEquals("GNear", first.getPlaces().get(0).getName());
    }

    @Test
    void mustNotCallGoogleOnValidContinuation() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "cont",
                List.of(
                        place("a", "A", "restaurant", 4.0f, 10, -29.3661, -50.8772),
                        place("b", "B", "restaurant", 4.0f, 10, -29.3663, -50.8774),
                        place("c", "C", "restaurant", 4.0f, 10, -29.3665, -50.8776)));
        var first = service.searchPlaces("cont", USER, null, null, null);
        service.searchPlaces("cont", USER, null, null, first.getNextTokenPage());
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    void mustWalkGoogleTextSearchPagesUntilExhaustedOrCap() {
        stubDb("walk", List.of());
        doReturn(
                        new NearbyPlaces(
                                List.of(place("p1", "P1", "restaurant", 4f, 1, -29.37, -50.88)),
                                "t2"))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("walk"), any(), anyInt(), isNull(), isNull());
        doReturn(
                        new NearbyPlaces(
                                List.of(place("p2", "P2", "restaurant", 4f, 1, -29.371, -50.88)),
                                "t3"))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("walk"), any(), anyInt(), isNull(), eq("t2"));
        doReturn(
                        new NearbyPlaces(
                                List.of(place("p3", "P3", "restaurant", 4f, 1, -29.372, -50.88)),
                                "t4"))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("walk"), any(), anyInt(), isNull(), eq("t3"));

        var result = service.searchPlaces("walk", USER, null, null, null);

        assertEquals(3, result.getPlaces().size());
        verify(googlePlacesPort, times(3))
                .textSearchWithoutPhotos(eq("walk"), any(), anyInt(), isNull(), any());
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(eq("walk"), any(), anyInt(), isNull(), eq("t4"));
    }

    @Test
    void mustRetryGoogleTextSearchWhenPageTokenIsNotReady() {
        stubDb("retry", List.of());
        doReturn(
                        new NearbyPlaces(
                                List.of(place("p1", "P1", "restaurant", 4f, 1, -29.37, -50.88)),
                                "t2"))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("retry"), any(), anyInt(), isNull(), isNull());
        when(googlePlacesPort.textSearchWithoutPhotos(
                        eq("retry"), any(), anyInt(), isNull(), eq("t2")))
                .thenThrow(new NearbyPlaceInvalidRequestApiClientException(new RuntimeException()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(place("p2", "P2", "restaurant", 4f, 1, -29.371, -50.88)),
                                null));

        var result = service.searchPlaces("retry", USER, null, null, null);

        assertEquals(2, result.getPlaces().size());
        assertEquals(List.of(2_000L), retryDelays);
    }

    @Test
    void mustRejectContinuationWhenSearchBindingChanges() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb(
                "bind",
                List.of(
                        place("a", "A", "restaurant", 4.0f, 10, -29.3661, -50.8772),
                        place("b", "B", "restaurant", 4.0f, 10, -29.3663, -50.8774),
                        place("c", "C", "restaurant", 4.0f, 10, -29.3665, -50.8776)));
        var first = service.searchPlaces("bind", USER, null, null, null);

        assertThrows(
                InvalidPaginationTokenException.class,
                () -> service.searchPlaces("other", USER, null, null, first.getNextTokenPage()));
        assertThrows(
                InvalidPaginationTokenException.class,
                () ->
                        service.searchPlaces(
                                "bind",
                                new Coordinates(LATITUDE + 0.01, LONGITUDE),
                                null,
                                null,
                                first.getNextTokenPage()));
        assertThrows(
                InvalidPaginationTokenException.class,
                () ->
                        service.searchPlaces(
                                "bind",
                                USER,
                                List.of("Restaurantes"),
                                null,
                                first.getNextTokenPage()));
        assertThrows(
                InvalidPaginationTokenException.class,
                () ->
                        service.searchPlaces(
                                "bind",
                                USER,
                                null,
                                PlaceSearchOrdination.MOST_RATED,
                                first.getNextTokenPage()));
    }

    private void stubOrderedSpots() {
        stubDb(
                "spot",
                List.of(
                        place("gp1", "Low", "restaurant", 3.0f, 200, -29.37, -50.88),
                        place("gp2", "High", "restaurant", 4.9f, 10, -29.38, -50.89),
                        place("gp3", "Mid", "restaurant", 4.0f, 50, -29.39, -50.90)));
    }

    private void stubDb(String term, List<Place> places) {
        for (Place place : places) {
            remember(place);
        }
        when(placeRepository.findPlacesByNameContaining(term)).thenReturn(places);
    }

    private void stubEmptyGoogle() {
        when(googlePlacesPort.textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    private void remember(Place place) {
        if (place.getId() == null) {
            place = place.toBuilder().id(nextId.getAndIncrement()).build();
        }
        byId.put(place.getId(), place);
        if (place.getGooglePlaceId() != null) {
            byGoogleId.put(place.getGooglePlaceId(), place);
        }
    }

    private static List<String> namesOf(NearbyPlaces result) {
        return result.getPlaces().stream().map(Place::getName).collect(Collectors.toList());
    }

    private static List<String> concat(NearbyPlaces first, NearbyPlaces second) {
        List<String> names = new ArrayList<>(namesOf(first));
        names.addAll(namesOf(second));
        return names;
    }

    private static double distance(Place place) {
        return Double.parseDouble(place.getDistanceFromUserLocation().replace(" km", "").trim());
    }

    private Place place(
            String googlePlaceId,
            String name,
            String googleTypes,
            Float rating,
            Integer userRatingsTotal,
            double latitude,
            double longitude) {
        Place built =
                Place.builder()
                        .id(nextId.getAndIncrement())
                        .googlePlaceId(googlePlaceId)
                        .name(name)
                        .googleTypes(googleTypes)
                        .rating(rating)
                        .userRatingsTotal(userRatingsTotal)
                        .address(name + " address")
                        .city("Gramado")
                        .latitude(latitude)
                        .longitude(longitude)
                        .photos(new ArrayList<>())
                        .build();
        remember(built);
        return built;
    }
}
