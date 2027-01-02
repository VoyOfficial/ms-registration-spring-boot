package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Destination;
import br.voy.domain.repository.DestinationRepository;
import br.voy.infrastructure.job.CoverageReportJob;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CoverageReportServiceTest {

    private final CoverageReportService service = new CoverageReportService();

    @Test
    @DisplayName("Coverage verification is required before fallback and seed")
    void coverageGatesFallbackAndSeed() {
        Destination unverified = Destination.builder().id(1L).dailyGoogleCalls(150).build();
        assertFalse(service.allowsFallback(unverified));
        assertFalse(service.allowsSeed(unverified));

        Destination verified =
                service.verify(unverified, Map.of("OSM", 0.8, "FSQ_OS", 0.7, "CADASTUR", 0.6));

        assertNotNull(verified.getCoverageVerifiedAt());
        assertTrue(verified.getCoverageVerifiedAt().isBefore(LocalDateTime.now().plusSeconds(5)));
        assertTrue(verified.getCoverageRates().contains("OSM=0.8"));
        assertTrue(service.allowsFallback(verified));
        assertTrue(service.allowsSeed(verified));

        Destination oneSource = service.verify(unverified, Map.of("OSM", 0.4));
        assertNotNull(oneSource.getCoverageVerifiedAt());
        assertTrue(oneSource.getCoverageRates().contains("OSM=0.4"));
        assertTrue(service.allowsFallback(oneSource));
    }

    @Test
    @DisplayName("The coverage job stores coverageVerifiedAt on the destination")
    void coverageJobPersistsVerification() {
        Map<String, Destination> stored = new HashMap<>();
        DestinationRepository repository =
                new DestinationRepository() {
                    @Override
                    public List<Destination> findAll() {
                        return List.copyOf(stored.values());
                    }

                    @Override
                    public Optional<Destination> findById(Long id) {
                        return stored.values().stream()
                                .filter(destination -> id.equals(destination.getId()))
                                .findFirst();
                    }

                    @Override
                    public Optional<Destination> findBySlug(String slug) {
                        return Optional.ofNullable(stored.get(slug));
                    }

                    @Override
                    public Destination save(Destination destination) {
                        stored.put(destination.getSlug(), destination);
                        return destination;
                    }

                    @Override
                    public int countProvisionedSince(java.time.LocalDateTime since) {
                        return 0;
                    }
                };
        repository.save(
                Destination.builder().id(1L).slug("launch-area").dailyGoogleCalls(150).build());
        CoverageReportService service = new CoverageReportService(repository);

        new CoverageReportJob(service)
                .run("launch-area", Map.of("OSM", 0.8, "FSQ_OS", 0.7, "CADASTUR", 0.6));

        Destination reloaded = repository.findBySlug("launch-area").orElseThrow();
        assertNotNull(reloaded.getCoverageVerifiedAt());
        assertTrue(reloaded.getCoverageRates().contains("OSM=0.8"));
        assertTrue(reloaded.getCoverageRates().contains("FSQ_OS=0.7"));
        assertTrue(reloaded.getCoverageRates().contains("CADASTUR=0.6"));
        assertTrue(service.allowsFallback(reloaded));
    }
}
