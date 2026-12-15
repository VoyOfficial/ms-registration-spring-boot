package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.repository.DestinationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class CoverageReportService {

    private static final List<PlaceSource> MEASURED_SOURCES =
            List.of(PlaceSource.OSM, PlaceSource.FSQ_OS, PlaceSource.CADASTUR);

    private final DestinationRepository destinationRepository;

    public CoverageReportService() {
        this(null);
    }

    @Autowired
    public CoverageReportService(DestinationRepository destinationRepository) {
        this.destinationRepository = destinationRepository;
    }

    public Destination verifyAndStore(String slug, Map<String, Double> ratesBySource) {
        Destination current =
                destinationRepository
                        .findBySlug(slug)
                        .orElseThrow(() -> new IllegalArgumentException("destination missing"));
        return destinationRepository.save(verify(current, ratesBySource));
    }

    public Destination verify(Destination destination, Map<String, Double> ratesBySource) {
        if (!measured(ratesBySource)) {
            return destination;
        }
        StringBuilder rates = new StringBuilder();
        for (PlaceSource source : MEASURED_SOURCES) {
            if (rates.length() > 0) {
                rates.append(',');
            }
            rates.append(source.name()).append('=').append(ratesBySource.get(source.name()));
        }
        return destination.toBuilder()
                .coverageVerifiedAt(LocalDateTime.now())
                .coverageRates(rates.toString())
                .build();
    }

    private static boolean measured(Map<String, Double> ratesBySource) {
        if (ratesBySource == null || ratesBySource.isEmpty()) {
            return false;
        }
        for (PlaceSource source : MEASURED_SOURCES) {
            if (ratesBySource.get(source.name()) == null) {
                return false;
            }
        }
        return true;
    }

    public boolean allowsFallback(Destination destination) {
        return destination != null && destination.coverageVerified() && destination.hasQuota();
    }

    public boolean allowsSeed(Destination destination) {
        return destination != null && destination.coverageVerified();
    }
}
