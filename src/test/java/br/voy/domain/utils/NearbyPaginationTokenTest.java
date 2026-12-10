package br.voy.domain.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.utils.NearbyPaginationToken.Cursor;
import br.voy.domain.utils.NearbyPaginationToken.QueryBinding;
import br.voy.domain.utils.NearbyPaginationToken.State;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NearbyPaginationTokenTest {

    @BeforeAll
    static void configurePaginationSecret() {
        new PaginationTokenEncoder().setSecretKey("voy-pagination-secret-test-2024");
    }

    @Test
    @DisplayName("Should round-trip a cursor that includes a Google token containing colons")
    void shouldRoundTripCursorWithColonInGoogleToken() {
        State state =
                new State(
                        NearbyPaginationToken.bindingOf(-29.37894, -50.87661, 5000, "CAFE"),
                        40L,
                        new Cursor(12345L, 7L, "place-7"),
                        List.of("pending-a", "pending-b"),
                        "google:token:with:colons",
                        false,
                        5_000L);

        State decoded = NearbyPaginationToken.decode(NearbyPaginationToken.encode(state), 4_000L);

        assertEquals(state.binding(), decoded.binding());
        assertEquals(state.snapshotMaxId(), decoded.snapshotMaxId());
        assertEquals(state.cursor(), decoded.cursor());
        assertEquals(List.of("pending-a", "pending-b"), decoded.pendingGooglePlaceIds());
        assertEquals("google:token:with:colons", decoded.googleNextPageToken());
        assertEquals("cafe", decoded.binding().placeType());
    }

    @Test
    @DisplayName("Should treat cafe and CAFE as the same search binding")
    void shouldNormalizePlaceTypeInTheBinding() {
        QueryBinding lower = NearbyPaginationToken.bindingOf(1, 2, 1000, "cafe");
        QueryBinding upper = NearbyPaginationToken.bindingOf(1, 2, 1000, " CAFE ");
        assertEquals(lower, upper);
    }

    @Test
    @DisplayName("Should reject an expired nearby token")
    void shouldRejectExpiredToken() {
        State state =
                new State(
                        NearbyPaginationToken.bindingOf(0, 0, 1000, ""),
                        0L,
                        null,
                        List.of(),
                        null,
                        false,
                        100L);

        InvalidPaginationTokenException ex =
                assertThrows(
                        InvalidPaginationTokenException.class,
                        () ->
                                NearbyPaginationToken.decode(
                                        NearbyPaginationToken.encode(state), 100L));
        assertEquals("expired", ex.getReason());
        assertNull(state.cursor());
    }
}
