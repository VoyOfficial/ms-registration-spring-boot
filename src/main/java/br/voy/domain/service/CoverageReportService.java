package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class CoverageReportService {

    private static final List<PlaceSource> MEASURED_SOURCES =
            List.of(PlaceSource.OSM, PlaceSource.FSQ_OS, PlaceSource.CADASTUR);

    private final DestinationRepository destinationRepository;
    private final PlaceRepository placeRepository;
    private final PlaceSourceLinkRepository linkRepository;

    public CoverageReportService() {
        this(null, null, null);
    }

    public CoverageReportService(DestinationRepository destinationRepository) {
        this(destinationRepository, null, null);
    }

    @Autowired
    public CoverageReportService(
            DestinationRepository destinationRepository,
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository) {
        this.destinationRepository = destinationRepository;
        this.placeRepository = placeRepository;
        this.linkRepository = linkRepository;
    }

    public Destination verifyAndStore(String slug, Map<String, Double> ratesBySource) {
        Destination current =
                destinationRepository
                        .findBySlug(slug)
                        .orElseThrow(() -> new IllegalArgumentException("destination missing"));
        return destinationRepository.save(verify(current, ratesBySource));
    }

    public Destination measureAndStore(String slug) {
        Map<String, Double> rates = measure(slug);
        if (!measured(rates)) {
            return destinationRepository
                    .findBySlug(slug)
                    .orElseThrow(() -> new IllegalArgumentException("destination missing"));
        }
        return verifyAndStore(slug, rates);
    }

    public Map<String, Double> measure(String slug) {
        Destination destination =
                destinationRepository
                        .findBySlug(slug)
                        .orElseThrow(() -> new IllegalArgumentException("destination missing"));
        Map<String, Double> rates = new LinkedHashMap<>();
        if (placeRepository == null || linkRepository == null) {
            return rates;
        }
        List<Place> places = new ArrayList<>();
        for (Place place : placeRepository.findResolvablePlacesWithoutPhotos()) {
            if (destination.getId() != null
                    && destination.getId().equals(place.getDestinationId())) {
                places.add(place);
            }
        }
        if (places.isEmpty()) {
            return rates;
        }
        double total = places.size();
        boolean sampled = false;
        List<Long> placeIds = new ArrayList<>();
        for (Place place : places) {
            if (place.getId() != null) {
                placeIds.add(place.getId());
            }
        }
        List<PlaceSourceLink> links = linkRepository.findByPlaceIds(placeIds);
        for (PlaceSource source : MEASURED_SOURCES) {
            int matched = 0;
            for (Place place : places) {
                if (hasSource(place.getId(), source, links)) {
                    matched++;
                }
            }
            if (matched > 0) {
                sampled = true;
            }
            rates.put(source.name(), matched / total);
        }
        if (!sampled) {
            return new LinkedHashMap<>();
        }
        return rates;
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
            Double rate = ratesBySource.get(source.name());
            rates.append(source.name()).append('=').append(rate == null ? 0d : rate);
        }
        return destination.toBuilder()
                .coverageVerifiedAt(LocalDateTime.now())
                .coverageRates(rates.toString())
                .build();
    }

    private boolean hasSource(Long placeId, PlaceSource source, List<PlaceSourceLink> links) {
        if (placeId == null) {
            return false;
        }
        for (PlaceSourceLink link : links) {
            if (placeId.equals(link.getPlaceId()) && source == link.getSource()) {
                return true;
            }
        }
        return false;
    }

    private static boolean measured(Map<String, Double> ratesBySource) {
        if (ratesBySource == null || ratesBySource.isEmpty()) {
            return false;
        }
        for (PlaceSource source : MEASURED_SOURCES) {
            Double rate = ratesBySource.get(source.name());
            if (rate != null && rate > 0d) {
                return true;
            }
        }
        return false;
    }

    public boolean allowsFallback(Destination destination) {
        return destination != null && destination.coverageVerified() && destination.hasQuota();
    }

    public boolean allowsSeed(Destination destination) {
        return destination != null && destination.coverageVerified();
    }
}
