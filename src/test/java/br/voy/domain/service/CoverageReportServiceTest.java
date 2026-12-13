package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Destination;
import java.time.LocalDateTime;
import java.util.Map;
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
    }
}
