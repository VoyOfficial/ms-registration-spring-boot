package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.BusinessHours;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.exception.PlacePageSizeExceededException;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import br.voy.domain.utils.BoundingBox;
import br.voy.domain.utils.PaginationTokenEncoder;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
public class GetRecommendedPlacesServiceTest {

    @Mock private PlaceRepository placeRepository;

    @Mock private UserSavedPlaceRepository userSavedPlaceRepository;

    @Mock private CurrentUserPort currentUserPort;

    @InjectMocks private GetRecommendedPlacesService placeService;

    @BeforeEach
    public void setup() {
        MockitoAnnotations.openMocks(this);
        ReflectionTestUtils.setField(placeService, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(placeService, "INCREMENTAL_BOUNDING_BOX_RADIUS_KM", 5.0);
        ReflectionTestUtils.setField(placeService, "MAX_PLACE_SIZE_LIST", 5);
        ReflectionTestUtils.setField(placeService, "LIMIT_MAX_BOUNDING_BOX", 50);
        ReflectionTestUtils.setField(placeService, "EARTH_RADIUS_KM", 6371.0);
        ReflectionTestUtils.setField(placeService, "MAX_PAGE_SIZE", 50);
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve retornar cinco lugares recomendados próximos da localização do usuário")
    void testGetRecommendedPlacesShouldReturnFiveNearbyRecommendedPlacesToUsersLocation() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertFalse(response.isEmpty(), "esperado que a response não seja vazio");
        assertTrue(response.size() <= 5, "esperado que a response tenha apenas 5 lugares");
    }

    @Test
    @DisplayName("O método GetRecommendedPlaces deve remover lugares para além do raio de busca")
    void testFilterByHaversineShouldRemovePlacesLocatedFarFromRadius() {

        List<Place> placeList = new ArrayList<>();
        placeList.add(generateFarPlace());
        for (int i = 0; i < 5; i++) {
            placeList.add(generatePlaceList().get(i));
        }

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(placeList));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertFalse(response.isEmpty(), "esperado que a response não seja vazio");
        assertTrue(response.size() <= 5, "esperado que a response tenha apenas 5 lugares");
        assertNotEquals(
                "Far Place", response.get(0).getName(), "esperado que esse lugar seja removido");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve lançar uma exceção quando o repositório retornar uma lista vazio")
    void testGetRecommendedPlacesShouldRemovePlacesWithoutEndRecommendationDate() {

        List<Place> placeList = new ArrayList<>();
        placeList.add(generateNonEndRecommendationPlace());
        for (int i = 0; i < 5; i++) {
            placeList.add(generatePlaceList().get(i));
        }

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(placeList));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertFalse(response.isEmpty(), "esperado que a response não seja vazio");
        assertTrue(response.size() <= 5, "esperado que a response tenha apenas 5 lugares");
        assertNotEquals(
                "generateNonEndRecommendationPlace",
                response.get(0).getName(),
                "esperado que esse lugar seja removido");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve remover o place quando o end date for antes de hoje")
    void testGetRecommendedPlacesShouldRemovePlacesEndRecommendationDateBeforeToday() {

        List<Place> placeList = new ArrayList<>();
        placeList.add(generateEndRecommendationBeforeTodayPlace());
        for (int i = 0; i < 5; i++) {
            placeList.add(generatePlaceList().get(i));
        }

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(placeList));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertFalse(response.isEmpty(), "esperado que a response não seja vazio");
        assertTrue(response.size() <= 5, "esperado que a response tenha apenas 5 lugares");
        assertNotEquals(
                "generateEndRecommendationBeforeTodayPlace",
                response.get(0).getName(),
                "esperado que esse lugar seja removido");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve retornar cinco lugares recomendados próximos da localização do usuário com um raio de busca providenciado")
    void testGetRecommendedPlacesShouldUseProvidedRadiusWhenProvidedRadiusIsPositive() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, 30.0);

        assertNotNull(response, "esperado que a response não seja null");
        assertFalse(response.isEmpty(), "esperado que a response não seja vazio");
        assertTrue(response.size() <= 5, "esperado que a response tenha apenas 5 lugares");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve utilizar o raio de busca padrão quando o providenciado for negativo")
    void testGetRecommendedPlacesShouldUseDefaultRadiusWhenProvidedRadiusIsZeroOrNegative() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, -30.0);

        assertNotNull(response, "esperado que a response não seja null");
        assertFalse(response.isEmpty(), "esperado que a response não seja vazio");
        assertTrue(response.size() <= 5, "esperado que a response tenha apenas 5 lugares");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve lançar uma exceção quando o raio de busca providenciado for maior que o limite")
    void testGetRecommendedPlacesThrowsExceptionWhenRadiusExceedsLimit() {

        PlaceSearchRangeExceededException exception =
                assertThrows(
                        PlaceSearchRangeExceededException.class,
                        () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, 130.0));

        assertEquals(PlaceSearchRangeExceededException.MESSAGE_KEY, exception.getMessage());
        assertEquals(50.0, exception.getLimitKm());
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve lançar uma exceção quando o repositório retornar um optional vazio")
    void testGetRecommendedPlacesThrowsExceptionWhenRepositoryReturnEmpty() {

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.empty());

        RecommendedPlacesNotFoundException exception =
                assertThrows(
                        RecommendedPlacesNotFoundException.class,
                        () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null));

        assertEquals(RecommendedPlacesNotFoundException.MESSAGE_KEY, exception.getMessage());
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces deve lançar uma exceção quando o repositório retornar uma lista vazio")
    void testGetRecommendedPlacesThrowsExceptionWhenRepositoryReturnEmptyList() {

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(new ArrayList<>()));

        RecommendedPlacesNotFoundException exception =
                assertThrows(
                        RecommendedPlacesNotFoundException.class,
                        () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null));

        assertEquals(RecommendedPlacesNotFoundException.MESSAGE_KEY, exception.getMessage());
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces com paginação deve retornar a primeira página de resultados")
    void testGetRecommendedPlacesWithPaginationShouldReturnFirstPage() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertNotNull(response.getPlaces(), "esperado que a lista de lugares não seja null");
        assertFalse(response.getPlaces().isEmpty(), "esperado que a response não seja vazio");
        assertEquals(3, response.getPlaces().size(), "esperado que a response tenha 3 lugares");
        assertNotNull(
                response.getNextTokenPage(), "esperado que tenha um token para a próxima página");

        assertTrue(
                response.getNextTokenPage().length() > 10,
                "esperado que o token seja maior que 10 caracteres");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces com paginação deve decodificar o token corretamente")
    void testGetRecommendedPlacesWithPaginationShouldDecodeTokenCorrectly() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        String token = PaginationTokenEncoder.encode(3);

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, token);

        assertNotNull(response, "esperado que a response não seja null");
        assertNotNull(response.getPlaces(), "esperado que a lista de lugares não seja null");
        assertFalse(response.getPlaces().isEmpty(), "esperado que a response não seja vazio");
        assertEquals(3, response.getPlaces().size(), "esperado que a response tenha 3 lugares");
    }

    @Test
    @DisplayName("O método GetRecommendedPlaces com paginação deve retornar token codificado")
    void testGetRecommendedPlacesWithPaginationShouldReturnEncodedToken() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, null);

        assertNotNull(
                response.getNextTokenPage(), "esperado que tenha um token para a próxima página");

        PaginationTokenEncoder.PaginationState decodedState =
                PaginationTokenEncoder.decode(response.getNextTokenPage());
        assertEquals(3, decodedState.getOffset(), "esperado que o token decodificado seja '3'");

        assertTrue(
                response.getNextTokenPage().length() > 10,
                "esperado que o token seja opaco e longo");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces com paginação não deve retornar token quando não houver mais páginas")
    void testGetRecommendedPlacesWithPaginationShouldNotReturnTokenWhenNoMorePages() {
        List<Place> fivePlaces = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            fivePlaces.add(generatePlaceList().get(i));
        }

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(fivePlaces));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertEquals(5, response.getPlaces().size(), "esperado que a response tenha 5 lugares");
        assertNull(
                response.getNextTokenPage(),
                "esperado que não tenha token quando não há mais páginas");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces com paginação deve usar pageSize padrão quando não providenciado")
    void testGetRecommendedPlacesWithPaginationShouldUseDefaultPageSize() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, null, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertTrue(
                response.getPlaces().size() <= 5,
                "esperado que a response use o pageSize padrão de 5");
    }

    @Test
    @DisplayName("O método GetRecommendedPlaces com paginação deve lidar com token inválido")
    void testGetRecommendedPlacesWithPaginationShouldHandleInvalidToken() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var response =
                placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, "invalid-token");

        assertNotNull(response, "esperado que a response não seja null");
        assertNotNull(
                response.getPlaces(), "esperado que comece da primeira página com token inválido");
        assertEquals(3, response.getPlaces().size(), "esperado que a response tenha 3 lugares");
    }

    @Test
    @DisplayName("O método GetRecommendedPlaces com paginação deve navegar por múltiplas páginas")
    void testGetRecommendedPlacesWithPaginationShouldNavigateThroughMultiplePages() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        var page1 = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, null);
        assertNotNull(page1, "esperado que a primeira página não seja null");
        assertEquals(3, page1.getPlaces().size(), "esperado que a primeira página tenha 3 lugares");
        assertNotNull(page1.getNextTokenPage(), "esperado que tenha token para próxima página");

        var page2 =
                placeService.getRecommendedPlaces(
                        -29.35995, -50.84805, null, 3, page1.getNextTokenPage());
        assertNotNull(page2, "esperado que a segunda página não seja null");
        assertEquals(3, page2.getPlaces().size(), "esperado que a segunda página tenha 3 lugares");

        assertNotEquals(
                page1.getPlaces().get(0).getGooglePlaceId(),
                page2.getPlaces().get(0).getGooglePlaceId(),
                "esperado que as páginas tenham lugares diferentes");
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces com paginação deve lançar exceção quando raio exceder limite")
    void testGetRecommendedPlacesWithPaginationThrowsExceptionWhenRadiusExceedsLimit() {
        PlaceSearchRangeExceededException exception =
                assertThrows(
                        PlaceSearchRangeExceededException.class,
                        () ->
                                placeService.getRecommendedPlaces(
                                        -29.35995, -50.84805, 130.0, 5, null));

        assertEquals(PlaceSearchRangeExceededException.MESSAGE_KEY, exception.getMessage());
        assertEquals(50.0, exception.getLimitKm());
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces com paginação deve retornar lista vazia quando o offset for maior que o total")
    void testGetRecommendedPlacesWithPaginationReturnsEmptyWhenOffsetExceedsTotal() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));

        String nextPageToken = PaginationTokenEncoder.encode(10_000);
        var response =
                placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, nextPageToken);

        assertNotNull(response);
        assertTrue(response.getPlaces().isEmpty());
        assertNull(response.getNextTokenPage());
    }

    @Test
    @DisplayName(
            "O método GetRecommendedPlaces com paginação deve lançar exceção quando pageSize exceder o máximo")
    void testGetRecommendedPlacesWithPaginationThrowsWhenPageSizeExceedsMax() {
        PlacePageSizeExceededException exception =
                assertThrows(
                        PlacePageSizeExceededException.class,
                        () ->
                                placeService.getRecommendedPlaces(
                                        -29.35995, -50.84805, null, 51, null));

        assertEquals(PlacePageSizeExceededException.MESSAGE_KEY, exception.getMessage());
        assertEquals(50, exception.getMaxPageSize());
    }

    @Test
    @DisplayName("O método GetRecommendedPlaces com paginação deve remover lugares expirados")
    void testGetRecommendedPlacesWithPaginationShouldRemoveExpiredPlaces() {
        List<Place> placeList = new ArrayList<>();
        placeList.add(generateEndRecommendationBeforeTodayPlace());
        for (int i = 0; i < 5; i++) {
            placeList.add(generatePlaceList().get(i));
        }

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(placeList));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null);

        assertNotNull(response, "esperado que a response não seja null");
        assertFalse(response.getPlaces().isEmpty(), "esperado que a response não seja vazio");
        assertTrue(
                response.getPlaces().size() <= 5,
                "esperado que a response tenha no máximo 5 lugares");

        boolean hasExpiredPlace =
                response.getPlaces().stream()
                        .anyMatch(
                                place ->
                                        "generateEndRecommendationBeforeTodayPlace"
                                                .equals(place.getName()));
        assertFalse(hasExpiredPlace, "esperado que o lugar expirado seja removido");
    }

    @Test
    @DisplayName("Should mark place as saved when user has saved it")
    void shouldMarkPlaceAsSavedWhenUserHasSavedIt() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));
        when(currentUserPort.getCurrentUserId()).thenReturn(42L);
        when(userSavedPlaceRepository.findSavedPlaceIdsByUser(42L))
                .thenReturn(Set.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null);

        assertNotNull(response.getPlaces());
        assertFalse(response.getPlaces().isEmpty());
        response.getPlaces()
                .forEach(
                        place ->
                                assertTrue(
                                        place.getIsSaved(), "esperado que o lugar esteja salvo"));
        verify(userSavedPlaceRepository, times(1)).findSavedPlaceIdsByUser(42L);
    }

    @Test
    @DisplayName("Should mark place as not saved when user has not saved it")
    void shouldMarkPlaceAsNotSavedWhenUserHasNotSavedIt() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));
        when(currentUserPort.getCurrentUserId()).thenReturn(42L);
        when(userSavedPlaceRepository.findSavedPlaceIdsByUser(42L)).thenReturn(Set.of());

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null);

        assertNotNull(response.getPlaces());
        assertFalse(response.getPlaces().isEmpty());
        response.getPlaces()
                .forEach(
                        place ->
                                assertFalse(
                                        place.getIsSaved(),
                                        "esperado que o lugar não esteja salvo"));
    }

    @Test
    @DisplayName("Should skip saved check when no authenticated user")
    void shouldSkipSavedCheckWhenNoAuthenticatedUser() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(generatePlaceList()));
        when(currentUserPort.getCurrentUserId()).thenReturn(null);

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null);

        assertNotNull(response.getPlaces());
        assertFalse(response.getPlaces().isEmpty());
        response.getPlaces().forEach(place -> assertFalse(Boolean.TRUE.equals(place.getIsSaved())));
        verify(userSavedPlaceRepository, never()).findSavedPlaceIdsByUser(anyLong());
    }

    @Test
    @DisplayName("Should keep an expired V21 default recommendation inside the seed window")
    void shouldKeepExpiredDefaultRecommendationInsideSeedWindow() {
        LocalDate seedEnd = LocalDate.now().minusDays(1);
        Place expiredDefault =
                recommendation(
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                        "Fonte do Amor Eterno",
                        true,
                        seedEnd.minusYears(1),
                        seedEnd);
        Place expiredSponsor =
                recommendation(
                        "ChIJ-not-a-default",
                        "Expired Sponsor",
                        true,
                        seedEnd.minusYears(1),
                        seedEnd);

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(expiredDefault, expiredSponsor)));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null);

        assertEquals(1, response.getPlaces().size());
        assertEquals("Fonte do Amor Eterno", response.getPlaces().get(0).getName());
    }

    @Test
    @DisplayName("Should hide an expired place that is not a default recommendation")
    void shouldHideExpiredNonDefaultRecommendation() {
        Place expiredSponsor =
                recommendation(
                        "ChIJ-not-a-default",
                        "Expired Sponsor",
                        true,
                        LocalDate.now().minusYears(2),
                        LocalDate.now().minusDays(1));

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(expiredSponsor)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null));
    }

    @Test
    @DisplayName("Should hide an expired default whose custom window was longer than the seed")
    void shouldHideExpiredDefaultWithLongerCustomWindow() {
        Place customCampaign =
                recommendation(
                        "ChIJSpaceAdvCanelaTest01",
                        "Space Adventure Canela",
                        true,
                        LocalDate.now().minusYears(3),
                        LocalDate.now().minusYears(1));

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(customCampaign)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null));
    }

    @Test
    @DisplayName("Should hide a default recommendation that has no end date")
    void shouldHideDefaultRecommendationWithoutEndDate() {
        Place openEnded =
                recommendation(
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                        "Fonte do Amor Eterno",
                        true,
                        LocalDate.now().minusMonths(1),
                        null);

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(openEnded)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null));
    }

    @Test
    @DisplayName("Should hide a disabled or not-yet-started default recommendation")
    void shouldHideDisabledOrFutureDefaultRecommendation() {
        Place disabled =
                recommendation(
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                        "Fonte do Amor Eterno",
                        false,
                        LocalDate.now().minusYears(2),
                        LocalDate.now().minusDays(1));
        Place notStarted =
                recommendation(
                        "ChIJkT12uPczGZURcExGzF48AoI",
                        "Portico Gramado Estilo Bavaro",
                        true,
                        LocalDate.now().plusDays(10),
                        LocalDate.now().plusMonths(1));

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(disabled, notStarted)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null));
    }

    @Test
    @DisplayName("Should expand bounding box when initial radius has insufficient places")
    void shouldExpandBoundingBoxWhenInitialRadiusHasInsufficientPlaces() {
        List<Place> singlePlace = generatePlaceList().subList(0, 1);
        List<Place> fullList = generatePlaceList();

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(singlePlace))
                .thenReturn(Optional.of(fullList));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 5, null);

        assertNotNull(response.getPlaces());
        verify(placeRepository, atLeast(2)).findPlacesWithinBoundingBox(any(BoundingBox.class));
    }

    @Test
    @DisplayName("Should expand radius when the first bounding box is empty")
    void shouldExpandRadiusWhenFirstBoundingBoxIsEmpty() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of()))
                .thenReturn(Optional.of(generatePlaceList()));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null);

        assertFalse(response.isEmpty());
        verify(placeRepository, atLeast(2)).findPlacesWithinBoundingBox(any(BoundingBox.class));
    }

    @Test
    @DisplayName("Should exclude recommendations that are disabled or not started yet")
    void shouldExcludeDisabledAndFutureRecommendations() {
        Place disabled = generatePlaceList().get(0);
        disabled.setStatus(false);

        Place future =
                createPlace(
                        99L,
                        "future-google-id",
                        "Future Place",
                        "about",
                        "(54) 0000-0000",
                        null,
                        4.5f,
                        10,
                        "photoString",
                        new ArrayList<>(),
                        "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        1,
                        LocalDate.now().plusDays(10),
                        LocalDate.now().plusMonths(1),
                        LocalDate.now(),
                        null,
                        null,
                        -29.37855,
                        -50.8744,
                        null);

        List<Place> mixed = new ArrayList<>();
        mixed.add(disabled);
        mixed.add(future);
        mixed.addAll(generatePlaceList());

        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(mixed));

        var response = placeService.getRecommendedPlaces(-29.35995, -50.84805, null);

        assertTrue(response.stream().noneMatch(place -> "Future Place".equals(place.getName())));
        assertTrue(response.stream().allMatch(Place::isStatus));
    }

    private Place generateFarPlace() {
        return Place.builder()
                .id(123L)
                .googlePlaceId("123")
                .name("Far Place")
                .about("cafeteria do Hard Rock café")
                .contact("(54) 3286-4040")
                .businessHours(null)
                .rating(null)
                .userRatingsTotal(null)
                .principalPhoto("photoString")
                .photos(new ArrayList<>())
                .address("R. Wilma Dinnebier - Bairro Belverede, Gramado - RS, 95670-192, Brazil")
                .city("Gramado")
                .status(false)
                .ranking(2)
                .startRecommendation(LocalDate.of(2023, 11, 17))
                .endRecommendation(LocalDate.of(2023, 12, 17))
                .createdAt(LocalDate.of(2023, 11, 17))
                .lastCancel(null)
                .distanceOfLocal(null)
                .latitude(29.3810171)
                .longitude(-50.8711053)
                .distanceFromUserLocation(null)
                .build();
    }

    private Place generateNonEndRecommendationPlace() {
        return Place.builder()
                .id(123L)
                .googlePlaceId("123")
                .name("generateNonEndRecommendationPlace")
                .about("cafeteria do Hard Rock café")
                .contact("(54) 3286-4040")
                .businessHours(null)
                .rating(null)
                .userRatingsTotal(null)
                .principalPhoto("photoString")
                .photos(new ArrayList<>())
                .address("R. Wilma Dinnebier - Bairro Belverede, Gramado - RS, 95670-192, Brazil")
                .city("Gramado")
                .status(false)
                .ranking(2)
                .startRecommendation(LocalDate.of(2023, 11, 17))
                .endRecommendation(null)
                .createdAt(LocalDate.of(2023, 11, 17))
                .lastCancel(null)
                .distanceOfLocal(null)
                .latitude(29.3810171)
                .longitude(-50.8711053)
                .distanceFromUserLocation(null)
                .build();
    }

    private Place generateEndRecommendationBeforeTodayPlace() {
        return Place.builder()
                .id(123L)
                .googlePlaceId("123")
                .name("generateEndRecommendationBeforeTodayPlace")
                .about("cafeteria do Hard Rock café")
                .contact("(54) 3286-4040")
                .businessHours(null)
                .rating(null)
                .userRatingsTotal(null)
                .principalPhoto("photoString")
                .photos(new ArrayList<>())
                .address("R. Wilma Dinnebier - Bairro Belverede, Gramado - RS, 95670-192, Brazil")
                .city("Gramado")
                .status(false)
                .ranking(2)
                .startRecommendation(LocalDate.of(2023, 11, 17))
                .endRecommendation(LocalDate.now().minusDays(1))
                .createdAt(LocalDate.of(2023, 11, 17))
                .lastCancel(null)
                .distanceOfLocal(null)
                .latitude(29.3810171)
                .longitude(-50.8711053)
                .distanceFromUserLocation(null)
                .build();
    }

    private Place recommendation(
            String googlePlaceId,
            String name,
            boolean status,
            LocalDate startRecommendation,
            LocalDate endRecommendation) {
        return createPlace(
                700L,
                googlePlaceId,
                name,
                "about",
                "(54) 0000-0000",
                null,
                4.5f,
                10,
                "photoString",
                new ArrayList<>(),
                "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000",
                "Gramado",
                status,
                1,
                startRecommendation,
                endRecommendation,
                LocalDate.now().minusYears(2),
                null,
                null,
                -29.37855,
                -50.8744,
                null);
    }

    private static Place createPlace(
            Long id,
            String googlePlaceId,
            String name,
            String about,
            String contact,
            BusinessHours businessHours,
            Float rating,
            Integer userRatingsTotal,
            String principalPhoto,
            List<String> images,
            String address,
            String city,
            Boolean status,
            Integer ranking,
            LocalDate startRecommendation,
            LocalDate endRecommendation,
            LocalDate createdAt,
            LocalDate lastCancel,
            Float distanceOfLocal,
            Double latitude,
            Double longitude,
            String distanceFromUserLocation) {
        return Place.builder()
                .id(id)
                .googlePlaceId(googlePlaceId)
                .name(name)
                .about(about)
                .contact(contact)
                .businessHours(businessHours)
                .rating(rating)
                .userRatingsTotal(userRatingsTotal)
                .principalPhoto(principalPhoto)
                .photos(List.of(new PlacePhoto(), new PlacePhoto()))
                .address(address)
                .city(city)
                .status(status)
                .ranking(ranking)
                .startRecommendation(startRecommendation)
                .endRecommendation(endRecommendation)
                .createdAt(createdAt)
                .lastCancel(lastCancel)
                .distanceOfLocal(distanceOfLocal)
                .latitude(latitude)
                .longitude(longitude)
                .distanceFromUserLocation(distanceFromUserLocation)
                .build();
    }

    public static List<Place> generatePlaceList() {
        List<Place> places = new ArrayList<>();
        LocalDate startDateRecommendation = LocalDate.now().minusMonths(1);
        LocalDate endDateRecommendation = LocalDate.now();
        LocalDate createdDate = startDateRecommendation.minusDays(1);

        places.add(
                createPlace(
                        1L,
                        "ChIJPQmNhEMyGZURxuHk44vIaIw",
                        "Hard Rock Cafe",
                        "cafeteria do Hard Rock café",
                        "(54) 3286-4040",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "R. Wilma Dinnebier - Bairro Belverede, Gramado - RS, 95670-192, Brazil",
                        "Gramado",
                        true,
                        2,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.3810171,
                        -50.8711053,
                        null));

        places.add(
                createPlace(
                        2L,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                        "Fonte do Amor Eterno",
                        null,
                        "(54) 3286-1055",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        1,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.37855,
                        -50.8744,
                        null));

        places.add(
                createPlace(
                        3L,
                        "ChIJkT12uPczGZURcExGzF48AoI",
                        "Pórtico Gramado Estilo Bávaro",
                        null,
                        "(54) 3036-4050",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias - Portico, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        2,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.38969,
                        -50.88495,
                        null));

        places.add(
                createPlace(
                        4L,
                        "ChIJoW5_xxs2GZURGyI9uVrtAeY",
                        "Mini Mundo",
                        null,
                        "(54) 3286-4055",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "R. Horácio Cardoso, 291 - Planalto, Gramado - RS, 95675-062",
                        "Gramado",
                        true,
                        3,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.38304,
                        -50.87568,
                        null));

        places.add(
                createPlace(
                        5L,
                        "ChIJWzOwRXM1GZURgCqEqfAbAiE",
                        "Garden Park Gramado",
                        null,
                        "(54) 3286-4051",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Estr. Profa. Elvira Apolo Benetti, 1699 - Jardim Bela Vista, Gramado - RS, 95679-899",
                        "Gramado",
                        true,
                        4,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.37264,
                        -50.85285,
                        null));

        places.add(
                createPlace(
                        6L,
                        "ChIJpQLdRlMzGZURHGysIJMbi3I",
                        "Lago Negro",
                        null,
                        "(54) 3286-4052",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "R. Vinte e Cinco de Julho, 439 - Casa Grande, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        5,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.39351,
                        -50.87833,
                        null));

        places.add(
                createPlace(
                        7L,
                        "ChIJIYpuLR8xGZURIDT2A5S6Vog",
                        "Expogramado",
                        null,
                        "(54) 3286-4053",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. Borges de Medeiros, 4111 - Centro, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        1,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.36883,
                        -50.88178,
                        null));

        places.add(
                createPlace(
                        8L,
                        "ChIJ-ZdZYBc1GZURaaRRs7WmIAg",
                        "Belvedere Vale do Quilombo",
                        null,
                        "(54) 3286-4054",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias, 2536 - Vila Suica, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        2,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.37812,
                        -50.86689,
                        null));

        places.add(
                createPlace(
                        9L,
                        "ChIJc9xQaBk1GZURAzZGz7paAeQ",
                        "NBA Park Gramado | Parque Temático",
                        null,
                        "(54) 3286-4056",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias, 4795 - Carniel, Gramado - RS, 95670-880",
                        "Gramado",
                        true,
                        3,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.35966,
                        -50.85485,
                        null));

        places.add(
                createPlace(
                        10L,
                        "ChIJYZJhix41GZURPZQ1hcAfIIo",
                        "Jardim do Amor",
                        null,
                        "(54) 3286-4057",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias, 765 - Centro, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        4,
                        startDateRecommendation,
                        endDateRecommendation,
                        createdDate,
                        null,
                        null,
                        -29.38436,
                        -50.8815,
                        null));

        return places;
    }

    public static List<Place> generatePlaceListB() {
        List<Place> places = new ArrayList<>();

        places.add(
                createPlace(
                        1L,
                        "ChIJPQmNhEMyGZURxuHk44vIaIw",
                        "Hard Rock Cafe",
                        "cafeteria do Hard Rock café",
                        "(54) 3286-4040",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "R. Wilma Dinnebier - Bairro Belverede, Gramado - RS, 95670-192, Brazil",
                        "Gramado",
                        true,
                        2,
                        LocalDate.of(2023, 11, 17),
                        LocalDate.of(2023, 12, 17),
                        LocalDate.of(2023, 11, 17),
                        null,
                        null,
                        -29.3810171,
                        -50.8711053,
                        null));

        places.add(
                createPlace(
                        2L,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                        "Fonte do Amor Eterno",
                        null,
                        "(54) 3286-1055",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        1,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.37855,
                        -50.8744,
                        null));

        places.add(
                createPlace(
                        3L,
                        "ChIJkT12uPczGZURcExGzF48AoI",
                        "Pórtico Gramado Estilo Bávaro",
                        null,
                        "(54) 3036-4050",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias - Portico, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        2,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.38969,
                        -50.88495,
                        null));

        places.add(
                createPlace(
                        4L,
                        "ChIJoW5_xxs2GZURGyI9uVrtAeY",
                        "Mini Mundo",
                        null,
                        "(54) 3286-4055",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "R. Horácio Cardoso, 291 - Planalto, Gramado - RS, 95675-062",
                        "Gramado",
                        true,
                        3,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.38304,
                        -50.87568,
                        null));

        places.add(
                createPlace(
                        5L,
                        "ChIJWzOwRXM1GZURgCqEqfAbAiE",
                        "Garden Park Gramado",
                        null,
                        "(54) 3286-4051",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Estr. Profa. Elvira Apolo Benetti, 1699 - Jardim Bela Vista, Gramado - RS, 95679-899",
                        "Gramado",
                        true,
                        4,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.37264,
                        -50.85285,
                        null));

        places.add(
                createPlace(
                        6L,
                        "ChIJpQLdRlMzGZURHGysIJMbi3I",
                        "Lago Negro",
                        null,
                        "(54) 3286-4052",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "R. Vinte e Cinco de Julho, 439 - Casa Grande, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        5,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.39351,
                        -50.87833,
                        null));

        places.add(
                createPlace(
                        7L,
                        "ChIJIYpuLR8xGZURIDT2A5S6Vog",
                        "Expogramado",
                        null,
                        "(54) 3286-4053",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. Borges de Medeiros, 4111 - Centro, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        1,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.36883,
                        -50.88178,
                        null));

        places.add(
                createPlace(
                        8L,
                        "ChIJ-ZdZYBc1GZURaaRRs7WmIAg",
                        "Belvedere Vale do Quilombo",
                        null,
                        "(54) 3286-4054",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias, 2536 - Vila Suica, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        2,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.37812,
                        -50.86689,
                        null));

        places.add(
                createPlace(
                        9L,
                        "ChIJc9xQaBk1GZURAzZGz7paAeQ",
                        "NBA Park Gramado | Parque Temático",
                        null,
                        "(54) 3286-4056",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias, 4795 - Carniel, Gramado - RS, 95670-880",
                        "Gramado",
                        true,
                        3,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.35966,
                        -50.85485,
                        null));

        places.add(
                createPlace(
                        10L,
                        "ChIJYZJhix41GZURPZQ1hcAfIIo",
                        "Jardim do Amor",
                        null,
                        "(54) 3286-4057",
                        null,
                        null,
                        null,
                        "photoString",
                        new ArrayList<>(),
                        "Av. das Hortênsias, 765 - Centro, Gramado - RS, 95670-000",
                        "Gramado",
                        true,
                        4,
                        LocalDate.of(2025, 2, 18),
                        LocalDate.of(2025, 3, 18),
                        LocalDate.of(2025, 2, 18),
                        null,
                        null,
                        -29.38436,
                        -50.8815,
                        null));

        return places;
    }
}
