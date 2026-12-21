package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.TripadvisorMappingRepository;
import br.voy.domain.utils.GeoCalculator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GoogleFallbackService {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    private final GooglePlacesPort googlePlacesPort;
    private final TripadvisorPort tripadvisorPort;
    private final DestinationQuotaPort destinationQuotaPort;
    private final PlacePersistService placePersistService;
    private final PlaceSourceLinkRepository linkRepository;
    private final TripadvisorMappingRepository tripadvisorMappingRepository;
    private final HardExclusionPolicy hardExclusionPolicy;
    private final DestinationQuotaCalculator quotaCalculator;
    private final long timeoutMs;
    private final int ttlDays;

    @Autowired
    public GoogleFallbackService(
            GooglePlacesPort googlePlacesPort,
            TripadvisorPort tripadvisorPort,
            DestinationQuotaPort destinationQuotaPort,
            PlacePersistService placePersistService,
            PlaceSourceLinkRepository linkRepository,
            TripadvisorMappingRepository tripadvisorMappingRepository,
            HardExclusionPolicy hardExclusionPolicy,
            DestinationQuotaCalculator quotaCalculator,
            @Value("${voy.places.fallback.timeout-ms:1500}") long timeoutMs,
            @Value("${voy.places.google.ttl-days:30}") int ttlDays) {
        this.googlePlacesPort = googlePlacesPort;
        this.tripadvisorPort = tripadvisorPort;
        this.destinationQuotaPort = destinationQuotaPort;
        this.placePersistService = placePersistService;
        this.linkRepository = linkRepository;
        this.tripadvisorMappingRepository = tripadvisorMappingRepository;
        this.hardExclusionPolicy = hardExclusionPolicy;
        this.quotaCalculator = quotaCalculator;
        this.timeoutMs = timeoutMs;
        this.ttlDays = ttlDays;
    }

    public GoogleFallbackService(
            GooglePlacesPort googlePlacesPort,
            TripadvisorPort tripadvisorPort,
            DestinationQuotaPort destinationQuotaPort,
            PlacePersistService placePersistService,
            HardExclusionPolicy hardExclusionPolicy,
            DestinationQuotaCalculator quotaCalculator,
            long timeoutMs,
            int ttlDays) {
        this(
                googlePlacesPort,
                tripadvisorPort,
                destinationQuotaPort,
                placePersistService,
                null,
                null,
                hardExclusionPolicy,
                quotaCalculator,
                timeoutMs,
                ttlDays);
    }

    public List<Place> supplement(
            Destination destination, Coordinates center, int radiusMeters, String placeType) {
        if (destination == null || !destination.coverageVerified() || !destination.hasQuota()) {
            return List.of();
        }
        LocalDate today = LocalDate.now();
        int limit = quotaCalculator.effectiveDailyLimit(destination, today);
        NearbyPlaces google;
        try {
            if (limit <= 0 || !destinationQuotaPort.tryConsume(destination.getId(), today, limit)) {
                logger.info(
                        "GOOGLE FALLBACK SERVICE - quota exhausted or missing, skipping Google");
                return List.of();
            }
            google = callGoogle(center, radiusMeters, placeType);
        } catch (RuntimeException ex) {
            logger.warn(
                    "GOOGLE FALLBACK SERVICE - Google failed, keeping the local page: {}",
                    ex.getMessage());
            return List.of();
        }
        if (google == null || google.getPlaces() == null) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        List<Place> kept = new ArrayList<>();
        for (Place place : google.getPlaces()) {
            if (hardExclusionPolicy.isExcluded(place)) {
                continue;
            }
            double distanceKm = distanceKm(center, place);
            if (distanceKm * 1000d > radiusMeters) {
                continue;
            }
            Place marked =
                    place.toBuilder()
                            .name(PlaceRowDefaults.name(place.getName()))
                            .address(PlaceRowDefaults.address(place.getAddress()))
                            .destinationId(destination.getId())
                            .origin(PlaceOrigin.GOOGLE)
                            .lastResort(true)
                            .googleSyncedAt(now)
                            .googleExpiresAt(now.plusDays(ttlDays))
                            .expiresAt(now.plusDays(ttlDays))
                            .tripadvisorLocationId(place.getTripadvisorLocationId())
                            .tripadvisorScore(null)
                            .build();
            Place saved;
            try {
                saved = placePersistService.upsertPreservingOrigin(marked);
            } catch (RuntimeException ex) {
                logger.warn(
                        "GOOGLE FALLBACK SERVICE - keeping the local page after save failed: {}",
                        ex.getMessage());
                continue;
            }
            String tripadvisorId = tripadvisorLocationId(saved, place);
            Double score = null;
            if (tripadvisorId != null && !tripadvisorId.isBlank()) {
                try {
                    var scored = tripadvisorPort.scoreOnly(tripadvisorId);
                    score = scored == null ? null : scored.orElse(null);
                } catch (RuntimeException ex) {
                    logger.warn(
                            "GOOGLE FALLBACK SERVICE - Tripadvisor score skipped: {}",
                            ex.getMessage());
                }
            }
            kept.add(
                    saved.toBuilder()
                            .lastResort(true)
                            .tripadvisorScore(score)
                            .distanceOfLocal((float) (distanceKm * 1000d))
                            .build());
        }
        kept.sort(
                Comparator.comparing(
                                Place::getTripadvisorScore,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(
                                Place::getDistanceOfLocal,
                                Comparator.nullsLast(Comparator.naturalOrder())));
        return kept;
    }

    private String tripadvisorLocationId(Place saved, Place incoming) {
        if (tripadvisorMappingRepository != null && saved.getId() != null) {
            var mapping = tripadvisorMappingRepository.findByPlaceId(saved.getId());
            if (mapping.isPresent()
                    && mapping.get().getTripadvisorLocationId() != null
                    && !mapping.get().getTripadvisorLocationId().isBlank()) {
                return mapping.get().getTripadvisorLocationId();
            }
        }
        if (incoming.getTripadvisorLocationId() != null
                && !incoming.getTripadvisorLocationId().isBlank()) {
            return incoming.getTripadvisorLocationId();
        }
        if (saved.getTripadvisorLocationId() != null
                && !saved.getTripadvisorLocationId().isBlank()) {
            return saved.getTripadvisorLocationId();
        }
        if (linkRepository == null || saved.getId() == null) {
            return null;
        }
        for (PlaceSourceLink link : linkRepository.findByPlaceId(saved.getId())) {
            if (link.getSource() == PlaceSource.TRIPADVISOR) {
                return link.getExternalId();
            }
        }
        return null;
    }

    private static double distanceKm(Coordinates center, Place place) {
        return GeoCalculator.haversineKm(
                center.getLatitude(),
                center.getLongitude(),
                place.getLatitude(),
                place.getLongitude(),
                6371d);
    }

    private NearbyPlaces callGoogle(Coordinates center, int radiusMeters, String placeType) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<NearbyPlaces> future =
                    executor.submit(
                            () ->
                                    googlePlacesPort.getNearbyPlaces(
                                            center, radiusMeters, placeType, null));
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            logger.warn("GOOGLE FALLBACK SERVICE - timeout after {} ms", timeoutMs);
            return null;
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof RuntimeException) {
                throw (RuntimeException) ex.getCause();
            }
            throw new IllegalStateException(ex.getCause());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            executor.shutdownNow();
        }
    }
}
