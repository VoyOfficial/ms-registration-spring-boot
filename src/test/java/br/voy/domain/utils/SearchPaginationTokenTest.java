package br.voy.domain.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.utils.SearchPaginationToken.QueryBinding;
import br.voy.domain.utils.SearchPaginationToken.State;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SearchPaginationTokenTest {

    @Test
    @DisplayName("Should round-trip a search snapshot token")
    void shouldRoundTripSearchSnapshotToken() {
        // cenary
        State state =
                new State(
                        SearchPaginationToken.bindingOf(
                                " restaurante ",
                                -29.366054,
                                -50.877113,
                                List.of("Restaurantes"),
                                "Mais próximo"),
                        2,
                        "snap-1",
                        5_000L);

        // action
        State decoded = SearchPaginationToken.decode(SearchPaginationToken.encode(state), 4_000L);

        // validation
        assertEquals(state.binding(), decoded.binding());
        assertEquals(2, decoded.offset());
        assertEquals("snap-1", decoded.snapshotKey());
        assertEquals("restaurante", decoded.binding().place());
        assertEquals("restaurantes", decoded.binding().types());
    }

    @Test
    @DisplayName("Should treat type labels as the same binding regardless of order")
    void shouldNormalizeTypesInTheBinding() {
        // cenary
        QueryBinding left =
                SearchPaginationToken.bindingOf(
                        "cafe", 1, 2, List.of("Cafeteiras", "Restaurantes"), "Mais próximo");
        QueryBinding right =
                SearchPaginationToken.bindingOf(
                        "cafe", 1, 2, List.of("Restaurantes", "Cafeteiras"), "Mais próximo");

        // validation
        assertEquals(left, right);
    }

    @Test
    @DisplayName("Should reject an expired search token")
    void shouldRejectExpiredToken() {
        // cenary
        State state =
                new State(
                        SearchPaginationToken.bindingOf("pizza", 0, 0, List.of(), "Mais próximo"),
                        2,
                        "snap-1",
                        100L);

        // action
        InvalidPaginationTokenException ex =
                assertThrows(
                        InvalidPaginationTokenException.class,
                        () ->
                                SearchPaginationToken.decode(
                                        SearchPaginationToken.encode(state), 100L));

        // validation
        assertEquals("expired", ex.getReason());
    }

    @Test
    @DisplayName("Should reject a tampered search token")
    void shouldRejectTamperedToken() {
        // cenary
        State state =
                new State(
                        SearchPaginationToken.bindingOf("pizza", 0, 0, List.of(), "Mais próximo"),
                        2,
                        "snap-1",
                        5_000L);
        String token = SearchPaginationToken.encode(state);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        // action
        InvalidPaginationTokenException ex =
                assertThrows(
                        InvalidPaginationTokenException.class,
                        () -> SearchPaginationToken.decode(tampered, 4_000L));

        // validation
        assertEquals("checksum mismatch", ex.getReason());
    }

    @Test
    @DisplayName(
            "Should keep distinct bindings when place, coordinates, types or ordination change")
    void shouldBindPlaceCoordinatesTypesAndOrdination() {
        // cenary
        QueryBinding base =
                SearchPaginationToken.bindingOf(
                        "pizza", -29.366054, -50.877113, List.of("Restaurantes"), "Mais próximo");

        // validation
        assertNotEquals(
                base,
                SearchPaginationToken.bindingOf(
                        "cafe", -29.366054, -50.877113, List.of("Restaurantes"), "Mais próximo"));
        assertNotEquals(
                base,
                SearchPaginationToken.bindingOf(
                        "pizza", -29.367054, -50.877113, List.of("Restaurantes"), "Mais próximo"));
        assertNotEquals(
                base,
                SearchPaginationToken.bindingOf(
                        "pizza", -29.366054, -50.878113, List.of("Restaurantes"), "Mais próximo"));
        assertNotEquals(
                base,
                SearchPaginationToken.bindingOf(
                        "pizza", -29.366054, -50.877113, List.of("Cafeteiras"), "Mais próximo"));
        assertNotEquals(
                base,
                SearchPaginationToken.bindingOf(
                        "pizza",
                        -29.366054,
                        -50.877113,
                        List.of("Restaurantes"),
                        "Mais avaliados"));
    }
}
