package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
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
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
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
        ReflectionTestUtils.setField(service, "photoBudgetMs", 5000L);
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
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("Must filter by Portuguese type labels mapped to google_types")
    void mustFilterByPortugueseTypeLabels() {
        stubNearby(List.of());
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
        verify(placeRepository).findPlacesByGooglePlaceIds(anyList());
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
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
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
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
        verify(googlePlacesPort)
                .textSearchWithoutPhotos(eq("x"), eq(USER), anyInt(), isNull(), isNull());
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
        verify(placeRepository, never())
                .findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt());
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
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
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
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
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
    @DisplayName("Must skip Google when nearby restaurants fill the page for restaurante")
    void mustSkipGoogleWhenNearbyRestaurantsFillPage() {
        stubDb("restaurante", List.of());
        stubNearby(restaurants(20));

        var result = service.searchPlaces("restaurante", USER, null, null, null);

        assertEquals(20, result.getPlaces().size());
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never()).fetchListPhoto(anyString());
    }

    @Test
    @DisplayName("Must dedup the local union by googlePlaceId")
    void mustDedupLocalUnionByGooglePlaceId() {
        Place shared = place("gp-shared", "Outback", "restaurant", 4.5f, 10, -29.37, -50.88);
        stubDb("restaurante", List.of(shared));
        stubNearby(List.of(shared, place("gp-2", "Madero", "restaurant", 4.2f, 8, -29.38, -50.89)));
        stubEmptyGoogle();

        var result = service.searchPlaces("restaurante", USER, null, null, null);

        assertEquals(2, result.getPlaces().size());
        assertEquals(
                Set.of("gp-shared", "gp-2"),
                result.getPlaces().stream()
                        .map(Place::getGooglePlaceId)
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("Pizza plus Restaurantes filters by name and does not union nearby")
    void pizzaPlusRestaurantesDoesNotUnionNearby() {
        stubDb(
                "Pizza",
                List.of(place("gp1", "Pizza Guys", "restaurant", 4.2f, 10, -29.37, -50.88)));
        stubEmptyGoogle();

        var result = service.searchPlaces("Pizza", USER, List.of("Restaurantes"), null, null);

        assertEquals(List.of("Pizza Guys"), namesOf(result));
        verify(placeRepository, never())
                .findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt());
    }

    @Test
    @DisplayName("Must reuse stored photo for a Google hit already in the catalog")
    void mustReuseStoredPhotoForExistingGoogleHit() {
        stubDb("rock", List.of());
        Place googleHit =
                place("gp-stored", "Rock Stored", "restaurant", 4.4f, 12, -29.37, -50.88)
                        .toBuilder()
                        .principalPhoto("stored-ref")
                        .build();
        Place stored =
                googleHit.toBuilder()
                        .id(44L)
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("stored-ref")
                                                .imageBase64("c3RvcmVk")
                                                .build()))
                        .build();
        doReturn(new NearbyPlaces(List.of(googleHit), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("rock"), any(), anyInt(), isNull(), isNull());
        when(placeRepository.findPlacesByGooglePlaceIds(anyList())).thenReturn(List.of(stored));

        var result = service.searchPlaces("rock", USER, null, null, null);

        assertEquals(1, result.getPlaces().size());
        assertEquals(44L, result.getPlaces().get(0).getId());
        assertEquals("c3RvcmVk", result.getPlaces().get(0).principalPhotoBase64());
        verify(googlePlacesPort, never()).fetchListPhoto(anyString());
        verify(placePersistService).saveIfAbsent(any());
    }

    @Test
    @DisplayName("Must fetch list photo only for current page rows without a banner")
    void mustFetchPhotoOnlyForCurrentPageRowsWithoutBanner() {
        ReflectionTestUtils.setField(service, "pageSize", 2);
        stubDb("rock", List.of());
        Place first =
                place("gp-a", "Rock A", "restaurant", 4.0f, 10, -29.3661, -50.8772).toBuilder()
                        .id(1L)
                        .principalPhoto("ref-a")
                        .build();
        Place second =
                place("gp-b", "Rock B", "restaurant", 4.0f, 10, -29.3662, -50.8773).toBuilder()
                        .id(2L)
                        .principalPhoto("ref-b")
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("ref-b")
                                                .imageBase64("YmFzZTY0Yg==")
                                                .build()))
                        .build();
        Place offPage =
                place("gp-c", "Rock C", "restaurant", 4.0f, 10, -29.50, -51.00).toBuilder()
                        .id(3L)
                        .principalPhoto("ref-c")
                        .build();
        doReturn(new NearbyPlaces(List.of(first, second, offPage), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("rock"), any(), anyInt(), isNull(), isNull());
        when(placeRepository.findPlacesByGooglePlaceIds(anyList()))
                .thenReturn(List.of(first, second, offPage));
        when(placeRepository.findAllPlacePhotoById(1L)).thenReturn(Optional.of(List.of()));
        when(googlePlacesPort.fetchListPhoto("ref-a"))
                .thenReturn(
                        PlacePhoto.builder()
                                .photoReference("ref-a")
                                .imageBase64("YmFzZTY0YQ==")
                                .build());

        var result = service.searchPlaces("rock", USER, null, null, null);

        assertEquals(2, result.getPlaces().size());
        verify(googlePlacesPort).fetchListPhoto("ref-a");
        verify(googlePlacesPort, never()).fetchListPhoto("ref-b");
        verify(googlePlacesPort, never()).fetchListPhoto("ref-c");
        verify(placeRepository).savePlacePhoto(eq(1L), any());
    }

    @Test
    @DisplayName("Must skip photo insert when the reference is already stored")
    void mustSkipPhotoInsertWhenReferenceAlreadyStored() {
        stubDb("rock", List.of());
        Place googleHit =
                place("gp-dup", "Rock Dup", "restaurant", 4.1f, 9, -29.37, -50.88).toBuilder()
                        .id(9L)
                        .principalPhoto("dup-ref")
                        .build();
        doReturn(new NearbyPlaces(List.of(googleHit), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("rock"), any(), anyInt(), isNull(), isNull());
        when(placeRepository.findPlacesByGooglePlaceIds(anyList())).thenReturn(List.of(googleHit));
        when(placeRepository.findAllPlacePhotoById(9L))
                .thenReturn(
                        Optional.of(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("dup-ref")
                                                .imageBase64("")
                                                .build())));
        when(googlePlacesPort.fetchListPhoto("dup-ref"))
                .thenReturn(
                        PlacePhoto.builder().photoReference("dup-ref").imageBase64("ZHVw").build());

        service.searchPlaces("rock", USER, null, null, null);

        verify(placeRepository, never()).savePlacePhoto(eq(9L), any());
    }

    @Test
    @DisplayName("Must return the place without a banner when the photo budget is exhausted")
    void mustReturnPlaceWithoutBannerWhenPhotoBudgetExhausted() {
        ReflectionTestUtils.setField(service, "photoBudgetMs", 0L);
        stubDb("rock", List.of());
        Place googleHit =
                place("gp-slow", "Rock Slow", "restaurant", 4.0f, 10, -29.37, -50.88).toBuilder()
                        .id(7L)
                        .principalPhoto("slow-ref")
                        .build();
        doReturn(new NearbyPlaces(List.of(googleHit), null))
                .when(googlePlacesPort)
                .textSearchWithoutPhotos(eq("rock"), any(), anyInt(), isNull(), isNull());
        when(placeRepository.findPlacesByGooglePlaceIds(anyList())).thenReturn(List.of(googleHit));
        when(placeRepository.findAllPlacePhotoById(7L)).thenReturn(Optional.of(List.of()));

        var result = service.searchPlaces("rock", USER, null, null, null);

        assertEquals(1, result.getPlaces().size());
        assertNull(result.getPlaces().get(0).principalPhotoBase64());
        verify(googlePlacesPort, never()).fetchListPhoto(anyString());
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
        when(placeRepository.findPlacesByNameContaining(term)).thenReturn(places);
    }

    private void stubNearby(List<Place> places) {
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), eq(5000)))
                .thenReturn(places);
    }

    private void stubEmptyGoogle() {
        when(googlePlacesPort.textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    private static List<Place> restaurants(int count) {
        List<Place> places = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            places.add(
                    place(
                                    "rest-" + index,
                                    "House " + index,
                                    "restaurant",
                                    4.0f,
                                    10,
                                    -29.3661,
                                    -50.8772)
                            .toBuilder()
                            .photos(
                                    List.of(
                                            PlacePhoto.builder()
                                                    .photoReference("ref-" + index)
                                                    .imageBase64("AQIDBAU=")
                                                    .build()))
                            .principalPhoto("ref-" + index)
                            .build());
        }
        return places;
    }

    private static List<String> namesOf(NearbyPlaces result) {
        return result.getPlaces().stream().map(Place::getName).collect(Collectors.toList());
    }

    private static Place place(
            String googlePlaceId,
            String name,
            String googleTypes,
            Float rating,
            Integer userRatingsTotal,
            double latitude,
            double longitude) {
        return Place.builder()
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
    }
}
