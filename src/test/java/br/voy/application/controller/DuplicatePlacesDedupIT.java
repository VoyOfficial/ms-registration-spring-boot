package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.service.CurationService;
import br.voy.domain.service.EntityResolutionService;
import br.voy.domain.service.PlacePersistService;
import br.voy.domain.utils.GeoCalculator;
import br.voy.infrastructure.config.DedupHealOnStartup;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {"voy.jobs.enabled=false", "voy.places.dedup.heal-on-startup=false"})
@AutoConfigureMockMvc
class DuplicatePlacesDedupIT extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private EntityResolutionService entityResolutionService;
    @Autowired private PlacePersistService placePersistService;
    @Autowired private CurationService curationService;
    @Autowired private DedupHealOnStartup dedupHealOnStartup;

    @MockBean private CurrentUserPort currentUserPort;

    @Test
    @DisplayName("Job merges a cross-language pair on the migrated schema")
    void jobMergesCrossLanguagePairOnMigratedSchema() {
        long older =
                insertAddressed(
                        "fonte job local",
                        "Rua Job Merge, 100",
                        -29.501,
                        -51.001,
                        "tourist_attraction",
                        null);
        long newer =
                insertAddressed(
                        "job love spring",
                        "Rua Job Merge, 100",
                        -29.501,
                        -51.001,
                        "tourist_attraction",
                        null);

        entityResolutionService.resolveOutstanding();

        assertEquals(
                older,
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        newer));
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        older));
    }

    @Test
    @DisplayName("Discover lists the survivor once")
    void discoverListsSurvivorOnce() throws Exception {
        insertAddressed(
                "fonte discover local",
                "Rua Discover Merge, 110",
                -29.521,
                -51.021,
                "tourist_attraction",
                null);
        insertAddressed(
                "discover love spring",
                "Rua Discover Merge, 110",
                -29.521,
                -51.021,
                "tourist_attraction",
                null);
        entityResolutionService.resolveOutstanding();

        MvcResult page =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.521")
                                        .param("longitude", "-51.021")
                                        .param("radius", "400"))
                        .andExpect(status().isOk())
                        .andReturn();
        String body = page.getResponse().getContentAsString();
        assertTrue(body.contains("fonte discover local"));
        assertFalse(body.contains("discover love spring"));
    }

    @Test
    @DisplayName("Search omits the absorbed name")
    void searchOmitsAbsorbedName() throws Exception {
        when(googlePlacesPort.textSearch(anyString(), any(), any(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        insertAddressed(
                "fonte search local",
                "Rua Search Merge, 120",
                -29.541,
                -51.041,
                "tourist_attraction",
                null);
        insertAddressed(
                "search love spring",
                "Rua Search Merge, 120",
                -29.541,
                -51.041,
                "tourist_attraction",
                null);
        entityResolutionService.resolveOutstanding();

        MvcResult page =
                mockMvc.perform(
                                post("/v1/places/search")
                                        .param("place", "search")
                                        .param("latitude", "-29.541")
                                        .param("longitude", "-51.041")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String body = page.getResponse().getContentAsString();
        assertTrue(body.contains("fonte search local"));
        assertFalse(body.contains("search love spring"));
    }

    @Test
    @DisplayName("V21 seed shape stays separate from a Google twin that only has generic types")
    void v21SeedDoesNotMergeWithGenericGoogleTwin() {
        // cenary
        long seedId =
                insertAddressed(
                        "v21 blank seed",
                        "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000",
                        -29.37855,
                        -50.8744,
                        null,
                        null);
        long twin =
                insertAddressed(
                        "v21 google twin",
                        "Avenida Borges de Medeiros, 2659",
                        -29.37855,
                        -50.8744,
                        null,
                        "establishment,point_of_interest");

        // action
        entityResolutionService.resolveOutstanding();

        // validation
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        twin));
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        seedId));
    }

    @Test
    @DisplayName("Heal merges a blank V21 seed with a Google twin that has a specific type")
    void healMergesBlankSeedWithSpecificGoogleTwin() throws Exception {
        // cenary
        Long seedId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJsdUuyRc1GZURg7Hy1kfaAeU'",
                        Long.class);
        String address =
                jdbcTemplate.queryForObject(
                        "SELECT address FROM registration.place WHERE id = ?",
                        String.class,
                        seedId);
        Double lat =
                jdbcTemplate.queryForObject(
                        "SELECT latitude FROM registration.place WHERE id = ?",
                        Double.class,
                        seedId);
        Double lon =
                jdbcTemplate.queryForObject(
                        "SELECT longitude FROM registration.place WHERE id = ?",
                        Double.class,
                        seedId);
        String category =
                jdbcTemplate.queryForObject(
                        "SELECT category FROM registration.place WHERE id = ?",
                        String.class,
                        seedId);
        String googleTypes =
                jdbcTemplate.queryForObject(
                        "SELECT google_types FROM registration.place WHERE id = ?",
                        String.class,
                        seedId);
        assertTrue(category == null || category.isBlank());
        assertTrue(googleTypes == null || googleTypes.isBlank());
        long twin =
                insertAddressed(
                        "v21 specific google twin",
                        address,
                        -29.3794017,
                        -50.8742479,
                        null,
                        "establishment,point_of_interest,tourist_attraction");

        // action
        ReflectionTestUtils.setField(dedupHealOnStartup, "healOnStartup", true);
        dedupHealOnStartup.onReady();

        // validation
        Long merged = null;
        for (int attempt = 0; attempt < 50 && merged == null; attempt++) {
            merged =
                    jdbcTemplate.queryForObject(
                            "SELECT merged_into_id FROM registration.place WHERE id = ?",
                            Long.class,
                            twin);
            if (merged == null) {
                Thread.sleep(100);
            }
        }
        assertEquals(-29.37855d, lat);
        assertEquals(-50.8744d, lon);
        double meters =
                GeoCalculator.haversineKm(lat, lon, -29.3794017d, -50.8742479d, 6371d) * 1000d;
        assertTrue(meters > 50d && meters <= 150d);
        assertEquals(seedId, merged);
    }

    @Test
    @DisplayName("Different streets at 96 m stay separate")
    void differentStreetsAtNinetySixMetersStaySeparate() {
        // cenary
        long left =
                insertAddressed(
                        "street left",
                        "Rua Distancia Alfa, 190",
                        -29.37855,
                        -50.8744,
                        null,
                        "tourist_attraction");
        long right =
                insertAddressed(
                        "street right",
                        "Rua Distancia Beta, 190",
                        -29.3794017,
                        -50.8742479,
                        null,
                        "tourist_attraction");

        // action
        entityResolutionService.resolveOutstanding();

        // validation
        assertNull(mergedInto(left));
        assertNull(mergedInto(right));
    }

    @Test
    @DisplayName("Incompatible specific types at 96 m stay separate")
    void incompatibleTypesAtNinetySixMetersStaySeparate() {
        // cenary
        long left =
                insertAddressed(
                        "shop gamma",
                        "Rua Distancia Tipo, 191",
                        -29.37855,
                        -50.8744,
                        null,
                        "clothing_store");
        long right =
                insertAddressed(
                        "kitchen delta",
                        "Rua Distancia Tipo, 191",
                        -29.3794017,
                        -50.8742479,
                        null,
                        "restaurant");

        // action
        entityResolutionService.resolveOutstanding();

        // validation
        assertNull(mergedInto(left));
        assertNull(mergedInto(right));
    }

    @Test
    @DisplayName("Same street and door at 96 m stay separate without a specific type")
    void sameStreetDoorGenericTypesAtNinetySixMetersStaySeparate() {
        // cenary
        long left =
                insertAddressed(
                        "generic left",
                        "Rua Distancia Generica, 180",
                        -29.37855,
                        -50.8744,
                        null,
                        "establishment,point_of_interest");
        long right =
                insertAddressed(
                        "generic right",
                        "Rua Distancia Generica, 180",
                        -29.3794017,
                        -50.8742479,
                        null,
                        "establishment,point_of_interest");

        // action
        entityResolutionService.resolveOutstanding();

        // validation
        assertNull(mergedInto(left));
        assertNull(mergedInto(right));
    }

    @Test
    @DisplayName("Same street and door beyond the exact limit stay separate")
    void sameStreetDoorBeyondExactLimitStaySeparate() {
        // cenary
        long left =
                insertAddressed(
                        "exact far left",
                        "Rua Distancia Longe, 181",
                        -29.37855,
                        -50.8744,
                        null,
                        "tourist_attraction");
        long right =
                insertAddressed(
                        "exact far right",
                        "Rua Distancia Longe, 181",
                        -29.38005,
                        -50.8744,
                        null,
                        "tourist_attraction");

        // action
        entityResolutionService.resolveOutstanding();

        // validation
        assertNull(mergedInto(left));
        assertNull(mergedInto(right));
    }

    @Test
    @DisplayName("Different doors at 30 m stay separate")
    void differentDoorsAtThirtyMetersStaySeparate() {
        // cenary
        long left =
                insertAddressed(
                        "door left",
                        "Rua Distancia Porta, 10",
                        -29.37855,
                        -50.8744,
                        null,
                        "tourist_attraction");
        long right =
                insertAddressed(
                        "door right",
                        "Rua Distancia Porta, 20",
                        -29.37882,
                        -50.8744,
                        null,
                        "tourist_attraction");

        // action
        entityResolutionService.resolveOutstanding();

        // validation
        assertNull(mergedInto(left));
        assertNull(mergedInto(right));
    }

    @Test
    @DisplayName("Same number with disjoint specific types stays separate")
    void sameNumberDisjointSpecificTypesStaySeparate() {
        long left =
                insertAddressed(
                        "shop alpha",
                        "Rua Type Split, 130",
                        -29.561,
                        -51.061,
                        null,
                        "clothing_store");
        long right =
                insertAddressed(
                        "kitchen beta",
                        "Rua Type Split, 130",
                        -29.561,
                        -51.061,
                        null,
                        "restaurant");

        entityResolutionService.resolveOutstanding();

        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        left));
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        right));
    }

    @Test
    @DisplayName("Upsert does not insert a second row for a translated name")
    void upsertDoesNotInsertSecondRow() {
        long stored =
                insertAddressed(
                        "fonte upsert local",
                        "Rua Upsert Merge, 140",
                        -29.581,
                        -51.081,
                        "tourist_attraction",
                        null);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        Place saved =
                placePersistService.upsertPreservingOrigin(
                        Place.builder()
                                .name("upsert love spring")
                                .address("Rua Upsert Merge, 140")
                                .category("tourist_attraction")
                                .googlePlaceId("ChIJ-dup-upsert-95")
                                .latitude(-29.581)
                                .longitude(-51.081)
                                .origin(PlaceOrigin.GOOGLE)
                                .build());

        assertEquals(stored, saved.getId());
        assertEquals("fonte upsert local", saved.getName());
        assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
    }

    @Test
    @DisplayName("Upsert does not insert a specific-type twin 96 m from a blank seed")
    void upsertDoesNotInsertSecondRowAtExactDistance() {
        // cenary
        long stored =
                insertAddressed(
                        "fonte upsert exact",
                        "Rua Upsert Exact, 141",
                        -29.37855,
                        -50.8744,
                        null,
                        null);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        // action
        Place saved =
                placePersistService.upsertPreservingOrigin(
                        Place.builder()
                                .name("upsert exact spring")
                                .address("Rua Upsert Exact, 141")
                                .googleTypes("establishment,point_of_interest,tourist_attraction")
                                .googlePlaceId("ChIJ-dup-upsert-95-exact")
                                .latitude(-29.3794017)
                                .longitude(-50.8742479)
                                .origin(PlaceOrigin.GOOGLE)
                                .build());

        // validation
        assertEquals(stored, saved.getId());
        assertEquals("fonte upsert exact", saved.getName());
        assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
    }

    @Test
    @DisplayName("Upsert inserts when only category matches at 96 m")
    void upsertInsertsWhenOnlyCategoryMatchesAtNinetySixMeters() {
        // cenary
        insertAddressed(
                "cafe upsert weak", "Rua Upsert Weak, 142", -29.37855, -50.8744, "cafe", null);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        // action
        Place saved =
                placePersistService.upsertPreservingOrigin(
                        Place.builder()
                                .name("upsert weak cafe")
                                .address("Rua Upsert Weak, 142")
                                .category("cafe")
                                .googlePlaceId("ChIJ-dup-upsert-95-weak")
                                .latitude(-29.3794017)
                                .longitude(-50.8742479)
                                .origin(PlaceOrigin.GOOGLE)
                                .build());

        // validation
        assertEquals("upsert weak cafe", saved.getName());
        assertEquals(
                before + 1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
    }

    @Test
    @DisplayName("Curation links a cross-language name at the same address")
    void curationLinksCrossLanguageSameAddress() {
        long stored =
                insertAddressed(
                        "fonte curation local",
                        "Rua Curation Merge, 150",
                        -29.601,
                        -51.101,
                        "tourist_attraction",
                        null);
        Long userId = insertUser("Dedup Curator", "54000000000995", "10987654325");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        Place saved =
                curationService.curate(
                        Place.builder()
                                .name("curation love spring")
                                .address("Rua Curation Merge, 150")
                                .category("tourist_attraction")
                                .latitude(-29.601)
                                .longitude(-51.101)
                                .build(),
                        "LOCAL",
                        "note",
                        null);

        assertEquals(stored, saved.getId());
        assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'CURATOR' AND name = 'curation love spring'",
                        Integer.class));
    }

    @Test
    @DisplayName("Curation links a specific-type twin 96 m from a blank seed")
    void curationLinksSpecificTypeTwinAtExactDistance() {
        // cenary
        long stored =
                insertAddressed(
                        "fonte curation exact",
                        "Rua Curation Exact, 151",
                        -29.37855,
                        -50.8744,
                        null,
                        null);
        Long userId = insertUser("Dedup Curator Exact", "54000000000996", "10987654326");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        // action
        Place saved =
                curationService.curate(
                        Place.builder()
                                .name("curation exact spring")
                                .address("Rua Curation Exact, 151")
                                .googleTypes("establishment,point_of_interest,tourist_attraction")
                                .latitude(-29.3794017)
                                .longitude(-50.8742479)
                                .build(),
                        "LOCAL",
                        "note",
                        null);

        // validation
        assertEquals(stored, saved.getId());
        assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'CURATOR' AND name = 'curation exact spring'",
                        Integer.class));
    }

    @Test
    @DisplayName("Automatic KEPT_SEPARATE is re-evaluated on the migrated schema")
    void reevaluatesAutomaticKeptSeparate() {
        long older =
                insertAddressed(
                        "fonte kept local",
                        "Rua Kept Merge, 160",
                        -29.621,
                        -51.121,
                        "tourist_attraction",
                        null);
        long newer =
                insertAddressed(
                        "kept love spring",
                        "Rua Kept Merge, 160",
                        -29.621,
                        -51.121,
                        "tourist_attraction",
                        null);
        long low = Math.min(older, newer);
        long high = Math.max(older, newer);
        Long candidateId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place_dedup_candidate "
                                + "(place_a_id, place_b_id, place_low_id, place_high_id, score, state) "
                                + "VALUES (?, ?, ?, ?, 0.40, 'KEPT_SEPARATE') RETURNING id",
                        Long.class,
                        older,
                        newer,
                        low,
                        high);

        entityResolutionService.resolveOutstanding();

        assertEquals(
                older,
                jdbcTemplate.queryForObject(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?",
                        Long.class,
                        newer));
        assertEquals(
                candidateId,
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place_dedup_candidate WHERE place_low_id = ? AND place_high_id = ?",
                        Long.class,
                        low,
                        high));
        assertEquals(
                "MERGED",
                jdbcTemplate.queryForObject(
                        "SELECT state FROM registration.place_dedup_candidate WHERE id = ?",
                        String.class,
                        candidateId));
    }

    @Test
    @DisplayName("Heal after ready merges address duplicates without blocking health")
    void healOnStartupMergesExistingPairWithoutBlockingReady() throws Exception {
        long older =
                insertAddressed(
                        "fonte heal local",
                        "Rua Heal Merge, 170",
                        -29.641,
                        -51.141,
                        "tourist_attraction",
                        null);
        long newer =
                insertAddressed(
                        "heal love spring",
                        "Rua Heal Merge, 170",
                        -29.641,
                        -51.141,
                        "tourist_attraction",
                        null);

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.641")
                                .param("longitude", "-51.141")
                                .param("radius", "400"))
                .andExpect(status().isOk());
        assertFalse(ApplicationRunner.class.isAssignableFrom(DedupHealOnStartup.class));
        ReflectionTestUtils.setField(dedupHealOnStartup, "healOnStartup", true);
        long started = System.nanoTime();
        dedupHealOnStartup.onReady();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.641")
                                .param("longitude", "-51.141")
                                .param("radius", "400"))
                .andExpect(status().isOk());
        assertTrue(System.nanoTime() - started < 5_000_000_000L);

        Long merged = null;
        for (int attempt = 0; attempt < 50 && merged == null; attempt++) {
            merged =
                    jdbcTemplate.queryForObject(
                            "SELECT merged_into_id FROM registration.place WHERE id = ?",
                            Long.class,
                            newer);
            if (merged == null) {
                Thread.sleep(100);
            }
        }
        assertEquals(older, merged);
    }

    private Long mergedInto(long id) {
        return jdbcTemplate.queryForObject(
                "SELECT merged_into_id FROM registration.place WHERE id = ?", Long.class, id);
    }

    private long insertAddressed(
            String name,
            String address,
            double lat,
            double lon,
            String category,
            String googleTypes) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, visibility, category, google_types, destination_id) "
                        + "VALUES (?, ?, ?, ?, 'GOOGLE', 'PUBLISHED', ?, ?, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                Long.class,
                name,
                address,
                lat,
                lon,
                category,
                googleTypes);
    }
}
