package br.voy.domain.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DefaultRecommendedPlaceCatalogTest {

    private static final Pattern GOOGLE_PLACE_ID = Pattern.compile("'(ChIJ[A-Za-z0-9_-]+)'");

    @Test
    @DisplayName("Should treat a one-year seed window as the V21 default")
    void shouldTreatOneYearSeedWindowAsDefault() {
        LocalDate start = LocalDate.of(2025, 11, 15);
        LocalDate seedEnd = start.plusYears(1);

        assertTrue(DefaultRecommendedPlaceCatalog.isWithinSeedWindow(start, seedEnd));
        assertTrue(
                DefaultRecommendedPlaceCatalog.isWithinSeedWindow(
                        start, start.plusDays(DefaultRecommendedPlaceCatalog.SEED_WINDOW_DAYS)));
        assertFalse(
                DefaultRecommendedPlaceCatalog.isWithinSeedWindow(
                        start,
                        start.plusDays(DefaultRecommendedPlaceCatalog.SEED_WINDOW_DAYS + 1)));
        assertFalse(DefaultRecommendedPlaceCatalog.isWithinSeedWindow(start, null));
        assertTrue(DefaultRecommendedPlaceCatalog.isWithinSeedWindow(null, seedEnd));
    }

    @Test
    @DisplayName("Should match the V21 seed ids and the V22 refresh")
    void shouldMatchSeedAndRefreshMigrations() throws Exception {
        String v21 = readMigration("V21__seed_default_recommended_places.sql");
        String v22 = readMigration("V22__refresh_default_recommended_places.sql");

        assertEquals(DefaultRecommendedPlaceCatalog.googlePlaceIds(), googlePlaceIds(v21));
        assertEquals(DefaultRecommendedPlaceCatalog.googlePlaceIds(), googlePlaceIds(v22));
        assertTrue(v22.contains("UPDATE registration.place"));
        assertTrue(v22.contains("INTERVAL '10 years'"));
        assertTrue(v22.contains("INTERVAL '366 days'"));
        assertFalse(v22.toLowerCase().contains("set status"));
        assertEquals(11, DefaultRecommendedPlaceCatalog.googlePlaceIds().size());
    }

    private static String readMigration(String name) throws IOException {
        String path = "/db/migration/" + name;
        try (InputStream in = DefaultRecommendedPlaceCatalogTest.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing migration " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Set<String> googlePlaceIds(String sql) {
        Matcher matcher = GOOGLE_PLACE_ID.matcher(sql);
        Set<String> ids = new HashSet<>();
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }
}
