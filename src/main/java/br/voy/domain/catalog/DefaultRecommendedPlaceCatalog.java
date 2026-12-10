package br.voy.domain.catalog;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;

/**
 * Bootstrap recommendations inserted by Flyway V21 (Gramado/Canela).
 *
 * <p>V21 set {@code end_recommendation} to the migration date plus one year. Those rows then drop
 * out of {@code GET /v1/places/recommendations} with no further change. This catalog is the runtime
 * guard: a still-active seed row whose window is missing or no longer than {@link
 * #SEED_WINDOW_DAYS} stays listed after that date. A longer custom window that has already ended
 * stays hidden. Turn a default place off with {@code status = false}.
 */
public final class DefaultRecommendedPlaceCatalog {

    /**
     * V21 used {@code CURRENT_DATE + INTERVAL '1 year'}. 366 days covers that calendar year,
     * including a leap day, without treating a multi-year campaign as a seed window.
     */
    public static final int SEED_WINDOW_DAYS = 366;

    private static final Set<String> GOOGLE_PLACE_IDS =
            Set.of(
                    "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                    "ChIJkT12uPczGZURcExGzF48AoI",
                    "ChIJoW5_xxs2GZURGyI9uVrtAeY",
                    "ChIJWzOwRXM1GZURgCqEqfAbAiE",
                    "ChIJpQLdRlMzGZURHGysIJMbi3I",
                    "ChIJIYpuLR8xGZURIDT2A5S6Vog",
                    "ChIJ-ZdZYBc1GZURaaRRs7WmIAg",
                    "ChIJc9xQaBk1GZURAzZGz7paAeQ",
                    "ChIJYZJhix41GZURPZQ1hcAfIIo",
                    "ChIJCXYmbCY1GZURMMaJctqNAgQ",
                    "ChIJSpaceAdvCanelaTest01");

    private DefaultRecommendedPlaceCatalog() {}

    public static boolean contains(String googlePlaceId) {
        return googlePlaceId != null && GOOGLE_PLACE_IDS.contains(googlePlaceId);
    }

    public static Set<String> googlePlaceIds() {
        return Collections.unmodifiableSet(GOOGLE_PLACE_IDS);
    }

    /**
     * @return true when {@code end} is on or before {@code start + SEED_WINDOW_DAYS}. A null start
     *     cannot prove a longer custom campaign, so a non-null end is treated as the seed window.
     */
    public static boolean isWithinSeedWindow(LocalDate start, LocalDate end) {
        if (end == null) {
            return false;
        }
        if (start == null) {
            return true;
        }
        return !end.isAfter(start.plusDays(SEED_WINDOW_DAYS));
    }
}
