package br.voy.domain.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.utils.NearbyPaginationToken.Cursor;
import br.voy.domain.utils.NearbyPaginationToken.QueryBinding;
import br.voy.domain.utils.NearbyPaginationToken.State;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NearbyPaginationTokenTest {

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

    @Test
    @DisplayName("Should round-trip a local-ranking cursor")
    void shouldRoundTripLocalRankingCursor() {
        State state =
                new State(
                        NearbyPaginationToken.bindingOf(-29.37894, -50.87661, 5000, ""),
                        40L,
                        new Cursor(0L, 11L, "local-11"),
                        List.of("pending-z"),
                        null,
                        true,
                        5_000L);

        State decoded =
                NearbyPaginationToken.decode(
                        NearbyPaginationToken.encode(state, true), 4_000L, true);

        assertEquals(state.cursor(), decoded.cursor());
        assertEquals(List.of("pending-z"), decoded.pendingGooglePlaceIds());
    }

    @Test
    @DisplayName("Should reject a VERSION 2 token when local ranking is on")
    void shouldRejectDistanceTokenWhenLocalRankingIsOn() {
        State state =
                new State(
                        NearbyPaginationToken.bindingOf(-29.37894, -50.87661, 5000, ""),
                        40L,
                        new Cursor(12345L, 7L, "place-7"),
                        List.of(),
                        null,
                        true,
                        5_000L);

        InvalidPaginationTokenException ex =
                assertThrows(
                        InvalidPaginationTokenException.class,
                        () ->
                                NearbyPaginationToken.decode(
                                        NearbyPaginationToken.encode(state, false), 4_000L, true));
        assertEquals("unsupported version", ex.getReason());
    }

    @Test
    @DisplayName("Should accept a VERSION 2 token when local ranking is off")
    void shouldAcceptDistanceTokenWhenLocalRankingIsOff() {
        State state =
                new State(
                        NearbyPaginationToken.bindingOf(-29.37894, -50.87661, 5000, ""),
                        40L,
                        new Cursor(12345L, 7L, "place-7"),
                        List.of(),
                        null,
                        true,
                        5_000L);

        State decoded =
                NearbyPaginationToken.decode(
                        NearbyPaginationToken.encode(state, false), 4_000L, false);

        assertEquals(state.cursor(), decoded.cursor());
    }
}
