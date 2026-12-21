package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecommendationSeedPolicyTest {

    @Mock private PlaceRepository placeRepository;
    @Mock private DestinationRepository destinationRepository;

    @Test
    @DisplayName("Seed keeps only local places strictly above 0.8 when coverage is verified")
    void strictCutoffAndCoverage() {
        whenCovered();
        org.mockito.Mockito.when(
                        placeRepository.findByLocalScoreGreaterThanNear(
                                new BigDecimal("0.8"), -29.37, -50.87, 10000))
                .thenReturn(
                        List.of(
                                scored(1L, "0.81"),
                                scored(2L, "0.80"),
                                scored(3L, "0.90").toBuilder().local(false).build()));
        RecommendationSeedPolicy policy = policy(true, 5);

        List<Place> seed = policy.select(List.of(sponsored(), sponsored()), -29.37, -50.87, 10000);

        assertEquals(1, seed.size());
        assertEquals(1L, seed.get(0).getId());
        assertEquals("VOY_RECOMMENDED", seed.get(0).getRecommendationType());
    }

    @Test
    @DisplayName("Seed skips a local place that is already in the sponsored list")
    void seedDoesNotRepeatSponsoredPlace() {
        whenCovered();
        Place sponsoredLocal = scored(1L, "0.91");
        org.mockito.Mockito.when(
                        placeRepository.findByLocalScoreGreaterThanNear(
                                new BigDecimal("0.8"), -29.37, -50.87, 10000))
                .thenReturn(List.of(sponsoredLocal, scored(4L, "0.92")));
        RecommendationSeedPolicy policy = policy(true, 5);

        List<Place> seed = policy.select(List.of(sponsoredLocal), -29.37, -50.87, 10000);

        assertEquals(1, seed.size());
        assertEquals(4L, seed.get(0).getId());
    }

    @Test
    @DisplayName("Enough sponsored places or a disabled flag produce no seed")
    void seedDisappearsWhenInventoryIsEnough() {
        RecommendationSeedPolicy enabled = policy(true, 1);
        assertTrue(enabled.select(List.of(sponsored()), -29.37, -50.87, 10000).isEmpty());
        assertTrue(policy(false, 5).select(List.of(), -29.37, -50.87, 10000).isEmpty());
    }

    @Test
    @DisplayName("Seed stays empty when the destination has no coverage seal")
    void seedRequiresCoverageSeal() {
        org.mockito.Mockito.when(destinationRepository.findById(9L))
                .thenReturn(Optional.of(Destination.builder().id(9L).build()));
        org.mockito.Mockito.when(
                        placeRepository.findByLocalScoreGreaterThanNear(
                                new BigDecimal("0.8"), -29.37, -50.87, 10000))
                .thenReturn(List.of(scored(1L, "0.91")));
        RecommendationSeedPolicy policy = policy(true, 5);

        assertTrue(policy.select(List.of(sponsored()), -29.37, -50.87, 10000).isEmpty());
    }

    private void whenCovered() {
        org.mockito.Mockito.when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(
                                Destination.builder()
                                        .id(9L)
                                        .coverageVerifiedAt(LocalDateTime.now())
                                        .build()));
    }

    private RecommendationSeedPolicy policy(boolean enabled, int minimum) {
        return new RecommendationSeedPolicy(
                placeRepository,
                destinationRepository,
                new HardExclusionPolicy(),
                enabled,
                "0.8",
                minimum);
    }

    private static Place scored(long id, String score) {
        return Place.builder()
                .id(id)
                .name("Local")
                .local(true)
                .destinationId(9L)
                .visibility(PlaceVisibility.PUBLISHED)
                .latitude(-29.37)
                .longitude(-50.87)
                .localScore(new BigDecimal(score))
                .build();
    }

    private static Place sponsored() {
        return Place.builder().id(50L).name("Sponsor").status(true).build();
    }
}
