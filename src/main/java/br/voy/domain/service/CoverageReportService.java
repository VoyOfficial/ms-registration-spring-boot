package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.repository.DestinationRepository;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class CoverageReportService {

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
        StringBuilder rates = new StringBuilder();
        if (ratesBySource != null) {
            ratesBySource.forEach(
                    (source, rate) -> {
                        if (rates.length() > 0) {
                            rates.append(',');
                        }
                        rates.append(source).append('=').append(rate);
                    });
        }
        return destination.toBuilder()
                .coverageVerifiedAt(LocalDateTime.now())
                .coverageRates(rates.toString())
                .build();
    }

    public boolean allowsFallback(Destination destination) {
        return destination != null && destination.coverageVerified() && destination.hasQuota();
    }

    public boolean allowsSeed(Destination destination) {
        return destination != null && destination.coverageVerified();
    }
}
